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
package org.apache.sis.geometries;

import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link HyperPlane} on the hyperplane <var>z</var> = 5, whose normal is not a unit vector.
 *
 * @author Johann Sorel (Geomatys)
 */
public class HyperPlaneTest extends GeometryTest {

    private static final HyperPlane PLANE = new HyperPlane(Geometries.getUndefinedCRS(3), Vector.of(0, 0, 5), Vector.of(0, 0, 2));

    @Test
    public void testSignedDistance() {
        assertEquals( 3, PLANE.signedDistance(Vector.of(1, 2, 8)), TOLERANCE);
        assertEquals(-4, PLANE.signedDistance(Vector.of(1, 2, 1)), TOLERANCE);
        assertEquals( 0, PLANE.signedDistance(Vector.of(7, 9, 5)), TOLERANCE);
    }

    @Test
    public void testProject() {
        assertArrayEquals(new double[] {1, 2, 5}, PLANE.project(Vector.of(1, 2, 8)).toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {1, 2, 5}, PLANE.project(Vector.of(1, 2, -3)).toArrayDouble(), TOLERANCE);
    }

    @Test
    public void testReflect() {
        assertArrayEquals(new double[] {1, 2, 2}, PLANE.reflect(Vector.of(1, 2, 8)).toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {7, 9, 5}, PLANE.reflect(Vector.of(7, 9, 5)).toArrayDouble(), TOLERANCE);
    }

    @Test
    public void testAngle() {
        assertEquals(0,           PLANE.angle(Vector.of(1, 0,  0)), TOLERANCE);
        assertEquals(Math.PI / 2, PLANE.angle(Vector.of(0, 0, -3)), TOLERANCE);
        assertEquals(Math.PI / 4, PLANE.angle(Vector.of(1, 0,  1)), TOLERANCE);
    }
}
