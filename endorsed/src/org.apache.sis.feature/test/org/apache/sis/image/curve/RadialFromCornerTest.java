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
package org.apache.sis.image.curve;

// Test dependencies
import org.junit.jupiter.api.Test;


/**
 * Tests {@link RadialFromCorner}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class RadialFromCornerTest extends SpaceFillingTestCase {
    /**
     * Creates a new test case.
     */
    public RadialFromCornerTest() {
    }

    /**
     * Verifies the values of an iteration over a region of a size determined by the given depth.
     * Each cell is visited exactly once and each step moves to an adjacent cell.
     *
     * @param size       size of the region in which to iterate.
     * @param expectedX  expected <var>x</var> coordinates, or {@code null} if none.
     * @param expectedY  expected <var>y</var> coordinates, or {@code null} if none.
     */
    private void verify(final int size, final byte[] expectedX, final byte[] expectedY) {
        verify(new RadialFromCorner(size), size, size, expectedX, expectedY, true);
    }

    /**
     * Tests iteration on a 8×8 region.
     */
    @Test
    public void testSize8() {
        verify(8, new byte[] {
            0, 1, 1, 0, 0, 1, 2, 2,
            2, 3, 3, 3, 3, 2, 1, 0,
            0, 1, 2, 3, 4, 4, 4, 4,
            4, 5, 5, 5, 5, 5, 5, 4,
            3, 2, 1, 0, 0, 1, 2, 3,
            4, 5, 6, 6, 6, 6, 6, 6,
            6, 7, 7, 7, 7, 7, 7, 7,
            7, 6, 5, 4, 3, 2, 1, 0
        }, new byte[] {
            0, 0, 1, 1, 2, 2, 2, 1,
            0, 0, 1, 2, 3, 3, 3, 3,
            4, 4, 4, 4, 4, 3, 2, 1,
            0, 0, 1, 2, 3, 4, 5, 5,
            5, 5, 5, 5, 6, 6, 6, 6,
            6, 6, 6, 5, 4, 3, 2, 1,
            0, 0, 1, 2, 3, 4, 5, 6,
            7, 7, 7, 7, 7, 7, 7, 7
        });
    }

    /**
     * Tests iteration consistency for a size higher than 8.
     */
    @Test
    public void testConsistency() {
        verify(32, null, null);
    }
}
