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

import java.util.Arrays;
import java.util.List;
import javax.measure.Quantity;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Vectors;
import org.apache.sis.measure.Quantities;
import org.apache.sis.measure.Units;
import org.apache.sis.referencing.CommonCRS;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public class DistanceTest extends AbstractD9IMTest {

    private static final SampleSystem CRS2D = SampleSystem.of(CommonCRS.WGS84.geographic());

    /**
     * Two points at the same position, and a third one at a distance of 1 along the second axis.
     */
    private static final Point POINT_10_5     = GeometryFactory.DEFAULT.createPoint(CRS2D, 10.0, 5.0);
    private static final Point POINT_10_5_BIS = GeometryFactory.DEFAULT.createPoint(CRS2D, 10.0, 5.0);
    private static final Point POINT_10_6     = GeometryFactory.DEFAULT.createPoint(CRS2D, 10.0, 6.0);

    /**
     * Two points in a three-dimensional coordinate reference system, at the same horizontal
     * position but at different heights.
     */
    private static final SampleSystem CRS3D = SampleSystem.of(CommonCRS.WGS84.geographic3D());
    private static final Point POINT_3D_LOW  = GeometryFactory.DEFAULT.createPoint(CRS3D, 10.0, 5.0,   0.0);
    private static final Point POINT_3D_HIGH = GeometryFactory.DEFAULT.createPoint(CRS3D, 10.0, 5.0, 100.0);

    /**
     * Two points using coordinate reference systems which differ by their axis order.
     */
    private static final Point POINT_GEOGRAPHIC = GeometryFactory.DEFAULT.createPoint(CommonCRS.WGS84.geographic());
    private static final Point POINT_NORMALIZED = GeometryFactory.DEFAULT.createPoint(CommonCRS.WGS84.normalizedGeographic());

    /**
     * The distance from an empty geometry to any geometry, including itself, is infinite.
     * The quantity is dimensionless, the empty set having no measurement unit to report.
     */
    private static final Quantity<?> INFINITY = Quantities.create(Double.POSITIVE_INFINITY, Units.UNITY);

    /**
     * The inputs and expected result of a single test of {@code distance(Geometry, Geometry)}.
     *
     * @param input    the geometry on which the operation is invoked.
     * @param other    the other operand.
     * @param expected the expected result, or {@code null} if an exception is expected.
     * @param error    the type of the expected exception, or {@code null} if the operation should succeed.
     */
    private record TestCase(Geometry input,
                            Geometry other,
                            Quantity<?> expected,
                            Class<? extends Exception> error)
    {
    }

    /**
     * All test cases of {@code distance(Geometry, Geometry)}.
     */
    private static final TestCase[] ENTRIES = {
        /*
         * Point to point. The distance is zero when the two points are at the same position, and is
         * otherwise the Pythagorean distance computed in the units of the coordinate system axes.
         * The unit reported is metre in both cases; see the limitation documented on
         * `GeometryProcessor.distance(Geometry, Geometry)`.
         */
        new TestCase(POINT_10_5,       POINT_10_5_BIS,   Quantities.create(0.0, Units.DEGREE), null),
        new TestCase(POINT_10_5,       POINT_10_6,       Quantities.create(1.0, Units.DEGREE), null),
        new TestCase(POINT_10_6,       POINT_10_5,       Quantities.create(1.0, Units.DEGREE), null),
        /*
         * TODO / Limitation: only the first two axes are taken in account, therefore two points
         * at the same horizontal position are reported at a distance of zero whatever the
         * difference of their heights.
         */
        new TestCase(POINT_3D_LOW,     POINT_3D_HIGH,    Quantities.create(0.0, Units.DEGREE), null),
        /*
         * The operation computes in the coordinate reference system of the first geometry,
         * and does not transform the second one.
         */
        new TestCase(POINT_GEOGRAPHIC, POINT_NORMALIZED, null,                                 OperationException.class),
        /*
         * The distance from an empty geometry to any geometry, including itself, is infinite.
         */
        new TestCase(EMPTY_1,          NON_EMPTY,        INFINITY,                             null),
        new TestCase(NON_EMPTY,        EMPTY_1,          INFINITY,                             null),
        new TestCase(EMPTY_1,          EMPTY_1,          INFINITY,                             null),
        new TestCase(EMPTY_1,          EMPTY_2,          INFINITY,                             null)
    };

    /**
     * Tests {@code distance(Geometry, Geometry)} on all declared test cases.
     */
    @Test
    public void testDistance() {
        for (final TestCase entry : ENTRIES) {
            try {
                final Quantity<?> result = new GeometryProcessor().distance(entry.input(), entry.other());
                assertNull(entry.error(), "An exception was expected.");
                assertEquals(entry.expected(), result);
            } catch (Exception ex) {
                if (entry.error() == null || !entry.error().isInstance(ex)) {
                    throw new AssertionError("Unexpected exception for " + entry, ex);
                }
            }
        }
    }

    /**
     * Tests {@code distance(Geometry, Geometry)} between geometries which are not positions.
     * The distance is the shortest one between any position of the first geometry and any
     * position of the second one, and is therefore zero as soon as the two geometries meet.
     *
     * <p>A tolerance threshold is used because two of the expected distances are irrational,
     * contrarily to the distances between the positions tested above.</p>
     */
    @Test
    public void testDistanceBetweenShapes() {
        final GeometryProcessor processor = new GeometryProcessor();
        assertEquals(20, distance(processor, LINE_BOTTOM, LINE_FAR), TOLERANCE, "Two parallel curves 20 apart.");
        assertEquals(10, distance(processor, SQUARE, LINE_FAR), TOLERANCE, "A curve 10 above the top edge of a square.");
        assertEquals(0, distance(processor, SQUARE, SQUARE_TOUCHING), TOLERANCE, "Two squares sharing an edge.");
        assertEquals(0, distance(processor, SQUARE, POINT_CENTER), TOLERANCE, "A position inside a square.");
        assertEquals(0, distance(processor, SQUARE, LINE_CROSSING), TOLERANCE, "A curve passing through a square.");
        /*
         * From (20 20) to the nearest corner (10 10) of the square, and from that same corner
         * to the nearest corner (20 20) of the other square.
         */
        final double diagonal = 10 * Math.sqrt(2);
        assertEquals(diagonal, distance(processor, POINT_OUTSIDE, SQUARE), TOLERANCE, "A position diagonally away from the nearest corner of a square.");
        assertEquals(diagonal, distance(processor, SQUARE, SQUARE_DISJOINT), TOLERANCE, "Two squares diagonally away from each other.");
    }

    /**
     * Returns the distance between the two given geometries as a plain number.
     */
    private static double distance(final GeometryProcessor processor,
                                   final Geometry source, final Geometry target)
    {
        final Quantity<?> result = processor.distance(source, target);
        assertEquals(Units.DEGREE, result.getUnit(), "The distance shall be expressed in the unit of the axes.");
        return result.getValue().doubleValue();
    }

    /**
     * Returns a vector of the given values.
     */
    private static Vector<?> vector(final double... values) {
        return Vectors.create(values, DataType.DOUBLE);
    }

    /**
     * Tests {@code Distance.nearestSegment(…)}, which clamps the nearest point inside the segments.
     */
    @Test
    public void testNearestSegment() {
        final List<Vector<?>> polyline = List.of(vector(0,0), vector(4,0), vector(4,4));
        assertEquals(new Distance.SegmentPoint(0, 0.25), Distance.nearestSegment(polyline, vector( 1,  2)));
        assertEquals(new Distance.SegmentPoint(1, 0.75), Distance.nearestSegment(polyline, vector( 5,  3)));
        assertEquals(new Distance.SegmentPoint(0, 0),    Distance.nearestSegment(polyline, vector(-2, -1)), "Before the start");
        //a segment without length is a point.
        assertEquals(new Distance.SegmentPoint(1, 0.5), Distance.nearestSegment(List.of(vector(0,0), vector(0,0), vector(2,0)), vector(1, 1)));
        assertThrows(IllegalArgumentException.class, () -> Distance.nearestSegment(List.of(vector(0,0)), vector(1, 1)));
    }

    private static Sphere sphere(final double x, final double y, final double z, final double radius) {
        return GeometryFactory.DEFAULT.createSphere(GeometryFactory.DEFAULT.createDataPoints(CRS_3D, x, y, z), radius);
    }

    private static Capsule capsule(final double r1, final double r2, final double... axis) {
        final Capsule capsule = GeometryFactory.DEFAULT.createCapsule(GeometryFactory.DEFAULT.createDataPoints(CRS_3D, axis));
        capsule.setRadiusBottom(r1);
        capsule.setRadiusTop(r2);
        return capsule;
    }

    /**
     * Tests {@link Distance#signedDistance(Geometry, Geometry)} with spheres.
     */
    @Test
    public void testSignedDistanceOfSpheres() {
        assertEquals( 2,   Distance.signedDistance(sphere(0, 0, 0, 1), sphere(5, 0, 0, 2)), TOLERANCE);
        assertEquals(-3,   Distance.signedDistance(sphere(0, 0, 0, 3), sphere(1, 0, 0, 1)), TOLERANCE);
        assertEquals( 1.5, Distance.signedDistance(sphere(3, 0, 1, 0.5), capsule(1, 1, 0,0,0, 0,0,2)), TOLERANCE);
        assertEquals( 0.6622776601683795, Distance.signedDistance(capsule(2, 1, 0,0,0, 0,0,2), sphere(3, 0, 1, 0.5)), TOLERANCE);
        assertEquals( 2,   Distance.signedDistance(sphere(5, 1, 1, 1), BOX_3D), TOLERANCE);
        assertEquals( 3,   Distance.signedDistance(sphere(1, 2, 0, 2), PLANE_Z5), TOLERANCE);
        assertEquals(-1,   Distance.signedDistance(PLANE_Z5, sphere(1, 2, 6, 2)), TOLERANCE);
    }

    /**
     * Tests {@link Distance#signedDistance(Geometry, Geometry)} with capsules of different radii.
     */
    @Test
    public void testSignedDistanceOfCapsules() {
        final Capsule cone  = capsule(2, 1, 0,0,0, 0,0,2);
        final Capsule other = capsule(0.5, 0.5, 4,-1,1, 4,1,1);
        assertEquals(1.6231056256176606, Distance.signedDistance(cone, other), TOLERANCE);     // √17 − 2.5
        assertEquals(1.6231056256176606, Distance.signedDistance(other, cone), TOLERANCE);
        assertEquals(1, Distance.signedDistance(cone, new BBox(CRS_3D, 3,-1,-1, 5,1,1)), TOLERANCE);
        assertEquals(2, Distance.signedDistance(cone, PLANE_Z5), TOLERANCE);
    }

    /**
     * The signed distance needs a sphere or a capsule, in the same reference system as the other geometry.
     */
    @Test
    public void testSignedDistanceUnsupported() {
        assertThrows(UnsupportedOperationException.class, () -> Distance.signedDistance(BOX_3D, PLANE_Z5));
        assertThrows(OperationException.class, () -> Distance.signedDistance(sphere(0, 0, 0, 1), SQUARE));
    }

    private static final Vector<?> A = Vector.of(0, 0, 0), B = Vector.of(4, 0, 0), C = Vector.of(0, 4, 0);

    private static Triangle triangle(final double... corners) {
        final double[] closed = Arrays.copyOf(corners, 12);
        System.arraycopy(corners, 0, closed, 9, 3);
        return GeometryFactory.DEFAULT.createTriangle(GeometryFactory.DEFAULT.createLinearRing(
                GeometryFactory.DEFAULT.createDataPoints(CRS_3D, closed)));
    }

    private static void assertNearest(final double[] first, final double[] second, final Distance.NearestPoints actual) {
        assertArrayEquals(first,  actual.first().toArrayDouble(),  TOLERANCE, "first");
        assertArrayEquals(second, actual.second().toArrayDouble(), TOLERANCE, "second");
    }

    /**
     * Tests {@link Distance#nearestOnTriangle(Vector, Vector, Vector, Vector)} in each region around the triangle
     * (0 0 0), (4 0 0), (0 4 0).
     */
    @Test
    public void testNearestOnTriangle() {
        assertArrayEquals(new double[] {0.5,  0.25, 0.25}, Distance.nearestOnTriangle(Vector.of( 1,  1, 5), A, B, C), TOLERANCE);
        assertArrayEquals(new double[] {1,    0,    0},    Distance.nearestOnTriangle(Vector.of(-2, -3, 0), A, B, C), TOLERANCE);
        assertArrayEquals(new double[] {0,    1,    0},    Distance.nearestOnTriangle(Vector.of( 6, -1, 0), A, B, C), TOLERANCE);
        assertArrayEquals(new double[] {0,    0,    1},    Distance.nearestOnTriangle(Vector.of(-1,  6, 2), A, B, C), TOLERANCE);
        assertArrayEquals(new double[] {0.5,  0.5,  0},    Distance.nearestOnTriangle(Vector.of( 2, -3, 1), A, B, C), TOLERANCE);
        assertArrayEquals(new double[] {0.75, 0,    0.25}, Distance.nearestOnTriangle(Vector.of(-2,  1, 0), A, B, C), TOLERANCE);
        assertArrayEquals(new double[] {0,    0.5,  0.5},  Distance.nearestOnTriangle(Vector.of( 3,  3, 0), A, B, C), TOLERANCE);
    }

    /**
     * Tests {@link Distance#nearestSegmentTriangle(Vector, Vector, Vector, Vector, Vector)}.
     */
    @Test
    public void testNearestSegmentTriangle() {
        assertNearest(new double[] {1, 1, 2}, new double[] {1, 1, 0},
                Distance.nearestSegmentTriangle(Vector.of(1, 1, 2), Vector.of(1, 1, 5), A, B, C));
        assertNearest(new double[] {1, 1, 0}, new double[] {1, 1, 0},
                Distance.nearestSegmentTriangle(Vector.of(1, 1, -1), Vector.of(1, 1, 1), A, B, C));
        assertNearest(new double[] {6, 0, 1}, new double[] {4, 0, 0},
                Distance.nearestSegmentTriangle(Vector.of(6, 1, 1), Vector.of(6, -1, 1), A, B, C));
        assertNearest(new double[] {0, 1, 0}, new double[] {0, 1, 0},
                Distance.nearestSegmentTriangle(Vector.of(-1, 1, 0), Vector.of(5, 1, 0), A, B, C));
    }

    /**
     * Tests {@link Distance#nearestTriangleTriangle(Vector, Vector, Vector, Vector, Vector, Vector)}.
     */
    @Test
    public void testNearestTriangleTriangle() {
        assertEquals(3, Distance.nearestTriangleTriangle(A, B, C,
                Vector.of(1, 1, 3), Vector.of(2, 1, 3), Vector.of(1, 2, 3)).distance(), TOLERANCE);
        assertEquals(0, Distance.nearestTriangleTriangle(A, B, C,
                Vector.of(1, 1, -1), Vector.of(1, 1, 1), Vector.of(2, 2, 1)).distance(), TOLERANCE);
        assertNearest(new double[] {4, 0, 0}, new double[] {6, 0, 1}, Distance.nearestTriangleTriangle(A, B, C,
                Vector.of(6, 1, 1), Vector.of(6, -1, 1), Vector.of(7, 0, 1)));
    }

    /**
     * Tests the distance between triangles, and between a point and a triangle, in 3 dimensions.
     */
    @Test
    public void testDistanceOfTriangles() {
        final GeometryProcessor processor = new GeometryProcessor();
        final Triangle base = triangle(0, 0, 0,  4, 0, 0,  0, 4, 0);
        assertEquals(3, processor.distance(base, triangle(1, 1, 3,  2, 1, 3,  1, 2, 3)).getValue().doubleValue(), TOLERANCE);
        assertEquals(3, processor.distance(GeometryFactory.DEFAULT.createPoint(CRS_3D, 1, 2, 8), TRIANGLE_3D).getValue().doubleValue(), TOLERANCE);
        assertEquals(3, processor.distance(TRIANGLE_3D, GeometryFactory.DEFAULT.createPoint(CRS_3D, 1, 2, 8)).getValue().doubleValue(), TOLERANCE);
    }

    /**
     * Tests {@link Triangle#nearest(Vector)}, which interpolates the attributes of the triangle.
     */
    @Test
    public void testTriangleNearest() {
        final Point nearest = TRIANGLE_3D.nearest(Vector.of(1, 2, 8));
        assertArrayEquals(new double[] {1, 2, 5}, nearest.getPosition().toArrayDouble(), TOLERANCE);
        assertEquals(22.5, nearest.getAttribute(ATT_TEST).get(0), TOLERANCE);
    }
}
