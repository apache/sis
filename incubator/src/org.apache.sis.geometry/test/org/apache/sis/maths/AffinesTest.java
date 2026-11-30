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
package org.apache.sis.maths;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;


/**
 * Tests the affines of {@link Affines} placing a box in another box.
 * The source box is 4 × 2 with its lower corner at the origin,
 * the target box is 10 × 10 with its lower corner at the origin.
 *
 * @author Johann Sorel (Geomatys)
 */
public class AffinesTest {

    private static final double TOLERANCE = 1E-12;

    private static final NDRange SOURCE = new NDRange(Vector.of(0, 0), Vector.of(4, 2));

    private static final NDRange TARGET = new NDRange(Vector.of(0, 0), Vector.of(10, 10));

    /**
     * Verifies where the lower and upper corners of {@link #SOURCE} go.
     */
    private static void assertCorners(final Affine<?> affine, final double... expected) {
        assertArrayEquals(new double[] {expected[0], expected[1]}, affine.transform(Vector.of(0, 0)).toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {expected[2], expected[3]}, affine.transform(Vector.of(4, 2)).toArrayDouble(), TOLERANCE);
    }

    @Test
    public void testCentered() {
        assertCorners(Affines.centered(SOURCE, TARGET, 1),  3, 4,  7, 6);
        assertCorners(Affines.centered(SOURCE, TARGET, 2),  1, 3,  9, 7);
    }

    @Test
    public void testFitInside() {
        assertCorners(Affines.fitInside(SOURCE, TARGET),  0, 2.5,  10, 7.5);
    }

    @Test
    public void testCover() {
        assertCorners(Affines.cover(SOURCE, TARGET),  -5, 0,  15, 10);
    }

    @Test
    public void testFitAxis() {
        assertCorners(Affines.fitAxis(SOURCE, TARGET, 0),   0, 2.5,  10, 7.5);
        assertCorners(Affines.fitAxis(SOURCE, TARGET, 1),  -5, 0,    15, 10);
    }

    @Test
    public void testStretch() {
        assertCorners(Affines.stretch(SOURCE, TARGET),  0, 0,  10, 10);
    }

    @Test
    public void testAlign() {
        assertCorners(Affines.align(SOURCE, TARGET, 0, 1),     0, 8,  4, 10);
        assertCorners(Affines.align(SOURCE, TARGET, 0.5, 0.5), 3, 4,  7, 6);
        assertThrows(IllegalArgumentException.class, () -> Affines.align(SOURCE, TARGET, 0.5));
    }

    /**
     * Tests boxes of 5 dimensions, for which the affine has no specialized class.
     */
    @Test
    public void testFiveDimensions() {
        final NDRange source = new NDRange(Vector.of(0, 0, 0, 0, 0), Vector.of(1, 1, 1, 1, 1));
        final NDRange target = new NDRange(Vector.of(0, 0, 0, 0, 0), Vector.of(2, 2, 2, 2, 4));
        assertArrayEquals(new double[] {2, 2, 2, 2, 4},
                Affines.stretch(source, target).transform(Vector.of(1, 1, 1, 1, 1)).toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {1.5, 1.5, 1.5, 1.5, 2.5},
                Affines.centered(source, target, 1).transform(Vector.of(1, 1, 1, 1, 1)).toArrayDouble(), TOLERANCE);
    }
}
