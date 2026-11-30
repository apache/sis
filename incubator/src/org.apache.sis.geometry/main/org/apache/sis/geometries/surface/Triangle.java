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
package org.apache.sis.geometries.surface;

import java.util.Collections;
import java.util.List;
import javax.measure.Quantity;
import static org.opengis.annotation.Specification.ISO_19107;
import org.opengis.annotation.UML;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.curve.LinearRing;
import org.apache.sis.geometries.internal.shared.Curves;
import org.apache.sis.geometries.internal.shared.DefaultTriangle;
import org.apache.sis.geometries.operation.Distance;
import org.apache.sis.geometries.operation.simplify.greedyinsert.WTriangle;
import org.apache.sis.geometries.operation.triangulate.delaunay.OrientedTriangle;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Maths;
import org.apache.sis.maths.NDRange;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vector2D;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.measure.Quantities;


/**
 * A planar polygon with linear edges defined by three corners.
 *
 * <p>Constraints:</p>
 * <ul>
 *   <li>The three corners are distinct and non-collinear.</li>
 *   <li>A triangle has no interior ring, therefore no hole.</li>
 *   <li>The exterior ring is a cycle: its first and last positions are identical, so it holds
 *       4 positions for 3 corners.</li>
 * </ul>
 *
 * <p>Note: a position of a triangle can be located by barycentric coordinates, three non-negative
 * numbers <var>c</var><sub>1</sub>, <var>c</var><sub>2</sub>, <var>c</var><sub>3</sub> summing to 1,
 * so that <var>P</var> = <var>c</var><sub>1</sub><var>P</var><sub>1</sub> +
 * <var>c</var><sub>2</sub><var>P</var><sub>2</sub> + <var>c</var><sub>3</sub><var>P</var><sub>3</sub>.
 * Triangles are the building blocks of {@link TriangulatedSurface}.</p>
 *
 * TODO : declare and implement all methods from OGC Simple Feature Access
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see ISO 19107:2019 - 8.1.6
 */
@UML(identifier="Triangle", specification=ISO_19107)
public sealed interface Triangle extends Polygon
        permits DefaultTriangle,
                WTriangle,
                OrientedTriangle
{

    static final String TYPE = "TRIANGLE";

    /**
     * Returns {@link GeometryType#TRIANGLE}.
     *
     * @see ISO 19107:2019 - 6.4.4.23
     */
    @Override
    default GeometryType getGeometryType() {
        return GeometryType.TRIANGLE;
    }

    /**
     * Triangles points.
     * First and last point are identical.
     *
     * @return empty if triangle is empty, or of size 4.
     *
     * @see ISO 19107:2019 - 8.1.6
     */
    @Override
    LinearRing getExteriorRing();

    /**
     * Returns an empty list, since a triangle has no hole.
     *
     * @see ISO 19107:2019 - 8.1.6
     */
    @Override
    default List<LinearRing> getInteriorRings() {
        return Collections.emptyList();
    }

    @Override
    default CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return getExteriorRing().getCoordinateReferenceSystem();
    }

    @Override
    default void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
        getExteriorRing().setCoordinateReferenceSystem(cs);
    }

    /**
     * Returns the {@linkplain #getExteriorRing() exterior ring}: a triangle has no hole,
     * so the ring through its three corners is its whole boundary.
     */
    @Override
    default Geometry getBoundary() {
        return getExteriorRing();
    }

    @Override
    default Envelope getEnvelope() {
        final DataPoints exterior = getExteriorRing().getDataPoints();
        final Vector<?> first = exterior.getPosition(0).copy(DataType.DOUBLE);
        final NDRange env = new NDRange(getCoordinateReferenceSystem(), first, first);
        env.add(exterior.getPosition(1));
        env.add(exterior.getPosition(2));
        return env;
    }

    /**
     * Returns the area of this triangle, measured in its plane, which may have any orientation
     * in a 3-dimensional space.
     */
    @Override
    default Quantity<?> getArea() {
        return Quantities.create(Curves.ringArea(getExteriorRing().getDataPoints()), Geometries.getAreaUnit(this));
    }

    /**
     * Returns the point at equal weights of the three corners. Each attribute, the position included,
     * is interpolated between the corners as declared by its
     * {@linkplain DataPointsType#getAttributeInterpolation(String) attribute interpolation}.
     *
     * @return the centroid of this triangle, or {@code null} if this triangle is empty.
     *
     * @see ISO 19107:2019 - 6.4.4.8
     */
    @Override
    default Point getCentroid() {
        if (isEmpty()) {
            return null;
        }
        final double third = 1.0 / 3;
        return getExteriorRing().getDataPoints().getInterpolatedPoint(new int[] {0, 1, 2}, new double[] {third, third, third});
    }

    /**
     * Returns the {@linkplain #getCentroid() centroid}, which is always inside a triangle.
     *
     * @see ISO 19107:2019 - 6.4.4.19
     */
    @Override
    default Point getRepresentativePoint() {
        return getCentroid();
    }

    /**
     * Returns the {@linkplain #getCentroid() centroid}, which is always inside a triangle.
     */
    @Override
    default Point getPointOnSurface() {
        return getCentroid();
    }

    /**
     * Compute point distance to triangle.
     * @param pt point to evaluate
     * @return point distance to triangle
     */
    default double distance(Vector pt) {
        final DataPoints exterior = getExteriorRing().getDataPoints();
        final Vector<?> p0 = exterior.getPosition(0);
        final Vector<?> p1 = exterior.getPosition(1);
        final Vector<?> p2 = exterior.getPosition(2);
        Vector<?> normal = Maths.calculateNormal(p0, p1, p2);
        double planD = normal.dot(p0);
        return Maths.distance(pt, normal, planD);
    }

    /**
     * Returns a read-only view of the point of this triangle at the given barycentric weights.
     * Each attribute is interpolated between the three corners as declared by its
     * {@linkplain DataPointsType#getAttributeInterpolation(String) attribute interpolation},
     * every time it is requested.
     *
     * @param  weights  barycentric weight of each corner.
     * @return a view of the interpolated point.
     *
     * @see DataPoints#viewInterpolatedPoint(int[], double[])
     */
    default Point interpolate(double[] weights) {
        return getExteriorRing().getDataPoints().viewInterpolatedPoint(new int[] {0, 1, 2}, weights);
    }

    /**
     * Returns the point of this triangle nearest to the given position, with the attributes of this triangle
     * interpolated at that point.
     *
     * @param  position  the position for which to find the nearest point.
     * @return the point of this triangle nearest to the given position, independent of this triangle.
     *
     * @see Distance#nearestOnTriangle(Vector, Vector, Vector, Vector)
     */
    default Point nearest(Vector<?> position) {
        final DataPoints corners = getExteriorRing().getDataPoints();
        return corners.getInterpolatedPoint(new int[] {0, 1, 2}, Distance.nearestOnTriangle(position,
                corners.getPosition(0), corners.getPosition(1), corners.getPosition(2)));
    }

    /**
     * Returns the barycentric weights of the given position relative to the three corners of this triangle.
     *
     * <ul>
     *   <li>Computed in all dimensions of the coordinate system. A position outside the plane
     *       of this triangle gets the weights of its projection on that plane.</li>
     *   <li>The weights sum to 1. Some of them are negative if the position is outside this triangle.</li>
     *   <li>The weights are NaN if this triangle is degenerate.</li>
     * </ul>
     *
     * @param  position  the position for which to compute the weights.
     * @return barycentric weight of each corner, in the order of the corners.
     *
     * @see #interpolate(double[])
     */
    default double[] getBarycentricValue(Vector<?> position) {
        final DataPoints corners = getExteriorRing().getDataPoints();
        final Vector<?> origin = corners.getPosition(0).copy(DataType.DOUBLE);
        final Vector<?> edge1  = corners.getPosition(1).copy(DataType.DOUBLE).subtract(origin);
        final Vector<?> edge2  = corners.getPosition(2).copy(DataType.DOUBLE).subtract(origin);
        final Vector<?> offset = position.copy(DataType.DOUBLE).subtract(origin);
        final double d11 = edge1.dot(edge1);
        final double d12 = edge1.dot(edge2);
        final double d22 = edge2.dot(edge2);
        final double p1  = offset.dot(edge1);
        final double p2  = offset.dot(edge2);
        final double denominator = d11 * d22 - d12 * d12;
        final double v = (d22 * p1 - d12 * p2) / denominator;
        final double w = (d11 * p2 - d12 * p1) / denominator;
        return new double[] {1 - v - w, v, w};
    }

    /**
     * Test if point is inside triangle and return it's barycentric weights.
     * This method first test a bounding box intersection then using side algorithm
     * and finally segment distant using given tolerance.
     *
     * Explications provided here :
     * https://totologic.blogspot.com/2014/01/accurate-point-in-triangle-test.html
     *
     * @param x1 triangle first point X
     * @param y1 triangle first point Y
     * @param x2 triangle second point X
     * @param y2 triangle second point Y
     * @param x3 triangle third point X
     * @param y3 triangle third point Y
     * @param x point X
     * @param y point Y
     * @param epsilon bounding box margin
     * @param nullIfOutside return null if point is outside the triangle
     * @return [a,b,c] weights
     */
    static double[] getBarycentricValue2D(double x1, double y1, double x2, double y2, double x3, double y3, double x, double y, double epsilon, boolean nullIfOutside) {
        if (nullIfOutside) {
            if (!Maths.isPointInTriangle_BoundingBox(x1, y1, x2, y2, x3, y3, x, y, epsilon)) {
                return null;
            }
            final double[] bary = Maths.getBarycentricValue2D(x1, y1, x2, y2, x3, y3, x, y);
            final boolean inTriangle = (bary[1] >= 0.0 && bary[2] >= 0.0 && (bary[1] + bary[2]) <= 1.0);
            if (inTriangle) {
                return bary;
            }

            if (epsilon > 0.0) {
                //point might be very close to segments
                if (Maths.distanceSquare(x1, y1, x2, y2, x, y) <= epsilon) {
                    //compute weights based on distance, clamp to ends
                    double ratio = Maths.clamp(Maths.projectionRatio(x1, y1, x2, y2, x, y), 0.0, 1.0);
                    bary[0] = 1.0 - ratio;
                    bary[1] = ratio;
                    bary[2] = 0.0;
                    return bary;
                }
                if (Maths.distanceSquare(x2, y2, x3, y3, x, y) <= epsilon) {
                    //compute weights based on distance, clamp to ends
                    double ratio = Maths.clamp(Maths.projectionRatio(x2, y2, x3, y3, x, y), 0.0, 1.0);
                    bary[0] = 0.0;
                    bary[1] = 1.0 - ratio;
                    bary[2] = ratio;
                    return bary;
                }
                if (Maths.distanceSquare(x3, y3, x1, y1, x, y) <= epsilon) {
                    //compute weights based on distance, clamp to ends
                    double ratio = Maths.clamp(Maths.projectionRatio(x3, y3, x1, y1, x, y), 0.0, 1.0);
                    bary[0] = ratio;
                    bary[1] = 0.0;
                    bary[2] = 1.0 - ratio;
                    return bary;
                }
            }

            //point is outside triangle
            return null;
        } else {
            return Maths.getBarycentricValue2D(x1, y1, x2, y2, x3, y3, x, y);
        }
    }

    static Double interpolate2D(Vector3D.Double a, Vector3D.Double b, Vector3D.Double c, Vector2D.Double p){
        final double v0x = b.x-a.x;
        final double v0y = b.y-a.y;
        final double v1x = c.x-a.x;
        final double v1y = c.y-a.y;
        final double v2x = p.x-a.x;
        final double v2y = p.y-a.y;
        final double d00 = v0x * v0x + v0y * v0y;
        final double d01 = v0x * v1x + v0y * v1y;
        final double d11 = v1x * v1x + v1y * v1y;
        final double d20 = v2x * v0x + v2y * v0y;
        final double d21 = v2x * v1x + v2y * v1y;
        final double denom = d00 * d11 - d01 * d01;
        final double v = (d11 * d20 - d01 * d21) / denom;
        final double w = (d00 * d21 - d01 * d20) / denom;
        final double u = 1.0 - v - w;

        if (v >= 0.0 && w >= 0.0 && (v + w) <= 1.0) {
            //point is in this triangle, interpolate Z
            return u * a.z
                 + v * b.z
                 + w * c.z;
         }
        return null;
    }

}
