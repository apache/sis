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
import static org.junit.jupiter.api.Assertions.*;


/**
 * Tests {@link RowMajor}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class RowMajorTest extends SpaceFillingTestCase {
    /**
     * Creates a new test case.
     */
    public RowMajorTest() {
    }

    /**
     * Verifies the values of an iteration over a region of a size determined by the given depth.
     * Each cell is visited exactly once and each step moves to an adjacent cell.
     *
     * @param width      width of the region in which to iterate.
     * @param height     height of the region in which to iterate.
     * @param expectedX  expected <var>x</var> coordinates, or {@code null} if none.
     * @param expectedY  expected <var>y</var> coordinates, or {@code null} if none.
     */
    private void verify(final int width, final int height, final byte[] expectedX, final byte[] expectedY) {
        verify(new RowMajor(width, height), width, height, expectedX, expectedY, false);
    }

    /**
     * Tests iteration on a 8×3 region.
     */
    @Test
    public void testIteration() {
        verify(8, 3, new byte[] {
            0, 1, 2, 3, 4, 5, 6, 7,
            0, 1, 2, 3, 4, 5, 6, 7,
            0, 1, 2, 3, 4, 5, 6, 7
        }, new byte[] {
            0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 1, 1, 1, 1, 1,
            2, 2, 2, 2, 2, 2, 2, 2
        });
    }

    /**
     * Tests {@link Hilbert2D#moveTo(int, int)}.
     */
    @Test
    public void testMoveTo() {
        final var it = new RowMajor(4, 3);
        final var mv = new RowMajor(4, 3);
        do {
            mv.moveTo(it.x(), it.y());
            assertEquals(mv.flatIndex(), it.flatIndex(), message("flatIndex"));
            index++;
        } while (it.next());
    }
}
