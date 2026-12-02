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
import java.util.stream.Stream;
import javax.measure.Quantity;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.HyperPlane;
import org.apache.sis.geometries.OBBox;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Vectors;
import org.apache.sis.measure.Units;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public class DistanceTest extends AbstractD9IMTest {

    /**
     * Returns the test cases declared in {@code DistanceTest.adoc}.
     * This method is public because JUnit cannot open the package of a named module.
     *
     * @return the test cases.
     */
    public static Stream<AsciiDocTestCase> cases() {
        return AsciiDocTestCase.read(DistanceTest.class, "DistanceTest.adoc");
    }

    /**
     * Tests {@code distance(Geometry, Geometry)} on one test case of {@code DistanceTest.adoc}.
     *
     * @param test  the test case.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    public void testDistance(final AsciiDocTestCase test) {
        final Geometry input = test.geometry("input");
        final Geometry other = test.geometry("other");
        if (test.expectsError()) {
            test.assertError(() -> new GeometryProcessor().distance(input, other));
        } else {
            assertEquals(test.quantity("result"), new GeometryProcessor().distance(input, other), test.description());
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
        assertEquals(-7,   Distance.signedDistance(sphere(1, 2, 0, 2), PLANE_Z5), TOLERANCE);     // Inside the half-space.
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
        assertEquals( 1, Distance.signedDistance(cone, new BBox(CRS_3D, 3,-1,-1, 5,1,1)), TOLERANCE);
        assertEquals(-7, Distance.signedDistance(cone, PLANE_Z5), TOLERANCE);       // Lowest point at z = −2.
    }

    /**
     * Tests {@link Distance#signedDistance(Geometry, Geometry)} with boxes, which overlap by the depth
     * of the shortest translation separating them.
     */
    @Test
    public void testSignedDistanceOfBoxes() {
        assertEquals(-1,                  Distance.signedDistance(BOX_3D, new BBox(CRS_3D, 1,1,1, 3,3,3)), TOLERANCE);
        assertEquals( 1.7320508075688772, Distance.signedDistance(BOX_3D, new BBox(CRS_3D, 3,3,3, 4,4,4)), TOLERANCE);
        assertEquals(-1.5, Distance.signedDistance(new BBox(CRS_3D, -5,-1,-1, 5,1,1), new BBox(CRS_3D, -1,-5,-0.5, 1,5,0.5)),
                     TOLERANCE, "Crossing bars, separated along the third axis.");
        assertEquals(-5,   Distance.signedDistance(BOX_3D, PLANE_Z5), TOLERANCE, "Box inside the half-space.");
        assertEquals(-0.5, Distance.signedDistance(BOX_3D, new Plane(CRS_3D, Vector.of(0.0, 0.0, 0.5), Vector.of(0.0, 0.0, 1.0))),
                     TOLERANCE, "Box crossing a sheet, pushed to the side where it is the most.");
    }

    /**
     * Tests {@link Distance#signedDistance(Geometry, Geometry)} with a capsule crossing planes.
     * The capsule overlaps the sheet by the depth needed to move it entirely on one side,
     * which is more than the depth of the ball reaching the deepest.
     */
    @Test
    public void testSignedDistanceToPlanes() {
        final Plane sheet = new Plane(CRS_3D, Vector.of(0.0, 0.0, 1.0), Vector.of(0.0, 0.0, 1.0));
        assertEquals(-1.5, Distance.signedDistance(capsule(0.5, 0.5, 0,0,0, 0,0,4), sheet), TOLERANCE);
        assertEquals(-1.5, Distance.signedDistance(capsule(0.5, 0.5, 0,0,4, 0,0,8), PLANE_Z5), TOLERANCE);
        assertEquals( 2.5, Distance.signedDistance(sheet, capsule(0.5, 0.5, 0,0,4, 0,0,8)), TOLERANCE);
    }

    /**
     * Tests {@code signedDistance(Geometry, Geometry)} of the geometry processor.
     */
    @Test
    public void testProcessorSignedDistance() {
        final GeometryProcessor processor = new GeometryProcessor();
        assertEquals(-1, processor.signedDistance(BOX_3D, new BBox(CRS_3D, 1,1,1, 3,3,3)).getValue().doubleValue(), TOLERANCE);
        assertEquals( 2, processor.signedDistance(sphere(5, 1, 1, 1), BOX_3D).getValue().doubleValue(), TOLERANCE);
        assertEquals(-1, BOX_3D.signedDistance(new BBox(CRS_3D, 1,1,1, 3,3,3)).getValue().doubleValue(), TOLERANCE, "Geometry method.");
    }

    /**
     * Returns an oriented box of the given center and half axes.
     */
    private static OBBox box(final Vector<?> center, final Vector<?> xAxis, final Vector<?> yAxis, final Vector<?> zAxis) {
        final OBBox box = new OBBox(CRS_3D);
        box.setCenter(center);
        box.setXAxis(xAxis);
        box.setYAxis(yAxis);
        box.setZAxis(zAxis);
        return box;
    }

    /**
     * Asserts that the nearest points of two solids are the given positions.
     */
    private static void assertNearestSolids(final double[] first, final double[] second, final Geometry a, final Geometry b) {
        assertNearest(first, second, Distance.nearestSolids(a, b).orElseThrow());
    }

    /**
     * Tests {@link Distance#nearestSolids(Geometry, Geometry)} with points, spheres and capsules.
     */
    @Test
    public void testNearestSolidsOfBalls() {
        assertNearestSolids(new double[] {1, 0, 0}, new double[] {3, 0, 0}, sphere(0, 0, 0, 1), sphere(5, 0, 0, 2));
        assertNearestSolids(new double[] {4, 1, 1}, new double[] {2, 1, 1}, sphere(5, 1, 1, 1), BOX_3D);
        assertNearestSolids(new double[] {2, 0, 0}, new double[] {3, 0, 0},
                capsule(2, 1, 0,0,0, 0,0,2), new BBox(CRS_3D, 3,-1,-1, 5,1,1));
        assertNearestSolids(new double[] {4, 0, 1}, new double[] {1, 0, 1},
                GeometryFactory.DEFAULT.createPoint(CRS_3D, 4.0, 0.0, 1.0), capsule(1, 1, 0,0,0, 0,0,2));
        assertTrue(Distance.nearestSolids(sphere(0, 0, 0, 3), sphere(1, 0, 0, 1)).isEmpty(), "Overlapping spheres.");
    }

    /**
     * Tests {@link Distance#nearestSolids(Geometry, Geometry)} with boxes.
     * The oriented box has a ridge parallel to (0 1 -1) crossing at distance 1 the edge (y = 2, z = 2) of the cube,
     * so the nearest points are on two edges and on no vertex.
     */
    @Test
    public void testNearestSolidsOfBoxes() {
        assertNearestSolids(new double[] {2, 2, 2}, new double[] {3, 3, 3}, BOX_3D, new BBox(CRS_3D, 3,3,3, 4,4,4));
        final OBBox ridge = box(Vector.of(1.0, 3.7071067811865475, 3.7071067811865475),
                                Vector.of(0.7071067811865476,  0.5,  0.5),
                                Vector.of(0.7071067811865476, -0.5, -0.5),
                                Vector.of(0.0, 0.7071067811865476, -0.7071067811865476));
        assertNearestSolids(new double[] {1, 2, 2}, new double[] {1, 2.7071067811865475, 2.7071067811865475}, BOX_3D, ridge);
        assertNearestSolids(new double[] {1, 2.7071067811865475, 2.7071067811865475}, new double[] {1, 2, 2}, ridge, BOX_3D);
        assertTrue(Distance.nearestSolids(BOX_3D, new BBox(CRS_3D, 1,1,1, 3,3,3)).isEmpty(), "Overlapping boxes.");
        assertTrue(Distance.nearestSolids(new BBox(CRS_3D, -5,-1,-1, 5,1,1), new BBox(CRS_3D, -1,-5,-0.5, 1,5,0.5)).isEmpty(),
                   "Crossing bars, without any corner inside the other bar.");
    }

    /**
     * Tests {@link Distance#nearestSolids(Geometry, Geometry)} with a hyperplane, which is the half-space
     * opposite to its normal, and with a plane, which is a sheet without side.
     */
    @Test
    public void testNearestSolidsOfPlanes() {
        final Plane sheet = new Plane(CRS_3D, Vector.of(0.0, 0.0, 5.0), Vector.of(0.0, 0.0, 1.0));
        assertNearestSolids(new double[] {1, 2, 6}, new double[] {1, 2, 5}, sphere(1, 2, 8, 2), PLANE_Z5);
        assertNearestSolids(new double[] {1, 2, 5}, new double[] {1, 2, 6}, PLANE_Z5, sphere(1, 2, 8, 2));
        assertTrue(Distance.nearestSolids(sphere(1, 2, 0, 2), PLANE_Z5).isEmpty(), "Sphere inside the half-space.");
        assertNearestSolids(new double[] {1, 2, 2}, new double[] {1, 2, 5}, sphere(1, 2, 0, 2), sheet);
        assertTrue(Distance.nearestSolids(BOX_3D, new Plane(CRS_3D, Vector.of(0.0, 0.0, 1.0), Vector.of(0.0, 0.0, 1.0))).isEmpty(),
                   "Box crossing the sheet.");
        assertThrows(UnsupportedOperationException.class, () -> Distance.nearestSolids(sheet, PLANE_Z5));
    }

    /**
     * Tests {@code distance(Geometry, Geometry)} between solids in 3 dimensions.
     * The distance is zero when the solids overlap.
     */
    @Test
    public void testDistanceOfSolids() {
        final GeometryProcessor processor = new GeometryProcessor();
        final HyperPlane below = new HyperPlane(CRS_3D, Vector.of(0.0, 0.0, -1.0), Vector.of(0.0, 0.0, 1.0));
        final Plane sheet = new Plane(CRS_3D, Vector.of(0.0, 0.0, 3.0), Vector.of(0.0, 0.0, 1.0));
        final OBBox diamond = box(Vector.of(5.0, 1.0, 1.0),
                                  Vector.of( 0.7071067811865476, 0.7071067811865476, 0.0),
                                  Vector.of(-0.7071067811865476, 0.7071067811865476, 0.0),
                                  Vector.of(0.0, 0.0, 1.0));
        assertEquals(1, processor.distance(BOX_3D, below).getValue().doubleValue(), TOLERANCE, "Box above a half-space.");
        assertEquals(1, processor.distance(BOX_3D, sheet).getValue().doubleValue(), TOLERANCE, "Box below a sheet.");
        assertEquals(1.5857864376269049, processor.distance(BOX_3D, diamond).getValue().doubleValue(), TOLERANCE, "3 − √2");
        assertEquals(1.6231056256176606, processor.distance(capsule(2, 1, 0,0,0, 0,0,2), capsule(0.5, 0.5, 4,-1,1, 4,1,1))
                                                  .getValue().doubleValue(), TOLERANCE, "√17 − 2.5");
        assertEquals(0, processor.distance(sphere(1, 2, 0, 2), PLANE_Z5).getValue().doubleValue(), TOLERANCE, "Inside the half-space.");
        assertEquals(0, sphere(0, 0, 0, 1).distance(sphere(0, 0, 0, 3)).getValue().doubleValue(), TOLERANCE, "Inside another sphere.");
    }

    /**
     * The signed distance needs solids in the same reference system, not both planes.
     */
    @Test
    public void testSignedDistanceUnsupported() {
        final Plane sheet = new Plane(CRS_3D, Vector.of(0.0, 0.0, 1.0), Vector.of(0.0, 0.0, 1.0));
        assertThrows(UnsupportedOperationException.class, () -> Distance.signedDistance(sheet, PLANE_Z5));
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
