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

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.HyperPlane;
import org.apache.sis.geometries.OBBox;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Vector;


/**
 * A geometry seen as the solid it encloses, for the distance and collision operations.
 *
 * <ul>
 *   <li>Points, spheres and capsules are {@link Balls}.</li>
 *   <li>{@link BBox} and {@link OBBox} are {@link Box} solids. The axes of an oriented box shall be orthogonal and not zero.</li>
 *   <li>A {@link HyperPlane} is the {@link HalfSpace} on the side opposite to its normal.</li>
 *   <li>A {@link Plane} is a {@link Sheet} without side and without thickness, its sizes are ignored.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 */
sealed interface Nearest {
    /**
     * Returns the signed distance from this solid to the given position: positive outside, zero or negative inside.
     *
     * @param  position  the position to measure.
     * @return the signed distance, in the units of the coordinate system axes.
     */
    double signedDistance(Vector<?> position);

    /**
     * Returns the position of this solid nearest to the given position.
     * A position inside this solid is its own nearest position.
     *
     * @param  position  the position for which to find the nearest position.
     * @return the position of this solid nearest to the given position.
     */
    Vector<?> nearest(Vector<?> position);

    /**
     * Returns whether the given geometry can be seen as a solid.
     *
     * @param  geometry  the geometry to test.
     * @return whether {@link #of(Geometry)} accepts the geometry.
     */
    static boolean isSolid(final Geometry geometry) {
        return geometry instanceof Point || geometry instanceof Sphere || geometry instanceof Capsule
            || geometry instanceof BBox  || geometry instanceof OBBox  || geometry instanceof HyperPlane
            || geometry instanceof Plane;
    }

    /**
     * Returns the solid enclosed by the given geometry.
     *
     * @param  geometry  a point, sphere, capsule, box, hyperplane or plane.
     * @return the solid enclosed by the geometry.
     * @throws UnsupportedOperationException if the geometry type is not supported.
     */
    static Nearest of(final Geometry geometry) {
        return switch (geometry) {
            case Point cdt -> {
                final Vector<?> position = cdt.getPosition().copy(DataType.DOUBLE);
                yield new Balls(position, position, 0, 0, cdt);
            }
            case Sphere cdt -> {
                final Vector<?> center = cdt.getCenter().copy(DataType.DOUBLE);
                yield new Balls(center, center, cdt.getRadius(), cdt.getRadius(), cdt);
            }
            case Capsule    cdt -> new Balls(cdt.getDataPoints().getPosition(0).copy(DataType.DOUBLE),
                                             cdt.getDataPoints().getPosition(1).copy(DataType.DOUBLE),
                                             cdt.getRadiusBottom(), cdt.getRadiusTop(), cdt);
            case BBox       cdt -> Box.of(cdt);
            case OBBox      cdt -> Box.of(cdt);
            case HyperPlane cdt -> new HalfSpace(cdt);
            case Plane      cdt -> new Sheet(cdt);
            default -> throw new UnsupportedOperationException("A " + geometry.getGeometryType() + " is not supported as a solid.");
        };
    }

    /**
     * The union of the balls whose centers and radii are interpolated between two ends.
     * A sphere has the same center at both ends, a point has also a radius of zero.
     *
     * @param start        center of the ball at the start, with double values.
     * @param end          center of the ball at the end, with double values.
     * @param startRadius  radius of the ball at the start.
     * @param endRadius    radius of the ball at the end.
     * @param geometry     the point, sphere or capsule.
     */
    record Balls(Vector<?> start, Vector<?> end, double startRadius, double endRadius, Geometry geometry) implements Nearest {
        /**
         * Number of iterations of the golden-section search between the two ends,
         * enough to reach the precision of double values.
         */
        private static final int GOLDEN_SECTION_ITERATIONS = 80;

        /**
         * Number of iterations of the bisection between the two ends, enough to reach the precision of double values.
         */
        private static final int BISECTION_ITERATIONS = 60;

        /**
         * Returns the center of the ball at the given ratio between the two ends.
         *
         * @param  t  ratio from 0 at the start to 1 at the end.
         * @return center of the ball.
         */
        Vector<?> center(final double t) {
            return start.lerp(end, t);
        }

        /**
         * Returns the radius of the ball at the given ratio between the two ends.
         *
         * @param  t  ratio from 0 at the start to 1 at the end.
         * @return radius of the ball.
         */
        double radius(final double t) {
            return startRadius + (endRadius - startRadius) * t;
        }

        /**
         * Returns whether these balls are a single ball, as for a point or a sphere.
         *
         * @return whether the two ends have the same center and radius.
         */
        boolean isBall() {
            return startRadius == endRadius && start.distance(end) == 0;
        }

        @Override
        public double signedDistance(final Vector<?> position) {
            return switch (geometry) {
                case Capsule cdt -> cdt.signedDistance(position);
                case Sphere  cdt -> cdt.signedDistance(position);
                default          -> position.distance(start);
            };
        }

        @Override
        public Vector<?> nearest(final Vector<?> position) {
            final double t = nearestRatio(position);
            final Vector<?> center = center(t);
            final double distance = position.distance(center);
            final double radius = radius(t);
            return (distance > radius) ? center.lerp(position, radius / distance) : position.copy(DataType.DOUBLE);
        }

        /**
         * Returns the ratio between the two ends of the ball nearest to the given position.
         * The distance from the position to the balls, {@code √(h² + L²(u − t)²) − r(t)},
         * is smallest where its derivative is zero, then the ratio is clamped between the two ends.
         *
         * @param  position  the position for which to find the nearest ball.
         * @return ratio from 0 at the start to 1 at the end.
         */
        double nearestRatio(final Vector<?> position) {
            final Vector<?> axis = end.subtract(start);
            final double l2 = axis.lengthSquare();
            if (l2 == 0) {
                return 0;
            }
            final double dr = endRadius - startRadius;
            final double a2 = l2 - dr * dr;
            if (!(a2 > 0)) {
                // One end ball contains the other, the balls are the larger end ball.
                return (startRadius >= endRadius) ? 0 : 1;
            }
            final Vector<?> offset = position.copy(DataType.DOUBLE).subtract(start);
            final double u = offset.dot(axis) / l2;                    // Ratio of the projection on the axis.
            final double h = offset.combine(1, axis, -u).length();     // Distance from the axis line.
            return Math.clamp(u + dr * h / Math.sqrt(l2 * a2), 0, 1);
        }

        /**
         * Returns the ratio between the two ends of the ball nearest to another solid apart from these balls.
         * The closed form of {@link #deepest(Nearest)} is used when there is one. Otherwise the distance to
         * the other solid is a convex function of the ratio. Its derivative is computed from the nearest
         * positions of the other solid, and its root is found by bisection. This is more accurate than
         * a golden-section search, which compares distances that become equal.
         *
         * @param  other  a solid which does not overlap these balls.
         * @return ratio from 0 at the start to 1 at the end.
         */
        double nearestRatio(final Nearest other) {
            final double exact = exactDeepest(other);
            if (!Double.isNaN(exact)) {
                return exact;
            }
            final Vector<?> axis = end.subtract(start);
            if (axis.lengthSquare() == 0) {
                return 0;
            }
            final double dr = endRadius - startRadius;
            final DoubleUnaryOperator derivative = (t) -> {
                final Vector<?> center = center(t);
                final Vector<?> away = center.subtract(other.nearest(center));
                final double length = away.length();
                return ((length > 0) ? away.dot(axis) / length : 0) - dr;
            };
            if (derivative.applyAsDouble(0) >= 0) return 0;
            if (derivative.applyAsDouble(1) <= 0) return 1;
            double lower = 0, upper = 1;
            for (int i = 0; i < BISECTION_ITERATIONS; i++) {
                final double middle = (lower + upper) / 2;
                if (derivative.applyAsDouble(middle) < 0) {
                    lower = middle;
                } else {
                    upper = middle;
                }
            }
            return (lower + upper) / 2;
        }

        /**
         * Returns the ratio between the two ends of the ball reaching the deepest into another solid,
         * which is the ball whose signed distance to that solid is the smallest.
         *
         * <ul>
         *   <li>The ratio is computed in closed form for a single ball, against a single ball,
         *       and between two capsules of uniform radius.</li>
         *   <li>Otherwise the signed distance is a convex function of the ratio,
         *       whose minimum is found by a golden-section search.</li>
         * </ul>
         *
         * @param  other  the other solid.
         * @return ratio from 0 at the start to 1 at the end.
         */
        double deepest(final Nearest other) {
            final double exact = exactDeepest(other);
            return Double.isNaN(exact) ? deepest(distanceAlong(other)) : exact;
        }

        /**
         * Returns the ratio of the ball reaching the deepest into another solid in closed form, or NaN if there is none.
         * It is zero for a single ball, the ball nearest to the center of another single ball, or the nearest points
         * of the axes of two capsules of uniform radius.
         */
        private double exactDeepest(final Nearest other) {
            if (isBall()) {
                return 0;
            }
            if (other instanceof Balls balls) {
                if (balls.isBall()) {
                    return nearestRatio(balls.start);
                }
                if (startRadius == endRadius && balls.startRadius == balls.endRadius) {
                    final int dimension = start.getDimension();
                    final double[] ratios = new double[2];
                    Distance.distanceSquare(start.toArrayDouble(), end.toArrayDouble(), new double[dimension],
                            balls.start.toArrayDouble(), balls.end.toArrayDouble(), new double[dimension], ratios, 0);
                    return ratios[0];
                }
            }
            return Double.NaN;
        }

        /**
         * Returns the signed distance between another solid and the ball at a ratio between the two ends.
         * For a box, the two ends are converted once to the coordinates of the box,
         * then the distance is computed without creating vectors.
         *
         * @param  other  the other solid.
         * @return signed distance as a function of the ratio from 0 at the start to 1 at the end.
         */
        DoubleUnaryOperator distanceAlong(final Nearest other) {
            if (other instanceof Box box) {
                final double[] from = box.local(start);
                final double[] to   = box.local(end);
                final double[] halfSizes = box.halfSizes();
                return (t) -> {
                    double outside = 0;
                    double inside  = Double.NEGATIVE_INFINITY;
                    for (int k = 0; k < from.length; k++) {
                        final double q = Math.abs(from[k] + (to[k] - from[k]) * t) - halfSizes[k];
                        outside += Math.max(q, 0) * Math.max(q, 0);
                        inside   = Math.max(inside, q);
                    }
                    return Math.sqrt(outside) + Math.min(inside, 0) - radius(t);
                };
            }
            return (t) -> other.signedDistance(center(t)) - radius(t);
        }

        /**
         * Returns the ratio where a convex function of the ratio between the two ends is the smallest,
         * found by a golden-section search.
         *
         * @param  distance  the convex function.
         * @return ratio from 0 at the start to 1 at the end.
         */
        private static double deepest(final DoubleUnaryOperator distance) {
            final double ratio = (Math.sqrt(5) - 1) / 2;
            double lower = 0, upper = 1;
            double t1 = upper - ratio * (upper - lower), d1 = distance.applyAsDouble(t1);
            double t2 = lower + ratio * (upper - lower), d2 = distance.applyAsDouble(t2);
            for (int i = 0; i < GOLDEN_SECTION_ITERATIONS; i++) {
                if (d1 <= d2) {
                    upper = t2;
                    t2 = t1; d2 = d1;
                    t1 = upper - ratio * (upper - lower);
                    d1 = distance.applyAsDouble(t1);
                } else {
                    lower = t1;
                    t1 = t2; d1 = d2;
                    t2 = lower + ratio * (upper - lower);
                    d2 = distance.applyAsDouble(t2);
                }
            }
            // The minimum may be at an end, which the search approaches without reaching it.
            double deepest = (d1 <= d2) ? t1 : t2;
            double smallest = Math.min(d1, d2);
            for (final double end : new double[] {0, 1}) {
                final double d = distance.applyAsDouble(end);
                if (d < smallest) {
                    smallest = d;
                    deepest = end;
                }
            }
            return deepest;
        }
    }

    /**
     * A box of any orientation.
     *
     * @param center     center of the box, with double values.
     * @param axes       unit vectors along the edges of the box, orthogonal to each other, with double values.
     * @param halfSizes  half of the size of the box along each axis.
     * @param geometry   the {@link BBox} or {@link OBBox}.
     */
    record Box(Vector<?> center, Vector<?>[] axes, double[] halfSizes, Geometry geometry) implements Nearest {
        /**
         * Length of the cross product of two unit edge directions below which the edges are parallel.
         * Parallel edges give no separating axis other than the face normals.
         */
        private static final double PARALLEL = 1E-9;

        /**
         * Returns the solid of an axis-aligned box.
         *
         * @param  box  the box.
         * @return the solid enclosed by the box.
         */
        static Box of(final BBox box) {
            final int dimension = box.getDimension();
            final double[] center = new double[dimension];
            final double[] halfSizes = new double[dimension];
            final Vector<?>[] axes = new Vector<?>[dimension];
            for (int i = 0; i < dimension; i++) {
                center[i] = box.getMedian(i);
                halfSizes[i] = box.getSpan(i) / 2;
                final double[] axis = new double[dimension];
                axis[i] = 1;
                axes[i] = Vector.of(axis);
            }
            return new Box(Vector.of(center), axes, halfSizes, box);
        }

        /**
         * Returns the solid of an oriented box.
         *
         * @param  box  the box, whose axes are orthogonal and not zero.
         * @return the solid enclosed by the box.
         */
        static Box of(final OBBox box) {
            final Vector<?>[] axes = {box.getXAxis(), box.getYAxis(), box.getZAxis()};
            final double[] halfSizes = new double[axes.length];
            for (int i = 0; i < axes.length; i++) {
                halfSizes[i] = axes[i].length();
                axes[i] = axes[i].copy(DataType.DOUBLE).normalize();
            }
            return new Box(box.getCenter().copy(DataType.DOUBLE), axes, halfSizes, box);
        }

        @Override
        public double signedDistance(final Vector<?> position) {
            return switch (geometry) {
                case OBBox cdt -> cdt.signedDistance(position);
                default        -> ((BBox) geometry).signedDistance(position);
            };
        }

        @Override
        public Vector<?> nearest(final Vector<?> position) {
            return switch (geometry) {
                case OBBox cdt -> cdt.nearest(position);
                default        -> ((BBox) geometry).nearest(position);
            };
        }

        /**
         * Returns the corners of this box. Corner {@code i} is on the positive side of axis {@code k}
         * when the bit {@code k} of {@code i} is set.
         *
         * @return the 2<sup>n</sup> corners of this box.
         */
        List<Vector<?>> corners() {
            final int count = 1 << axes.length;
            final List<Vector<?>> corners = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Vector<?> corner = center;
                for (int k = 0; k < axes.length; k++) {
                    corner = corner.combine(1, axes[k], ((i & (1 << k)) != 0) ? halfSizes[k] : -halfSizes[k]);
                }
                corners.add(corner);
            }
            return corners;
        }

        /**
         * Returns the edges of this box, as pairs of corners.
         *
         * @return the edges of this box, each one as an array of its two corners.
         */
        List<Vector<?>[]> edges() {
            final List<Vector<?>> corners = corners();
            final List<Vector<?>[]> edges = new ArrayList<>();
            for (int i = 0; i < corners.size(); i++) {
                for (int k = 0; k < axes.length; k++) {
                    if ((i & (1 << k)) == 0) {
                        edges.add(new Vector<?>[] {corners.get(i), corners.get(i | (1 << k))});
                    }
                }
            }
            return edges;
        }

        /**
         * Returns half of the extent of this box along the given direction.
         *
         * @param  direction  a unit vector.
         * @return half of the length of the projection of this box on the direction.
         */
        double projectedRadius(final Vector<?> direction) {
            double radius = 0;
            for (int k = 0; k < axes.length; k++) {
                radius += halfSizes[k] * Math.abs(axes[k].dot(direction));
            }
            return radius;
        }

        /**
         * An axis which may separate two boxes.
         *
         * @param direction  unit direction of the axis, with double values.
         * @param axis       index of the axis of the first box normal to its faces or parallel to its edges, or -1.
         * @param otherAxis  index of the axis of the other box normal to its faces or parallel to its edges, or -1.
         */
        record SeparatingAxis(Vector<?> direction, int axis, int otherAxis) {
            /**
             * Returns whether this axis is the cross product of two edges, rather than the normal of the faces of a box.
             *
             * @return whether both axis indices are set.
             */
            boolean isEdges() {
                return axis >= 0 && otherAxis >= 0;
            }
        }

        /**
         * Returns the axes which may separate this box and another box: the face normals of this box,
         * then the face normals of the other box, then in 3 dimensions the cross products of their edges.
         *
         * <ul>
         *   <li>The two boxes shall have the same dimension, at most 3.</li>
         * </ul>
         *
         * @param  other  the other box.
         * @return the candidate separating axes.
         *
         * @see "Christer Ericson, Real-Time Collision Detection, section 4.4.1"
         */
        List<SeparatingAxis> separatingAxes(final Box other) {
            final List<SeparatingAxis> candidates = new ArrayList<>();
            for (int i = 0; i < axes.length; i++) {
                candidates.add(new SeparatingAxis(axes[i], i, -1));
            }
            for (int j = 0; j < other.axes.length; j++) {
                candidates.add(new SeparatingAxis(other.axes[j], -1, j));
            }
            if (axes.length == 3) {
                for (int i = 0; i < axes.length; i++) {
                    for (int j = 0; j < other.axes.length; j++) {
                        final Vector<?> cross = axes[i].cross(other.axes[j]);
                        final double length = cross.length();
                        if (length > PARALLEL) {
                            candidates.add(new SeparatingAxis(cross.scale(1 / length), i, j));
                        }
                    }
                }
            }
            return candidates;
        }

        /**
         * Returns the overlap of the projections of this box and another box on an axis.
         *
         * @param  other  the other box.
         * @param  axis   the axis on which to project the boxes.
         * @return overlap of the projections, negative if the axis separates the boxes.
         */
        double overlap(final Box other, final SeparatingAxis axis) {
            final Vector<?> direction = axis.direction();
            final double between = other.center.subtract(center).dot(direction);
            return projectedRadius(direction) + other.projectedRadius(direction) - Math.abs(between);
        }

        /**
         * Returns the largest gap between the projections of this box and another box on the separating axes.
         * The boxes are apart if the result is positive. Otherwise the result is minus the depth of their overlap,
         * which is the length of the shortest translation separating them.
         *
         * @param  other  the other box, of the same dimension, at most 3.
         * @return largest gap between the projections of the boxes, negative if they overlap.
         */
        double separation(final Box other) {
            double separation = Double.NEGATIVE_INFINITY;
            for (final SeparatingAxis axis : separatingAxes(other)) {
                separation = Math.max(separation, -overlap(other, axis));
            }
            return separation;
        }

        /**
         * Returns the coordinates of a position along the axes of this box, relative to its center.
         *
         * @param  position  the position.
         * @return coordinates of the position along each axis.
         */
        double[] local(final Vector<?> position) {
            final Vector<?> offset = position.copy(DataType.DOUBLE).subtract(center);
            final double[] local = new double[axes.length];
            for (int k = 0; k < axes.length; k++) {
                local[k] = offset.dot(axes[k]);
            }
            return local;
        }

        /**
         * Returns the position of the given coordinates along the axes of this box, relative to its center.
         *
         * @param  local  coordinates along each axis.
         * @return the position.
         */
        Vector<?> world(final double[] local) {
            Vector<?> position = center;
            for (int k = 0; k < axes.length; k++) {
                position = position.combine(1, axes[k], local[k]);
            }
            return position;
        }
    }

    /**
     * The half-space on the side of a hyperplane opposite to its normal.
     *
     * @param plane  the hyperplane bounding the half-space.
     */
    record HalfSpace(HyperPlane plane) implements Nearest {
        @Override
        public double signedDistance(final Vector<?> position) {
            return plane.signedDistance(position);
        }

        @Override
        public Vector<?> nearest(final Vector<?> position) {
            return (signedDistance(position) > 0) ? plane.project(position) : position.copy(DataType.DOUBLE);
        }
    }

    /**
     * A plane seen as a sheet without side and without thickness, of infinite size.
     *
     * @param plane  the plane.
     */
    record Sheet(Plane plane) implements Nearest {
        @Override
        public double signedDistance(final Vector<?> position) {
            return plane.distance(position);
        }

        @Override
        public Vector<?> nearest(final Vector<?> position) {
            return plane.project(position);
        }

        /**
         * Returns the distance from this sheet to the given position, positive on the side the normal points to.
         *
         * @param  position  the position to measure.
         * @return the distance, negative on the side opposite to the normal.
         */
        double offset(final Vector<?> position) {
            final Vector<?> normal = plane.getNormal();
            return position.copy(DataType.DOUBLE).subtract(plane.getPosition()).dot(normal) / normal.length();
        }
    }
}
