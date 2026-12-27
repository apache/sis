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

import java.lang.reflect.Field;

// Test dependencies
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


/**
 * Tests {@link Hilbert2D}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class Hilbert2DTest extends SpaceFillingTestCase {
    /**
     * Creates a new test case.
     */
    public Hilbert2DTest() {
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
        verify(new Hilbert2D(size), size, size, expectedX, expectedY, true);
    }

    /**
     * Tests iteration on a 2×2 region.
     */
    @Test
    public void testSize2() {
        verify(2, new byte[] {
            0, 1,
            1, 0
        }, new byte[] {
            0, 0,
            1, 1
        });
    }

    /**
     * Tests iteration on a 4×4 region.
     */
    @Test
    public void testSize4() {
        verify(4, new byte[] {
            0, 1, 1, 0,
            0, 0, 1, 1,
            2, 2, 3, 3,
            3, 2, 2, 3
        }, new byte[] {
            0, 0, 1, 1,
            2, 3, 3, 2,
            2, 3, 3, 2,
            1, 1, 0, 0
        });
    }

    /**
     * Tests iteration on a 8×8 region.
     */
    @Test
    public void testSize8() {
        verify(8, new byte[] {
            0, 1, 1, 0, 0, 0, 1, 1,
            2, 2, 3, 3, 3, 2, 2, 3,
            4, 4, 5, 5, 6, 7, 7, 6,
            6, 7, 7, 6, 5, 5, 4, 4,
            4, 4, 5, 5, 6, 7, 7, 6,
            6, 7, 7, 6, 5, 5, 4, 4,
            3, 2, 2, 3, 3, 3, 2, 2,
            1, 1, 0, 0, 0, 1, 1, 0
        }, new byte[] {
            0, 0, 1, 1, 2, 3, 3, 2,
            2, 3, 3, 2, 1, 1, 0, 0,
            0, 1, 1, 0, 0, 0, 1, 1,
            2, 2, 3, 3, 3, 2, 2, 3,
            4, 5, 5, 4, 4, 4, 5, 5,
            6, 6, 7, 7, 7, 6, 6, 7,
            7, 7, 6, 6, 5, 4, 4, 5,
            5, 4, 4, 5, 6, 6, 7, 7
        });
    }

    /**
     * Tests iteration consistency for sizes higher than 8.
     */
    @Test
    public void testConsistency() {
        final int limit = RUN_EXTENSIVE_TESTS ? 4096 : 1024;
        for (int size = 16; size <= limit; size <<= 1) {
            verify(size, null, null);
            index = 0;
        }
    }

    /**
     * Tests {@link Hilbert2D#moveTo(int, int)}.
     *
     * @throws ReflectiveOperationException if an error occurred while reading {@link Hilbert2D#shiftedSwapXY}.
     */
    @Test
    public void testMoveTo() throws ReflectiveOperationException {
        final Field shiftedSwapXY = Hilbert2D.class.getDeclaredField("shiftedSwapXY");
        shiftedSwapXY.setAccessible(true);
        final int limit = RUN_EXTENSIVE_TESTS ? 4096 : 1024;
        for (int size = 2; size <= limit; size <<= 1) {
            final var it = new Hilbert2D(size);
            final var mv = new Hilbert2D(size);
            do {
                mv.moveTo(it.x(), it.y());
                assertEquals(shiftedSwapXY.getInt(it), shiftedSwapXY.getInt(mv), message("shiftedSwapXY"));
                index++;
            } while (it.next());
            index = 0;
        }
    }
}
