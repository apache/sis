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
package org.apache.sis.geometries.solid;

import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link Frustrum} on the cube from (0 0 0) to (2 2 2), delimited by six planes whose normals point inward.
 *
 * @author Johann Sorel (Geomatys)
 */
public class FrustrumTest {

    private static final CoordinateReferenceSystem CRS = Geometries.getUndefinedCRS(3);

    private static final Frustrum CUBE = new Frustrum(new Plane[] {
        new Plane(CRS, Vector.of(0, 0, 0), Vector.of( 1,  0,  0)),
        new Plane(CRS, Vector.of(2, 2, 2), Vector.of(-1,  0,  0)),
        new Plane(CRS, Vector.of(0, 0, 0), Vector.of( 0,  1,  0)),
        new Plane(CRS, Vector.of(2, 2, 2), Vector.of( 0, -1,  0)),
        new Plane(CRS, Vector.of(0, 0, 0), Vector.of( 0,  0,  1)),
        new Plane(CRS, Vector.of(2, 2, 2), Vector.of( 0,  0, -1))});

    private static Sphere sphere(final double x, final double y, final double z, final double radius) {
        return GeometryFactory.DEFAULT.createSphere(GeometryFactory.DEFAULT.createDataPoints(CRS, x, y, z), radius);
    }

    @Test
    public void testContains() {
        assertTrue (CUBE.contains(Vector.of(1, 1, 1)));
        assertTrue (CUBE.contains(Vector.of(2, 1, 0)));
        assertFalse(CUBE.contains(Vector.of(3, 1, 1)));
    }

    @Test
    public void testBoxOutside() {
        assertFalse(CUBE.isOutside(new BBox(CRS, 1, 1, 1,  3, 3, 3)));
        assertFalse(CUBE.isOutside(new BBox(CRS, -1, -1, -1,  3, 3, 3)));
        assertTrue (CUBE.isOutside(new BBox(CRS, 3, 0, 0,  4, 1, 1)));
    }

    /**
     * A ball near a corner of the frustum but outside it is not detected: the test is conservative.
     */
    @Test
    public void testSphereOutside() {
        assertFalse(CUBE.isOutside(sphere(3, 1, 1, 1.5)));
        assertTrue (CUBE.isOutside(sphere(3, 1, 1, 0.5)));
        assertFalse(CUBE.isOutside(sphere(2.6, 2.6, 1, 0.8)));
    }
}
