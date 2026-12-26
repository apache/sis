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

import java.util.function.Supplier;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.test.TestCase;


/**
 * Base class of {@link SpaceFilling} tests.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
class SpaceFillingTestCase extends TestCase implements Supplier<String> {
    /**
     * Creates a new test case.
     */
    SpaceFillingTestCase() {
    }

    /**
     * Current index of expected value.
     */
    int index;

    /**
     * Message in case of test failure.
     */
    private String message;

    /**
     * Returns the message to report when a test failed.
     * This method is public as an implementation side-effect.
     *
     * @return the message to report when a test failed.
     */
    @Override
    public final String get() {
        return message + " at index " + index + '.';
    }

    /**
     * Sets the message to report in case of test failure.
     *
     * @param  prefix  prefix of the message to report.
     * @return the supplier to give to JUnit.
     */
    final Supplier<String> message(final String prefix) {
        message = prefix;
        return this;
    }

    /**
     * Verifies the values of an iteration over a region of a size determined by the given depth.
     * Each cell is visited exactly once and each step moves to an adjacent cell.
     *
     * @param it         the iterator to test.
     * @param width      width of the region in which to iterate.
     * @param height     height of the region in which to iterate.
     * @param expectedX  expected <var>x</var> coordinates, or {@code null} if none.
     * @param expectedY  expected <var>y</var> coordinates, or {@code null} if none.
     * @param adjacent   whether each position is expected to be at a distance of 1 from the previous position.
     */
    final void verify(final SpaceFilling it, final int width, final int height,
                      final byte[] expectedX, final byte[] expectedY, final boolean adjacent)
    {
        final var visited = new boolean[width * height];
        int px = -1, py = 0;
        do {
            final int i = index;
            final int x = it.x();
            final int y = it.y();
            final int k = it.flatIndex();
            if (expectedX != null && expectedY != null) {   // Intentional NullPointerException if only one array is null.
                assertEquals(expectedX[i], x, message("x"));
                assertEquals(expectedY[i], y, message("y"));
            }
            assertEquals(x + y * width, k, message("flatIndex"));
            assertFalse(visited[k], message("Cell visited twice"));
            visited[k] = true;
            if (adjacent) {
                final int dx = Math.abs(px - (px = x));
                final int dy = Math.abs(py - (py = y));
                assertEquals(1, dx + dy, message("Not an adjacent cell"));
            }
            index++;
        } while (it.next());
        if (expectedX != null && expectedY != null) {
            assertEquals(expectedX.length, index);
            assertEquals(expectedY.length, index);
        }
        assertEquals(visited.length, index);
        for (index = 0; index < visited.length; index++) {
            assertTrue(visited[index], message("Cell not visited"));
        }
    }
}
