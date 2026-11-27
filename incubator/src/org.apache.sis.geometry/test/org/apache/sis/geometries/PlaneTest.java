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
 * Tests {@link Plane} on the plane <var>x</var> = 1, whose normal is not a unit vector.
 *
 * @author Johann Sorel (Geomatys)
 */
public class PlaneTest extends GeometryTest {

    private static final Plane PLANE = new Plane(Geometries.getUndefinedCRS(3), Vector.of(1, 0, 0), Vector.of(-3, 0, 0));

    /**
     * A plane has no side: the distance is the same on both sides.
     */
    @Test
    public void testDistance() {
        assertEquals(2, PLANE.distance(Vector.of( 3, 5, 6)), TOLERANCE);
        assertEquals(2, PLANE.distance(Vector.of(-1, 5, 6)), TOLERANCE);
    }

    @Test
    public void testProject() {
        assertArrayEquals(new double[] {1, 5, 6}, PLANE.project(Vector.of(3, 5, 6)).toArrayDouble(), TOLERANCE);
    }

    @Test
    public void testReflect() {
        assertArrayEquals(new double[] {-1, 5, 6}, PLANE.reflect(Vector.of(3, 5, 6)).toArrayDouble(), TOLERANCE);
    }

    @Test
    public void testAngle() {
        assertEquals(0,           PLANE.angle(Vector.of(0, 1, 1)), TOLERANCE);
        assertEquals(Math.PI / 2, PLANE.angle(Vector.of(2, 0, 0)), TOLERANCE);
    }
}
