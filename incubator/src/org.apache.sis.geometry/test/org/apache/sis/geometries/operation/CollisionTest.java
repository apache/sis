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

import java.util.Optional;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.HyperPlane;
import org.apache.sis.geometries.OBBox;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link Collision}. The cases of spheres, capsules, boxes and half-spaces are those of the physics
 * of the KHR glTF extensions, the first ones are the 3D cases of the un-lib {@code CollisionTest}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class CollisionTest extends AbstractD9IMTest {
    /**
     * Cosine and sine of 45°.
     */
    private static final double S = 0.7071067811865476;

    private static Sphere sphere(final double x, final double y, final double z, final double radius) {
        return GeometryFactory.DEFAULT.createSphere(GeometryFactory.DEFAULT.createDataPoints(CRS_3D, x, y, z), radius);
    }

    private static Capsule capsule(final double r1, final double r2, final double... axis) {
        final Capsule capsule = GeometryFactory.DEFAULT.createCapsule(GeometryFactory.DEFAULT.createDataPoints(CRS_3D, axis));
        capsule.setRadiusBottom(r1);
        capsule.setRadiusTop(r2);
        return capsule;
    }

    private static HyperPlane halfSpace(final double y, final double ny) {
        return new HyperPlane(CRS_3D, Vector.of(0.0, y, 0.0), Vector.of(0.0, ny, 0.0));
    }

    private static BBox cube(final double x, final double y, final double z, final double half) {
        return new BBox(CRS_3D, x - half, y - half, z - half, x + half, y + half, z + half);
    }

    private static OBBox box(final Vector<?> center, final Vector<?> xAxis, final Vector<?> yAxis, final Vector<?> zAxis) {
        final OBBox box = new OBBox(CRS_3D);
        box.setCenter(center);
        box.setXAxis(xAxis);
        box.setYAxis(yAxis);
        box.setZAxis(zAxis);
        return box;
    }

    /**
     * Returns a cube turned by 45° around the third axis.
     */
    private static OBBox diamond(final double x, final double y, final double z, final double half) {
        return box(Vector.of(x, y, z), Vector.of(S * half, S * half, 0.0), Vector.of(-S * half, S * half, 0.0), Vector.of(0.0, 0.0, half));
    }

    /**
     * Returns a cube turned by 45° around the second axis, which touches {@code diamond(0, 0, 0, 1)}
     * by an edge when its center is at x = 2.7284271247461903 with an overlap of 0.1.
     */
    private static OBBox tilted(final double x) {
        return box(Vector.of(x, 0.0, 0.0), Vector.of(S, 0.0, -S), Vector.of(0.0, 1.0, 0.0), Vector.of(S, 0.0, S));
    }

    private static void assertContact(final double[] point, final double[] normal, final double depth,
                                      final Geometry first, final Geometry second)
    {
        final Collision.Contact contact = Collision.contact(first, second).orElseThrow();
        assertArrayEquals(point,  contact.point().toArrayDouble(),  TOLERANCE, "point");
        assertArrayEquals(normal, contact.normal().toArrayDouble(), TOLERANCE, "normal");
        assertEquals(depth, contact.depth(), TOLERANCE, "depth");
    }

    /**
     * A sphere center below a half-space boundary moves by its radius plus the center depth.
     * The half-space may also face down, and be given as the second geometry.
     */
    @Test
    public void testHalfSpaceSphere() {
        assertContact(new double[] {0, 4.5, 0}, new double[] {0,  1, 0}, 3, halfSpace(6,  1), sphere(0, 5, 0, 2));
        assertContact(new double[] {0, 6.5, 0}, new double[] {0,  1, 0}, 1, sphere(0, 5, 0, 2), halfSpace(6, -1));
        assertContact(new double[] {0, 6.5, 0}, new double[] {0, -1, 0}, 1, sphere(0, 9, 0, 3), halfSpace(7,  1));
    }

    /**
     * Contacts between spheres and capsules, which are on the line between their nearest axis points.
     */
    @Test
    public void testSpheresAndCapsules() {
        assertContact(new double[] {0, 11,    0}, new double[] {0, -1, 0}, 2,   sphere(0, 20, 0, 10), sphere(0, 9, 0, 3));
        assertContact(new double[] {0, 13.05, 0}, new double[] {0,  1, 0}, 0.1, sphere(0, 12.1, 0, 1), sphere(0, 16, 0, 3));
        assertContact(new double[] {0, 7, 0}, new double[] {0, -1, 0}, 2, sphere(0, 9, 0, 3), capsule(3, 3, 0,-5,0, 0,5,0));
        assertContact(new double[] {0, 7, 0}, new double[] {0,  1, 0}, 2, capsule(3, 3, 0,-5,0, 0,5,0), sphere(0, 9, 0, 3));
        assertContact(new double[] {0, 6.5, 0}, new double[] {0, 1, 0}, 1, capsule(2, 2, 0,4,0, 0,5,0), capsule(2, 2, 0,8,0, 0,9,0));
    }

    /**
     * Parallel capsules touch in the middle of the part where they face each other,
     * crossing capsules are pushed apart along their common perpendicular.
     */
    @Test
    public void testParallelAndCrossingCapsules() {
        assertContact(new double[] {3, 0.4, 0}, new double[] {0, 1, 0}, 0.2,
                capsule(0.5, 0.5, 0,0,0, 4,0,0), capsule(0.5, 0.5, 2,0.8,0, 6,0.8,0));
        assertContact(new double[] {0, 0, 0}, new double[] {0, -1, 0}, 1,
                capsule(0.5, 0.5, -1,0,0, 1,0,0), capsule(0.5, 0.5, 0,0,-1, 0,0,1));
    }

    /**
     * Spheres against boxes: through the nearest face of a box containing the sphere center,
     * and against the edge of a box turned by 45°.
     */
    @Test
    public void testSphereAndBox() {
        assertContact(new double[] {0, 3.5, 0}, new double[] {0, -1, 0}, 1, sphere(0, 5, 0, 2), new BBox(CRS_3D, -2,1,-2, 2,4,2));
        assertContact(new double[] {0, 0.625, 0}, new double[] {0, 1, 0}, 0.75, new BBox(CRS_3D, -2,-1,-2, 2,1,2), sphere(0, 0.5, 0, 0.25));
        assertContact(new double[] {11.207106781186548, 0, 0}, new double[] {1, 0, 0}, 0.41421356237309515,
                diamond(10, 0, 0, 1), sphere(12, 0, 0, 1));
    }

    /**
     * A capsule lying flat on a box touches it in its middle. A tilted capsule touches it near its lowest end.
     */
    @Test
    public void testCapsuleOnBox() {
        final BBox box = new BBox(CRS_3D, -2,-1,-2, 2,1,2);
        assertContact(new double[] {0, 0.75, 0}, new double[] {0, -1, 0}, 0.5, capsule(1, 1, -1,1.5,0, 1,1.5,0), box);
        final Collision.Contact contact = Collision.contact(box, capsule(1, 1, -1,1.5,0, 1,2.5,0)).orElseThrow();
        assertArrayEquals(new double[] {-1, 0.75, 0}, contact.point().toArrayDouble(), 0.01, "point");
        assertArrayEquals(new double[] {0, 1, 0}, contact.normal().toArrayDouble(), TOLERANCE, "normal");
        assertEquals(0.5, contact.depth(), TOLERANCE, "depth");
    }

    /**
     * Boxes sinking into each other, by a face or by crossing edges.
     */
    @Test
    public void testBoxes() {
        assertContact(new double[] {0, 0.875, 0}, new double[] {0,  1, 0}, 0.25, cube(0, 0, 0, 1), cube(0, 1.25, 0, 0.5));
        assertContact(new double[] {0, 0.875, 0}, new double[] {0, -1, 0}, 0.25, cube(0, 1.25, 0, 0.5), cube(0, 0, 0, 1));
        assertContact(new double[] {0, 0.8964466094067262, 0}, new double[] {0, 1, 0}, 0.20710678118654757,
                cube(0, 0, 0, 1), diamond(0, 1.5, 0, 0.5));
        assertContact(new double[] {1.3642135623730951, 0, 0}, new double[] {1, 0, 0}, 0.1,
                diamond(0, 0, 0, 1), tilted(2.7284271247461903));
    }

    /**
     * Boxes and capsules sinking into half-spaces and sheets. Their deepest corners or ends are averaged
     * when they lie flat, a sheet pushes them to the side where most of them is.
     */
    @Test
    public void testPlanes() {
        assertContact(new double[] {0, -0.25, 0}, new double[] {0, 1, 0}, 0.5, halfSpace(0, 1), cube(0, 0.5, 0, 1));
        assertContact(new double[] {0, -0.20710678118654757, 0}, new double[] {0, -1, 0}, 0.41421356237309515,
                diamond(0, 1, 0, 1), halfSpace(0, 1));
        assertContact(new double[] {0, 6.5, 0}, new double[] {0, 1, 0}, 1, capsule(2, 2, 0,4,0, 0,5,0), halfSpace(6, -1));
        final HyperPlane below = new HyperPlane(CRS_3D, Vector.of(0.0, 0.0, -1.0), Vector.of(0.0, 0.0, 1.0));
        assertContact(new double[] {0, 0, -1.5}, new double[] {0, 0, 1}, 1, below, capsule(2, 1, 0,0,0, 0,0,2));
        final Plane sheet = new Plane(CRS_3D, Vector.of(0.0, 0.0, 5.0), Vector.of(0.0, 0.0, 1.0));
        assertContact(new double[] {0, 0, 5.25}, new double[] {0, 0, -1}, 0.5, sheet, sphere(0, 0, 4.5, 1));
    }

    /**
     * Two spheres at the same center have no preferred direction, they are pushed along the last axis.
     */
    @Test
    public void testConcentricSpheres() {
        assertContact(new double[] {0, 0, -0.5}, new double[] {0, 0, 1}, 3, sphere(0, 0, 0, 1), sphere(0, 0, 0, 2));
    }

    /**
     * Solids apart have no contact, including two boxes separated only along the cross product of their edges.
     */
    @Test
    public void testApart() {
        assertTrue(Collision.contact(sphere(0, 0, 0, 1), sphere(3, 0, 0, 1)).isEmpty());
        assertTrue(Collision.contact(sphere(0, 2, 0, 1), halfSpace(0, 1)).isEmpty());
        assertTrue(Collision.contact(cube(0, 0, 0, 1), capsule(1, 1, -1,3,0, 1,3,0)).isEmpty());
        assertTrue(Collision.contact(diamond(0, 0, 0, 1), tilted(2.9284271247461903)).isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> Collision.contact(halfSpace(0, 1), halfSpace(0, 1)));
    }

    /**
     * Tests {@code collide(Geometry, Geometry)} of the geometry processor.
     */
    @Test
    public void testProcessorCollide() {
        final GeometryProcessor processor = new GeometryProcessor();
        final Optional<Collision.Contact> contact = processor.collide(sphere(0, 20, 0, 10), sphere(0, 9, 0, 3));
        assertEquals(2, contact.orElseThrow().depth(), TOLERANCE);
        assertTrue(processor.collide(sphere(0, 0, 0, 1), sphere(3, 0, 0, 1)).isEmpty());
        assertEquals(2, sphere(0, 20, 0, 10).collide(sphere(0, 9, 0, 3)).orElseThrow().depth(), TOLERANCE, "Geometry method.");
    }
}
