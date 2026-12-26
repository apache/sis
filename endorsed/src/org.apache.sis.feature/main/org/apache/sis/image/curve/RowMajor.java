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

import org.apache.sis.util.ArgumentChecks;


/**
 * Row-major iteration order. Used only as a fallback when the more complex iterator are not interesting.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
final class RowMajor extends SpaceFilling {
    /**
     * The with and height of the region filled by the curve.
     */
    private final int width, height;

    /**
     * Maximal value of the flat index.
     */
    private final int limit;

    /**
     * Current position as a flat index.
     */
    private int flatIndex;

    /**
     * Creates a new space-filling curve using row-major iteration order.
     *
     * @param width   width of the region of interest.
     * @param height  height of the region of interest.
     */
    RowMajor(final int width, final int height) {
        this.limit  = Math.multiplyExact(width, height);
        this.width  = width;
        this.height = height;
    }

    /**
     * Moves the iterator to the specified position.
     */
    @Override
    public void moveTo(final int x, final int y) {
        ArgumentChecks.ensureBetween("x", 0, width  - 1, x);
        ArgumentChecks.ensureBetween("y", 0, height - 1, y);
        flatIndex = x + y * width;
    }

    /**
     * Returns the current position on the <var>x</var> axis.
     */
    @Override
    public int x() {
        return flatIndex % width;
    }

    /**
     * Returns the current position on the <var>y</var> axis.
     */
    @Override
    public int y() {
        return flatIndex / width;
    }

    /**
     * Returns the current position as a flat index in a row-major fashion.
     *
     * @return row-major index of current iterator position.
     */
    @Override
    public int flatIndex() {
        return flatIndex;
    }

    /**
     * Moves to the next position and returns whether the new position is valid.
     */
    @Override
    public boolean next() {
        return ++flatIndex < limit;
    }
}
