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
import java.util.function.ToDoubleFunction;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.HyperPlane;
import org.apache.sis.geometries.OBBox;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Maths;
import org.apache.sis.maths.Vectors;
import org.apache.sis.maths.Vector;


/**
 * Distance computations between positions and geometries.
 *
 * @author Johann Sorel (Geomatys)
 */
public final class Distance {

    private Distance(){}

    /**
     * Returns the signed distance between the solids enclosed by the two given geometries, as in collision detection:
     * the gap between them when they are apart, zero or minus the depth of their overlap otherwise.
     * The depth of the overlap is the length of the shortest translation separating the solids.
     *
     * <ul>
     *   <li>The geometries are seen as solids as in {@link #nearestSolids(Geometry, Geometry)}:
     *       a {@link HyperPlane} is a half-space and a {@link Plane} is a sheet without side.</li>
     *   <li>The depth may be underestimated when a {@link Capsule} overlaps a box, or when a capsule of different
     *       end radii overlaps another capsule: it is then the depth of the capsule ball reaching the deepest.</li>
     * </ul>
     *
     * @param  first   the first geometry.
     * @param  second  the second geometry, in the reference system of the first one.
     * @return the signed distance, in the units of the coordinate system axes.
     * @throws OperationException if the geometries are not in the same reference system.
     * @throws UnsupportedOperationException if a geometry type, or a pair of planes, is not supported.
     */
    public static double signedDistance(final Geometry first, final Geometry second) {
        ProcessorUtils.ensureSameCRS(first, second);
        final Nearest a = Nearest.of(first);
        final Nearest b = Nearest.of(second);
        if (b instanceof Nearest.HalfSpace || b instanceof Nearest.Sheet) {
            return toPlane(a, b);
        }
        if (a instanceof Nearest.HalfSpace || a instanceof Nearest.Sheet) {
            return toPlane(b, a);
        }
        if (a instanceof Nearest.Balls balls) {
            return alongAxis(balls, b);
        }
        if (b instanceof Nearest.Balls balls) {
            return alongAxis(balls, a);
        }
        final Nearest.Box box = (Nearest.Box) a;
        final Nearest.Box other = (Nearest.Box) b;
        final double separation = box.separation(other);
        return (separation > 0) ? nearest(box, other).orElseThrow().distance() : separation;
    }

    /**
     * Returns the signed distance between balls interpolated along an axis and another solid,
     * measured on the ball reaching the deepest into the other solid.
     */
    private static double alongAxis(final Nearest.Balls balls, final Nearest other) {
        final double t = balls.deepest(other::signedDistance);
        return other.signedDistance(balls.center(t)) - balls.radius(t);
    }

    /**
     * Returns the signed distance between a solid and a half-space or a sheet,
     * from the extent of the solid along the normal of the plane.
     * A solid crossing a sheet is moved to the side where most of it is.
     *
     * @param  solid  balls or a box.
     * @param  plane  a half-space or a sheet.
     */
    private static double toPlane(final Nearest solid, final Nearest plane) {
        final ToDoubleFunction<Vector<?>> offset = switch (plane) {
            case Nearest.HalfSpace cdt -> cdt::signedDistance;
            case Nearest.Sheet     cdt -> cdt::offset;
            default -> throw new AssertionError(plane);
        };
        double lowest  = Double.POSITIVE_INFINITY;
        double highest = Double.NEGATIVE_INFINITY;
        switch (solid) {
            case Nearest.Balls cdt -> {
                // The extremes along the normal are on the balls at the two ends.
                final double start = offset.applyAsDouble(cdt.start());
                final double end   = offset.applyAsDouble(cdt.end());
                lowest  = Math.min(start - cdt.startRadius(), end - cdt.endRadius());
                highest = Math.max(start + cdt.startRadius(), end + cdt.endRadius());
            }
            case Nearest.Box cdt -> {
                for (final Vector<?> corner : cdt.corners()) {
                    final double distance = offset.applyAsDouble(corner);
                    lowest  = Math.min(lowest,  distance);
                    highest = Math.max(highest, distance);
                }
            }
            default -> throw new UnsupportedOperationException("The signed distance between two planes is not supported.");
        }
        if (plane instanceof Nearest.HalfSpace || lowest >= 0) {
            return lowest;
        }
        if (highest <= 0) {
            return -highest;
        }
        return -Math.min(highest, -lowest);
    }

    /**
     * Returns the nearest points of the solids enclosed by two geometries, as in collision detection.
     *
     * <ul>
     *   <li>Each geometry may be a {@link Point}, a {@link Sphere}, a {@link Capsule}, a {@link BBox},
     *       an {@link OBBox}, a {@link HyperPlane} or a {@link Plane}, but not both planes.</li>
     *   <li>A hyperplane is the half-space on the side opposite to its normal.
     *       A plane is a sheet without side and without thickness, its sizes are ignored.</li>
     *   <li>The axes of an oriented box shall be orthogonal and not zero.
     *       Two boxes shall have the same dimension, at most 3.</li>
     * </ul>
     *
     * @param  first   the first geometry.
     * @param  second  the second geometry, in the reference system of the first one.
     * @return the point of the first solid and the point of the second solid nearest to each other,
     *         or an empty value if the solids overlap.
     * @throws OperationException if the geometries are not in the same reference system.
     * @throws UnsupportedOperationException if a geometry type, or a pair of planes, is not supported.
     */
    public static Optional<NearestPoints> nearestSolids(final Geometry first, final Geometry second) {
        ProcessorUtils.ensureSameCRS(first, second);
        final Nearest a = Nearest.of(first);
        final Nearest b = Nearest.of(second);
        if (a instanceof Nearest.Balls balls) {
            return nearest(balls, b);
        }
        if (b instanceof Nearest.Balls balls) {
            return nearest(balls, a).map(Distance::reverse);
        }
        if (a instanceof Nearest.Box box) {
            return nearest(box, b);
        }
        if (b instanceof Nearest.Box box) {
            return nearest(box, a).map(Distance::reverse);
        }
        throw new UnsupportedOperationException("The distance between two planes is not supported.");
    }

    /**
     * Returns the nearest points of balls interpolated along an axis and of another solid.
     * The solids overlap if the ball reaching the deepest into the other solid overlaps it.
     * Otherwise the nearest points are on the ball nearest to the other solid.
     */
    private static Optional<NearestPoints> nearest(final Nearest.Balls balls, final Nearest other) {
        if (alongAxis(balls, other) < 0) {
            return Optional.empty();
        }
        final double t = balls.nearestRatio(other);
        final Vector<?> center = balls.center(t);
        final double radius = balls.radius(t);
        final Vector<?> onOther = other.nearest(center);
        final double distance = center.distance(onOther);
        final Vector<?> onBalls = (distance > 0) ? center.lerp(onOther, radius / distance) : center;
        return Optional.of(new NearestPoints(onBalls, onOther));
    }

    /**
     * Returns the nearest points of a box and of another solid which is not balls.
     */
    private static Optional<NearestPoints> nearest(final Nearest.Box box, final Nearest other) {
        return switch (other) {
            case Nearest.Box       cdt -> nearest(box, cdt);
            case Nearest.HalfSpace cdt -> nearest(box, cdt);
            case Nearest.Sheet     cdt -> nearest(box, cdt);
            case Nearest.Balls     cdt -> nearest(cdt, box).map(Distance::reverse);
        };
    }

    /**
     * Returns the nearest points of two boxes. The boxes overlap if no axis separates them.
     * Otherwise, the nearest points are a corner and a point of the other box, or the nearest points of two edges.
     */
    private static Optional<NearestPoints> nearest(final Nearest.Box box, final Nearest.Box other) {
        if (box.separation(other) < 0) {
            return Optional.empty();
        }
        NearestPoints nearest = null;
        for (final Vector<?> corner : box.corners()) {
            nearest = nearer(nearest, new NearestPoints(corner, other.nearest(corner)));
        }
        for (final Vector<?> corner : other.corners()) {
            nearest = nearer(nearest, new NearestPoints(box.nearest(corner), corner));
        }
        for (final Vector<?>[] edge : box.edges()) {
            final double[] start = edge[0].toArrayDouble();
            final double[] end   = edge[1].toArrayDouble();
            for (final Vector<?>[] otherEdge : other.edges()) {
                final double[] onEdge = new double[start.length];
                final double[] onOtherEdge = new double[start.length];
                distanceSquare(start, end, onEdge, otherEdge[0].toArrayDouble(), otherEdge[1].toArrayDouble(),
                               onOtherEdge, new double[2], 0);
                nearest = nearer(nearest, new NearestPoints(Vector.of(onEdge), Vector.of(onOtherEdge)));
            }
        }
        return Optional.of(nearest);
    }

    /**
     * Returns the nearest points of a box and of a half-space, which are on the corner of the box deepest into the half-space.
     */
    private static Optional<NearestPoints> nearest(final Nearest.Box box, final Nearest.HalfSpace half) {
        Vector<?> deepest = null;
        double smallest = Double.POSITIVE_INFINITY;
        for (final Vector<?> corner : box.corners()) {
            final double distance = half.signedDistance(corner);
            if (distance < smallest) {
                smallest = distance;
                deepest = corner;
            }
        }
        if (smallest < 0) {
            return Optional.empty();
        }
        return Optional.of(new NearestPoints(deepest, half.nearest(deepest)));
    }

    /**
     * Returns the nearest points of a box and of a sheet, which are on the corner of the box nearest to the sheet.
     * The box crosses the sheet if it has corners on both sides.
     */
    private static Optional<NearestPoints> nearest(final Nearest.Box box, final Nearest.Sheet sheet) {
        Vector<?> nearest = null;
        double smallest = Double.POSITIVE_INFINITY;
        double below = 0, above = 0;
        for (final Vector<?> corner : box.corners()) {
            final double offset = sheet.offset(corner);
            below = Math.min(below, offset);
            above = Math.max(above, offset);
            if (Math.abs(offset) < smallest) {
                smallest = Math.abs(offset);
                nearest = corner;
            }
        }
        if (below < 0 && above > 0) {
            return Optional.empty();
        }
        return Optional.of(new NearestPoints(nearest, sheet.nearest(nearest)));
    }

    /**
     * Returns the same nearest points seen from the other geometry.
     */
    private static NearestPoints reverse(final NearestPoints points) {
        return new NearestPoints(points.second(), points.first());
    }

    /**
     * Nearest points of two geometries.
     *
     * @param first   the point of the first geometry nearest to the second geometry.
     * @param second  the point of the second geometry nearest to the first geometry.
     */
    public record NearestPoints(Vector<?> first, Vector<?> second) {
        /**
         * Returns the distance between the two geometries, which is the distance between their nearest points.
         *
         * @return the distance between the nearest points.
         */
        public double distance() {
            return first.distance(second);
        }
    }

    /**
     * Returns the barycentric weights of the point of a triangle nearest to the given position, in any number of dimensions.
     * The weights are those of a corner or of a point on an edge when the nearest point is on the boundary of the triangle.
     *
     * @param  position  the position for which to find the nearest point.
     * @param  a         first corner of the triangle.
     * @param  b         second corner of the triangle.
     * @param  c         third corner of the triangle.
     * @return barycentric weights of the nearest point, one per corner.
     *
     * @see "Christer Ericson, Real-Time Collision Detection, section 5.1.5"
     */
    public static double[] nearestOnTriangle(Vector<?> position, Vector<?> a, Vector<?> b, Vector<?> c) {
        final Vector<?> origin = a.copy(DataType.DOUBLE);
        final Vector<?> ab = b.copy(DataType.DOUBLE).subtract(origin);
        final Vector<?> ac = c.copy(DataType.DOUBLE).subtract(origin);
        final Vector<?> ap = position.copy(DataType.DOUBLE).subtract(origin);
        final double d1 = ab.dot(ap);
        final double d2 = ac.dot(ap);
        if (d1 <= 0 && d2 <= 0) {
            return new double[] {1, 0, 0};                                  // Corner a.
        }
        final Vector<?> bp = position.copy(DataType.DOUBLE).subtract(b);
        final double d3 = ab.dot(bp);
        final double d4 = ac.dot(bp);
        if (d3 >= 0 && d4 <= d3) {
            return new double[] {0, 1, 0};                                  // Corner b.
        }
        final double vc = d1 * d4 - d3 * d2;
        if (vc <= 0 && d1 >= 0 && d3 <= 0) {
            final double v = d1 / (d1 - d3);
            return new double[] {1 - v, v, 0};                              // Edge ab.
        }
        final Vector<?> cp = position.copy(DataType.DOUBLE).subtract(c);
        final double d5 = ab.dot(cp);
        final double d6 = ac.dot(cp);
        if (d6 >= 0 && d5 <= d6) {
            return new double[] {0, 0, 1};                                  // Corner c.
        }
        final double vb = d5 * d2 - d1 * d6;
        if (vb <= 0 && d2 >= 0 && d6 <= 0) {
            final double w = d2 / (d2 - d6);
            return new double[] {1 - w, 0, w};                              // Edge ac.
        }
        final double va = d3 * d6 - d5 * d4;
        if (va <= 0 && (d4 - d3) >= 0 && (d5 - d6) >= 0) {
            final double w = (d4 - d3) / ((d4 - d3) + (d5 - d6));
            return new double[] {0, 1 - w, w};                              // Edge bc.
        }
        final double v = vb / (va + vb + vc);
        final double w = vc / (va + vb + vc);
        return new double[] {1 - v - w, v, w};                              // Inside.
    }

    /**
     * Returns the nearest points of a segment and a triangle, in 3 dimensions.
     * When the segment touches the triangle, both points are the same.
     *
     * @param  start  start of the segment.
     * @param  end    end of the segment.
     * @param  a      first corner of the triangle.
     * @param  b      second corner of the triangle.
     * @param  c      third corner of the triangle.
     * @return the point of the segment and the point of the triangle nearest to each other.
     */
    public static NearestPoints nearestSegmentTriangle(Vector<?> start, Vector<?> end, Vector<?> a, Vector<?> b, Vector<?> c) {
        final double[] s0 = start.toArrayDouble(), s1 = end.toArrayDouble();
        final double[] pa = a.toArrayDouble(), pb = b.toArrayDouble(), pc = c.toArrayDouble();
        final Intersection.SegmentTriangle hit = Intersection.segmentTriangle(s0, s1, pa, pb, pc, 0);
        double ratio = Double.NaN;
        switch (hit.type()) {
            case INTERIOR, EDGE, VERTEX -> ratio = hit.ratio();
            case COPLANAR -> {
                final double[] normal = Maths.cross(Vectors.subtract(pb, pa), Vectors.subtract(pc, pa));
                if (Vectors.lengthSquare(normal) != 0) {
                    final List<Intersection.SegmentTriangle> inside = Intersection.segmentInTriangle2D(
                            s0, s1, pa, pb, pc, Maths.projectionAxes(normal));
                    if (!inside.isEmpty()) {
                        ratio = inside.get(0).ratio();
                    }
                }
            }
            default -> {}
        }
        if (!Double.isNaN(ratio)) {
            final Vector<?> point = start.copy(DataType.DOUBLE).lerp(end, ratio);
            return new NearestPoints(point, point);
        }
        // Apart: the nearest points are on the ends of the segment or on the edges of the triangle.
        NearestPoints nearest = null;
        for (final Vector<?> point : new Vector<?>[] {start, end}) {
            nearest = nearer(nearest, new NearestPoints(point.copy(DataType.DOUBLE), atWeights(nearestOnTriangle(point, a, b, c), a, b, c)));
        }
        final double[][] corners = {pa, pb, pc};
        for (int i = 0; i < 3; i++) {
            final double[] onSegment = new double[s0.length];
            final double[] onEdge = new double[s0.length];
            distanceSquare(s0, s1, onSegment, corners[i], corners[(i + 1) % 3], onEdge, new double[2], 0);
            nearest = nearer(nearest, new NearestPoints(Vector.of(onSegment), Vector.of(onEdge)));
        }
        return nearest;
    }

    /**
     * Returns the nearest points of two triangles, in 3 dimensions.
     * When the triangles touch, both points are the same.
     *
     * @param  a0  first corner of the first triangle.
     * @param  a1  second corner of the first triangle.
     * @param  a2  third corner of the first triangle.
     * @param  b0  first corner of the second triangle.
     * @param  b1  second corner of the second triangle.
     * @param  b2  third corner of the second triangle.
     * @return the point of the first triangle and the point of the second triangle nearest to each other.
     */
    public static NearestPoints nearestTriangleTriangle(Vector<?> a0, Vector<?> a1, Vector<?> a2,
                                                        Vector<?> b0, Vector<?> b1, Vector<?> b2)
    {
        final Intersection.TriangleTriangle hit = Intersection.triangleTriangle(
                a0.toArrayDouble(), a1.toArrayDouble(), a2.toArrayDouble(),
                b0.toArrayDouble(), b1.toArrayDouble(), b2.toArrayDouble(), 0);
        if (hit.start() != null) {
            final Vector<?> point = Vector.of(hit.start().position());
            return new NearestPoints(point, point);
        }
        // Apart or coplanar: the nearest points include a point on an edge of one of the triangles.
        final Vector<?>[] first = {a0, a1, a2}, second = {b0, b1, b2};
        NearestPoints nearest = null;
        for (int i = 0; i < 3; i++) {
            final int j = (i + 1) % 3;
            nearest = nearer(nearest, nearestSegmentTriangle(first[i], first[j], b0, b1, b2));
            final NearestPoints reverse = nearestSegmentTriangle(second[i], second[j], a0, a1, a2);
            nearest = nearer(nearest, new NearestPoints(reverse.second(), reverse.first()));
        }
        return nearest;
    }

    /**
     * Returns the candidate whose points are the nearest to each other.
     */
    private static NearestPoints nearer(final NearestPoints current, final NearestPoints candidate) {
        return (current == null || candidate.distance() < current.distance()) ? candidate : current;
    }

    /**
     * Returns the position of the given barycentric weights in the triangle of the given corners.
     */
    private static Vector<?> atWeights(final double[] weights, final Vector<?> a, final Vector<?> b, final Vector<?> c) {
        return a.copy(DataType.DOUBLE).combine(weights[0], b, weights[1]).combine(1, c, weights[2]);
    }

    /**
     * Calculate distance between two points.
     *
     * @param p1 first point
     * @param p2 second point
     * @return double, distance
     */
    public static double distance(Vector p1, Vector p2){
        return Math.sqrt(distanceSquare(p1, p2));
    }

    /**
     * Calculate square distance between two points.
     *
     * @param p1 first point
     * @param p2 second point
     * @return double, distance
     */
    public static double distanceSquare(Vector p1, Vector p2){
        final double t0 = p1.get(0) - p2.get(0);
        final double t1 = p1.get(1) - p2.get(1);
        return t0*t0 + t1*t1;
    }

    /**
     * Calculate square distance between two line segments.
     *
     * Adapted from book : Real-TimeCollision Detection by Christer Ericson
     * (ClosestPtSegmentSegment p.149)
     *
     * @param line1Start line 1 start point
     * @param line1End line 1 start point
     * @param buffer1 closest point on line 1
     * @param line2Start line 1 start point
     * @param line2End line 1 start point
     * @param buffer2 closest point on line 2
     * @param ratio size 2 , for each line,
     *  ratio [0..1] of the closest point position between start and end points.
     * @param epsilon tolerance
     * @return distance
     */
    public static double distanceSquare(double[] line1Start, double[] line1End, double[] buffer1,
                                   double[] line2Start, double[] line2End, double[] buffer2,
                                   double[] ratio, double epsilon) {
        final double[] d1 = Vectors.subtract(line1End,line1Start); // Direction vector of segment S1
        final double[] d2 = Vectors.subtract(line2End,line2Start); // Direction vector of segment S2
        final double[] r = Vectors.subtract(line1Start, line2Start);
        final double a = Vectors.dot(d1, d1); // Squared length of segment S1, always nonnegative
        final double e = Vectors.dot(d2, d2); // Squared length of segment S2, always nonnegative
        final double f = Vectors.dot(d2, r);
        // Check if either or both segments degenerate into points
        if (a <= epsilon && e <= epsilon) {
            // Both segments degenerate into points
            ratio[0] = 0;
            ratio[1] = 0;
            System.arraycopy(line1Start, 0, buffer1, 0, line1Start.length);
            System.arraycopy(line2Start, 0, buffer2, 0, line2Start.length);
            final double[] t = Vectors.subtract(buffer1,buffer2);
            return Vectors.dot(t,t);
        }
        if (a <= epsilon) {
            // First segment degenerates into a point
            ratio[0] = 0;
            ratio[1] = Maths.clamp( f/e, 0, 1);
        } else {
            final double c = Vectors.dot(d1, r);
            if (e <= epsilon) {
                // Second segment degenerates into a point
                ratio[0] = Maths.clamp( -c/a, 0, 1);
                ratio[1] = 0;
            } else {
                // The general nondegenerate case starts here
                final double b = Vectors.dot(d1, d2);
                final double denom = a*e-b*b; // Always nonnegative
                // If segments not parallel, compute closest point on L1 to L2 and
                // clamp to segment S1. Else pick arbitrary s (here 0)
                if (denom != 0d) {
                    ratio[0] = Maths.clamp((b*f - c*e) / denom, 0.0f, 1.0f);
                } else {
                    ratio[0] = 0;
                }
                // Compute point on L2 closest to S1(s) using
                // t = Dot((P1 + D1*s) - P2,D2) / Dot(D2,D2) = (b*s + f) / e
                ratio[1] = (b*ratio[0] + f) / e;

                //If t in [0,1] done. Else clamp t, recompute s for the new value
                //of t using s = Dot((P2 + D2*t) - P1,D1) / Dot(D1,D1)= (t*b - c) / a
                //and clamp s to [0, 1]
                if (ratio[1] < 0){
                    ratio[1] = 0;
                    ratio[0] = Maths.clamp(-c / a, 0.0f, 1.0f);
                } else if (ratio[1] > 1){
                    ratio[1] = 1;
                    ratio[0] = Maths.clamp((b - c) / a, 0.0f, 1.0f);
                }

            }
        }

        Vectors.add(line1Start, Vectors.scale(d1, ratio[0]), buffer1);
        Vectors.add(line2Start, Vectors.scale(d2, ratio[1]), buffer2);
        final double[] t = Vectors.subtract(buffer1,buffer2);
        return Vectors.dot(t,t);
    }

    /**
     * Find nearest points between two lines.
     * Only the two first coordinates of the positions are used.
     *
     * @param line1Coords line 1 coordinates
     * @param buffer1 buffer to store nearest point on line 1, of length 2
     * @param line2Coords line 2 coordinates
     * @param buffer2 buffer to store nearest point on line 2, of length 2
     * @param ratio size 2, will store for each line the ratio [0..1] of the nearest point
     *        between the start and end points of the segment where it is
     * @param offset size 2, will store for each line the index of the segment where the nearest point is
     * @param epsilon tolerance factor
     */
    public static void nearest(List<? extends Vector<?>> line1Coords, double[] buffer1,
                               List<? extends Vector<?>> line2Coords, double[] buffer2,
                               double[] ratio, int[] offset, double epsilon){

        double distance = Double.MAX_VALUE;

        final double[] tempRatio = new double[2];
        final double[] tempC1 = new double[buffer1.length];
        final double[] tempC2 = new double[buffer1.length];

        final int nb1 = line1Coords.size()-1;
        final int nb2 = line2Coords.size()-1;

        for(int i=0;i<nb1;i++){
            final Vector<?> s1 = line1Coords.get(i);
            final Vector<?> e1 = line1Coords.get(i+1);
            for(int k=0;k<nb2;k++){
                final Vector<?> s2 = line2Coords.get(k);
                final Vector<?> e2 = line2Coords.get(k+1);

                final double dist = Math.sqrt(distanceSquare(
                                new double[]{s1.get(0),s1.get(1)}, new double[]{e1.get(0),e1.get(1)}, tempC1,
                                new double[]{s2.get(0),s2.get(1)}, new double[]{e2.get(0),e2.get(1)}, tempC2,
                                tempRatio,epsilon));
                if(dist<distance){
                    //keep informations
                    distance = dist;
                    offset[0] = i;
                    offset[1] = k;
                    ratio[0] = tempRatio[0];
                    ratio[1] = tempRatio[1];
                    System.arraycopy(tempC1, 0, buffer1, 0, tempC1.length);
                    System.arraycopy(tempC2, 0, buffer2, 0, tempC2.length);
                }
            }
        }
    }

    /**
     * A point on a polyline, given by the segment where it is and its position along that segment.
     *
     * @param segment  index of the segment, which goes from the point at that index to the next one.
     * @param ratio    position along the segment, from 0 at its start to 1 at its end.
     */
    public record SegmentPoint(int segment, double ratio) {
    }

    /**
     * Finds the point of a polyline nearest to the given point.
     * Only the two first coordinates of the positions are used.
     *
     * @param polyline positions of the polyline, at least two
     * @param point the point to search the nearest point of the polyline for
     * @return the nearest point of the polyline, on the first nearest segment if many are at the same distance
     * @throws IllegalArgumentException if the polyline has less than two positions
     */
    public static SegmentPoint nearestSegment(List<? extends Vector<?>> polyline, Vector<?> point) {
        if (polyline.size() < 2) {
            throw new IllegalArgumentException("A polyline shall have at least two positions.");
        }
        final double x = point.get(0), y = point.get(1);
        SegmentPoint nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int i = 1; i < polyline.size(); i++) {
            final Vector<?> a = polyline.get(i-1), b = polyline.get(i);
            final double ax = a.get(0), ay = a.get(1), bx = b.get(0), by = b.get(1);
            final double projection = Maths.projectionRatio(ax, ay, bx, by, x, y);
            final double ratio = Double.isNaN(projection) ? 0 : Maths.clamp(projection, 0, 1);  // NaN if the segment has no length.
            final double dx = ax + ratio * (bx - ax) - x;
            final double dy = ay + ratio * (by - ay) - y;
            final double distance = dx*dx + dy*dy;
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = new SegmentPoint(i - 1, ratio);
            }
        }
        return nearest;
    }

    /**
     * Point to point distance.
     */
    public static double distance(Point p1, Point p2) {
        ProcessorUtils.ensureSameCRS(p1, p2);
        return distance(p1.getPosition(), p2.getPosition());
    }

}
