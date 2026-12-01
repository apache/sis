/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.sis.geometries.operation;

import java.util.List;
import java.util.Optional;
import java.util.function.DoubleUnaryOperator;
import java.util.function.ToDoubleFunction;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Vector;


/**
 * Contacts between the solids enclosed by geometries, as in collision detection.
 *
 * <ul>
 *   <li>The geometries are seen as solids as in {@link Distance#nearestSolids(Geometry, Geometry)}.</li>
 *   <li>The deepest corners of a box, or the deepest part of a capsule axis lying on a box, are averaged when they
 *       are within a small ratio of the solid size from each other. This keeps a box or a capsule lying flat from
 *       being pushed on a single corner.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see "Christer Ericson, Real-Time Collision Detection, chapters 4 and 5"
 */
public final class Collision {
    /**
     * Depth difference, relative to the solid size, below which several contact points are averaged.
     */
    private static final double FLATNESS = 1E-3;

    /**
     * Ratio by which the overlap along the cross product of two edges must be smaller than the overlap
     * along a face normal to be selected, so that boxes resting on a face are pushed along its normal.
     */
    private static final double EDGE_PREFERENCE = 0.95;

    /**
     * Distances below this ratio of the solid sizes are considered zero.
     */
    private static final double EPSILON = 1E-12;

    /**
     * Squared sine of the angle below which two capsule axes are parallel.
     */
    private static final double PARALLEL = 1E-6;

    /**
     * Number of iterations of the bisections, enough to reach the precision of double values.
     */
    private static final int BISECTION_ITERATIONS = 60;

    /**
     * Contact between two solids.
     *
     * <ul>
     *   <li>The normal is a unit vector going from the first solid to the second:
     *       moving the second solid by the depth along the normal separates them.</li>
     *   <li>The depth is zero for solids touching without overlap, it is never negative.</li>
     *   <li>The point is halfway between the deepest points of the two solids.</li>
     * </ul>
     *
     * @param point   the contact point.
     * @param normal  unit direction from the first solid to the second.
     * @param depth   depth of the overlap, zero or positive.
     */
    public record Contact(Vector<?> point, Vector<?> normal, double depth) {
        /**
         * Returns the same contact seen from the second solid.
         *
         * @return the contact with the normal reversed.
         */
        public Contact reverse() {
            return new Contact(point, normal.negate(), depth);
        }
    }

    private Collision() {
    }

    /**
     * Returns the contact between the solids enclosed by two geometries.
     *
     * <ul>
     *   <li>Each geometry may be a point, a sphere, a capsule, a box, a hyperplane or a plane, but not both planes.
     *       A hyperplane is the half-space on the side opposite to its normal. A plane is a sheet without side,
     *       which pushes the other solid toward the side where most of it is.</li>
     *   <li>Two solids without preferred direction, for example two spheres of the same center,
     *       are pushed apart along the last axis.</li>
     *   <li>The depth may be underestimated in the cases listed by {@link Distance#signedDistance(Geometry, Geometry)}.</li>
     * </ul>
     *
     * @param  first   the first geometry.
     * @param  second  the second geometry, in the reference system of the first one.
     * @return the contact, or an empty value if the solids are apart.
     * @throws OperationException if the geometries are not in the same reference system.
     * @throws UnsupportedOperationException if a geometry type, or a pair of planes, is not supported.
     */
    public static Optional<Contact> contact(final Geometry first, final Geometry second) {
        ProcessorUtils.ensureSameCRS(first, second);
        final Nearest a = Nearest.of(first);
        final Nearest b = Nearest.of(second);
        if (isPlane(a)) {
            if (isPlane(b)) {
                throw new UnsupportedOperationException("The contact between two planes is not supported.");
            }
            return withPlane(a, b);
        }
        if (isPlane(b)) {
            return withPlane(b, a).map(Contact::reverse);
        }
        if (b instanceof Nearest.Balls balls) {
            return withBalls(a, balls);
        }
        if (a instanceof Nearest.Balls balls) {
            return withBalls(b, balls).map(Contact::reverse);
        }
        return withBox((Nearest.Box) a, (Nearest.Box) b);
    }

    /**
     * Returns whether the given solid is a half-space or a sheet.
     */
    private static boolean isPlane(final Nearest solid) {
        return solid instanceof Nearest.HalfSpace || solid instanceof Nearest.Sheet;
    }

    /**
     * Returns the contact between a half-space or a sheet and a solid which is not a plane.
     * The solid reaches the farthest along any direction with the balls at the two ends of its axis,
     * or with the corners of a box, which are tested as spheres of radius zero.
     */
    private static Optional<Contact> withPlane(final Nearest plane, final Nearest solid) {
        final List<Vector<?>> centers;
        final double[] radii;
        final double size;
        switch (solid) {
            case Nearest.Balls cdt -> {
                centers = List.of(cdt.start(), cdt.end());
                radii   = new double[] {cdt.startRadius(), cdt.endRadius()};
                size    = Math.max(cdt.startRadius(), cdt.endRadius()) + cdt.start().distance(cdt.end());
            }
            case Nearest.Box cdt -> {
                centers = cdt.corners();
                radii   = new double[centers.size()];
                size    = Vector.of(cdt.halfSizes()).length();
            }
            default -> throw new AssertionError(solid);
        }
        final Vector<?> boundaryNormal;
        final ToDoubleFunction<Vector<?>> offset;
        switch (plane) {
            case Nearest.HalfSpace cdt -> {
                boundaryNormal = cdt.plane().getNormal();
                offset = cdt::signedDistance;
            }
            case Nearest.Sheet cdt -> {
                boundaryNormal = cdt.plane().getNormal();
                offset = cdt::offset;
            }
            default -> throw new AssertionError(plane);
        }
        double side = 1;
        if (plane instanceof Nearest.Sheet) {
            // Push the solid toward the side where most of it is, which is the shortest move.
            double lowest  = Double.POSITIVE_INFINITY;
            double highest = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < radii.length; i++) {
                final double distance = offset.applyAsDouble(centers.get(i));
                lowest  = Math.min(lowest,  distance - radii[i]);
                highest = Math.max(highest, distance + radii[i]);
            }
            if (highest < -lowest) {
                side = -1;
            }
        }
        final Vector<?> normal = boundaryNormal.copy(DataType.DOUBLE).normalize().scale(side);
        final double[] depths = new double[radii.length];
        double depth = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < depths.length; i++) {
            depths[i] = radii[i] - side * offset.applyAsDouble(centers.get(i));
            depth = Math.max(depth, depths[i]);
        }
        if (depth < 0) {
            return Optional.empty();
        }
        final double threshold = depth - FLATNESS * size;
        Vector<?> sum = null;
        int count = 0;
        for (int i = 0; i < depths.length; i++) {
            if (depths[i] >= threshold) {
                // Halfway between the deepest point of the sphere and the boundary of the plane.
                final Vector<?> point = centers.get(i).copy(DataType.DOUBLE).combine(1, normal, depths[i] / 2 - radii[i]);
                sum = (sum == null) ? point : sum.add(point);
                count++;
            }
        }
        return Optional.of(new Contact(sum.scale(1.0 / count), normal, depth));
    }

    /**
     * Returns the contact between a solid, which is balls or a box, and balls interpolated along an axis.
     * The depth is the one of the ball reaching the deepest into the solid. The contact is measured
     * on the middle ball of the part of the axis lying flat on a box or facing a parallel capsule,
     * otherwise on the ball nearest to the solid.
     *
     * @param  solid  the first solid, from which the normal goes.
     * @param  balls  the second solid.
     */
    private static Optional<Contact> withBalls(final Nearest solid, final Nearest.Balls balls) {
        final double deepest = balls.deepest(solid::signedDistance);
        final double distance = solid.signedDistance(balls.center(deepest)) - balls.radius(deepest);
        if (distance > 0) {
            return Optional.empty();
        }
        final double t = (solid instanceof Nearest.Balls other) ? facing(other, balls, deepest) : flatMiddle(solid, balls, deepest, distance);
        final Vector<?> center = balls.center(t);
        final Vector<?> normal = outward(solid, center, balls);
        final Vector<?> onSolid = center.combine(1, normal, -solid.signedDistance(center));
        final Vector<?> onBalls = center.combine(1, normal, -balls.radius(t));
        return Optional.of(new Contact(onSolid.lerp(onBalls, 0.5), normal, -distance));
    }

    /**
     * Returns the middle of the part of the axis whose balls reach almost as deep into a box as the deepest one,
     * which is the whole axis of a capsule lying flat on a face.
     *
     * @param  box       the box.
     * @param  balls     the balls in contact with the box.
     * @param  deepest   ratio of the ball reaching the deepest into the box.
     * @param  distance  signed distance between that ball and the box.
     * @return ratio of the ball in the middle of the flat part.
     */
    private static double flatMiddle(final Nearest box, final Nearest.Balls balls, final double deepest, final double distance) {
        if (balls.isBall()) {
            return deepest;
        }
        final double size = Math.max(balls.startRadius(), balls.endRadius()) + balls.start().distance(balls.end());
        final double threshold = distance + FLATNESS * size;
        final DoubleUnaryOperator function = (t) -> box.signedDistance(balls.center(t)) - balls.radius(t);
        return (boundary(function, deepest, 0, threshold) + boundary(function, deepest, 1, threshold)) / 2;
    }

    /**
     * Searches by bisection the ratio where a convex function rises above a threshold.
     *
     * @param  function   the convex function.
     * @param  below      a ratio where the function is below the threshold.
     * @param  above      a ratio where the function may be above the threshold.
     * @param  threshold  the threshold.
     * @return the last ratio before the function rises above the threshold.
     */
    private static double boundary(final DoubleUnaryOperator function, final double below, final double above, final double threshold) {
        if (function.applyAsDouble(above) <= threshold) {
            return above;
        }
        double in  = below;
        double out = above;
        for (int i = 0; i < BISECTION_ITERATIONS; i++) {
            final double middle = (in + out) / 2;
            if (function.applyAsDouble(middle) <= threshold) {
                in = middle;
            } else {
                out = middle;
            }
        }
        return in;
    }

    /**
     * Returns the ratio on the axis of balls of their contact with other balls: the ball nearest to a sphere,
     * the middle of the part facing a parallel capsule, or the point nearest to the axis of a capsule.
     * Capsules of different end radii use the ball reaching the deepest.
     *
     * @param  other    the other balls.
     * @param  balls    the balls on which to measure the contact.
     * @param  deepest  ratio of the ball reaching the deepest into the other balls.
     * @return ratio of the ball of the contact.
     */
    private static double facing(final Nearest.Balls other, final Nearest.Balls balls, final double deepest) {
        if (balls.isBall()) {
            return 0;
        }
        if (other.isBall()) {
            return balls.nearestRatio(other.start());
        }
        if (balls.startRadius() != balls.endRadius() || other.startRadius() != other.endRadius()) {
            return deepest;
        }
        final Vector<?> axis = balls.end().copy(DataType.DOUBLE).subtract(balls.start());
        final Vector<?> otherAxis = other.end().copy(DataType.DOUBLE).subtract(other.start());
        if (isParallel(axis, otherAxis)) {
            // Ratios on the other axis of the projections of the two ends of the balls axis.
            final double l2 = otherAxis.lengthSquare();
            final double s0 = balls.start().copy(DataType.DOUBLE).subtract(other.start()).dot(otherAxis) / l2;
            final double s1 = balls.end()  .copy(DataType.DOUBLE).subtract(other.start()).dot(otherAxis) / l2;
            if (s1 != s0) {
                final double t0 = -s0 / (s1 - s0);
                final double t1 = (1 - s0) / (s1 - s0);
                final double low  = Math.max(0, Math.min(t0, t1));
                final double high = Math.min(1, Math.max(t0, t1));
                if (low <= high) {
                    return (low + high) / 2;
                }
            }
        }
        final int dimension = axis.getDimension();
        final double[] ratios = new double[2];
        Distance.distanceSquare(balls.start().toArrayDouble(), balls.end().toArrayDouble(), new double[dimension],
                                other.start().toArrayDouble(), other.end().toArrayDouble(), new double[dimension],
                                ratios, EPSILON);
        return ratios[0];
    }

    /**
     * Returns whether two directions are parallel, or one of them is zero.
     */
    private static boolean isParallel(final Vector<?> a, final Vector<?> b) {
        final double dot = a.dot(b);
        return dot * dot >= (1 - PARALLEL) * a.lengthSquare() * b.lengthSquare();
    }

    /**
     * Returns the unit direction in which a position moves away from a solid the fastest,
     * which is the direction of the gradient of its signed distance.
     *
     * @param  solid     balls or a box.
     * @param  position  the position, usually the center of a ball of the other solid.
     * @param  balls     the other solid, used when the solid gives no direction.
     * @return unit direction from the solid toward the position.
     */
    private static Vector<?> outward(final Nearest solid, final Vector<?> position, final Nearest.Balls balls) {
        switch (solid) {
            case Nearest.Box box -> {
                final Vector<?> away = position.copy(DataType.DOUBLE).subtract(box.nearest(position));
                final double length = away.length();
                if (length > EPSILON * Vector.of(box.halfSizes()).length()) {
                    return away.scale(1 / length);
                }
                // Inside the box: through the nearest face.
                final double[] local = box.local(position);
                int face = 0;
                double gap = Double.POSITIVE_INFINITY;
                for (int k = 0; k < local.length; k++) {
                    final double g = box.halfSizes()[k] - Math.abs(local[k]);
                    if (g < gap) {
                        gap = g;
                        face = k;
                    }
                }
                final Vector<?> axis = box.axes()[face].copy(DataType.DOUBLE);
                return (local[face] < 0) ? axis.negate() : axis;
            }
            case Nearest.Balls other -> {
                final Vector<?> away = position.copy(DataType.DOUBLE).subtract(other.center(other.nearestRatio(position)));
                final double length = away.length();
                final double size = Math.max(other.startRadius(), other.endRadius()) + Math.max(balls.startRadius(), balls.endRadius());
                if (length > EPSILON * size) {
                    return away.scale(1 / length);
                }
                return crossing(other, balls);
            }
            default -> throw new AssertionError(solid);
        }
    }

    /**
     * Returns a direction for balls whose axis meets the axis of other balls: the common perpendicular
     * of the two axes, or a perpendicular to the axes if they are parallel, or the last axis for two spheres.
     *
     * @param  other  the first balls, from which the direction goes.
     * @param  balls  the second balls.
     * @return unit direction from the first balls toward the second.
     */
    private static Vector<?> crossing(final Nearest.Balls other, final Nearest.Balls balls) {
        final Vector<?> axis = balls.end().copy(DataType.DOUBLE).subtract(balls.start());
        final Vector<?> otherAxis = other.end().copy(DataType.DOUBLE).subtract(other.start());
        final int dimension = axis.getDimension();
        if (dimension == 3) {
            if (!isParallel(otherAxis, axis)) {
                final Vector<?> cross = otherAxis.cross(axis);
                final Vector<?> between = balls.center(0.5).subtract(other.center(0.5));
                final double sign = (between.dot(cross) < 0) ? -1 : 1;
                return cross.scale(sign / cross.length());
            }
            final Vector<?> reference = (otherAxis.lengthSquare() != 0) ? otherAxis : axis;
            if (reference.lengthSquare() != 0) {
                return perpendicular(reference);
            }
        }
        final double[] last = new double[dimension];
        last[dimension - 1] = 1;
        return Vector.of(last);
    }

    /**
     * Returns a unit vector perpendicular to the given vector in 3 dimensions, made with the axis
     * of the coordinate system the least aligned with the vector.
     */
    private static Vector<?> perpendicular(final Vector<?> vector) {
        final double x = Math.abs(vector.get(0));
        final double y = Math.abs(vector.get(1));
        final double z = Math.abs(vector.get(2));
        final Vector<?> reference = (x <= y && x <= z) ? Vector.of(1.0, 0.0, 0.0)
                                  : (y <= z)           ? Vector.of(0.0, 1.0, 0.0)
                                  :                      Vector.of(0.0, 0.0, 1.0);
        return vector.cross(reference).normalize();
    }

    /**
     * Returns the contact between two boxes, along the separating axis of the smallest overlap.
     * The face normals are preferred to the cross products of edges of nearly equal overlap.
     */
    private static Optional<Contact> withBox(final Nearest.Box box, final Nearest.Box other) {
        Nearest.Box.SeparatingAxis best = null;
        double smallest = Double.POSITIVE_INFINITY;
        for (final Nearest.Box.SeparatingAxis axis : box.separatingAxes(other)) {
            final double overlap = box.overlap(other, axis);
            if (overlap < 0) {
                return Optional.empty();
            }
            if (overlap < (axis.isEdges() ? smallest * EDGE_PREFERENCE : smallest)) {
                smallest = overlap;
                best = axis;
            }
        }
        final Vector<?> between = other.center().copy(DataType.DOUBLE).subtract(box.center());
        Vector<?> normal = best.direction().copy(DataType.DOUBLE);
        if (between.dot(normal) < 0) {
            normal = normal.negate();
        }
        final Vector<?> point;
        if (best.isEdges()) {
            point = edgeContact(box, other, best.axis(), best.otherAxis(), normal);
        } else if (best.axis() >= 0) {
            point = faceContact(box, other, best.axis(), normal);
        } else {
            point = faceContact(other, box, best.otherAxis(), normal.negate());
        }
        return Optional.of(new Contact(point, normal, smallest));
    }

    /**
     * Returns the contact point of a box sinking into a face of another box.
     * The incident corners within the flatness tolerance of the deepest one are kept inside the face and averaged.
     *
     * @param  reference  the box of the face.
     * @param  incident   the box sinking into the face.
     * @param  face       index of the axis of the reference box normal to the face.
     * @param  normal     outward unit normal of the face.
     * @return the contact point.
     */
    private static Vector<?> faceContact(final Nearest.Box reference, final Nearest.Box incident, final int face, final Vector<?> normal) {
        final List<Vector<?>> corners = incident.corners();
        final double[] depths = new double[corners.size()];
        double deepest = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < depths.length; i++) {
            depths[i] = reference.halfSizes()[face] - corners.get(i).copy(DataType.DOUBLE).subtract(reference.center()).dot(normal);
            deepest = Math.max(deepest, depths[i]);
        }
        final double threshold = deepest - FLATNESS * Vector.of(incident.halfSizes()).length();
        Vector<?> sum = null;
        int count = 0;
        for (int i = 0; i < depths.length; i++) {
            if (depths[i] >= threshold) {
                final double[] local = reference.local(corners.get(i));
                for (int k = 0; k < local.length; k++) {
                    if (k != face) {
                        local[k] = Math.clamp(local[k], -reference.halfSizes()[k], reference.halfSizes()[k]);
                    }
                }
                final Vector<?> point = reference.world(local).combine(1, normal, depths[i] / 2);
                sum = (sum == null) ? point : sum.add(point);
                count++;
            }
        }
        return sum.scale(1.0 / count);
    }

    /**
     * Returns the contact point of two crossing edges, which is the middle of their nearest points.
     *
     * @param  box        the first box.
     * @param  other      the second box.
     * @param  edge       index of the axis of the first box parallel to its edge.
     * @param  otherEdge  index of the axis of the second box parallel to its edge.
     * @param  normal     unit direction from the first box to the second box.
     * @return the contact point.
     */
    private static Vector<?> edgeContact(final Nearest.Box box, final Nearest.Box other, final int edge, final int otherEdge,
                                         final Vector<?> normal)
    {
        final double[][] segment = supportEdge(box, edge, normal);
        final double[][] otherSegment = supportEdge(other, otherEdge, normal.negate());
        final double[] nearest = new double[segment[0].length];
        final double[] otherNearest = new double[segment[0].length];
        Distance.distanceSquare(segment[0], segment[1], nearest, otherSegment[0], otherSegment[1], otherNearest,
                                new double[2], EPSILON);
        return Vector.of(nearest).lerp(Vector.of(otherNearest), 0.5);
    }

    /**
     * Returns the two ends of the edge of a box which is parallel to the given axis and the farthest along a direction.
     */
    private static double[][] supportEdge(final Nearest.Box box, final int edge, final Vector<?> direction) {
        final double[] local = new double[box.axes().length];
        for (int k = 0; k < local.length; k++) {
            local[k] = (box.axes()[k].dot(direction) < 0) ? -box.halfSizes()[k] : box.halfSizes()[k];
        }
        local[edge] = -box.halfSizes()[edge];
        final double[] start = box.world(local).toArrayDouble();
        local[edge] = box.halfSizes()[edge];
        return new double[][] {start, box.world(local).toArrayDouble()};
    }
}
