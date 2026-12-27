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
 * Hilbert space-filling curve.
 * Current implementation accepts only square space with a size which is a power of 2.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
final class Hilbert2D extends SpaceFilling {
    /**
     * The with and height of the region filled by the curve.
     */
    private final int size;

    /**
     * Current iterator position.
     */
    private int x, y;

    /**
     * Bitmask of the dimensions where <var>y</var> is incremented before <var>x</var>.
     * When a bit is 0, the iteration in the quadrant at the level corresponding to the
     * bit position is as below (except the last quadrant where a mirroring is applied):
     *
     * <ol>
     *   <li>Increment <var>x</var>.</li>
     *   <li>Increment <var>y</var>.</li>
     *   <li>Decrement <var>x</var>.</li>
     *   <li>Decrement <var>y</var> (before adjustment for moving to next quadrant).</li>
     * </ol>
     *
     * If a bit is 1, the operations at that level are the same as above list
     * but with <var>x</var> and <var>y</var> swapped.
     *
     * <p>The bits are shifted by one position to the left for making room at position 0 for a virtual level
     * below the finest one. That extra bit is needed for inferring the quadrant at the finest level.</p>
     *
     * <h4>Inferring the quadrant</h4>
     * For quadrants of the U shape numbered from 0 to 3 (in binary: from 00 to 11), the low bit of the quadrant
     * number at each level is given by {@code x ^ y}. This is invariant under the swap and mirror operations.
     * The high bit can be inferred from the swap bits: the sub-curve at a given level is rotated and mirrored
     * relative to its parent level if and only if the parent is in the first (00) or last (11) quadrant:
     * {@code isFirstOrLast = shiftedSwapXY ^ (shiftedSwapXY >>> 1)}.
     */
    private int shiftedSwapXY;

    /**
     * Initial value of {@link #shiftedSwapXY}: alternating 0 and 1.
     */
    private static final int INITIAL_SWAP = 0b01010101010101010101010101010101;

    /**
     * Creates a new Hilbert space-filling curve initialized to (0,0).
     * Limitations: the current implementation accepts only sizes that are a power of 2.
     *
     * @param size   the width and height of the space to fill.
     */
    public Hilbert2D(final int size) {
        ArgumentChecks.ensureBetween("size", 2, 1 << (Integer.SIZE - 2), size);
        this.size = size;
        final int depth = Integer.numberOfTrailingZeros(size);
        if ((1 << depth) != size) {
            // Current implementation requires a power of 2.
            throw new IllegalArgumentException();
        }
        shiftedSwapXY = INITIAL_SWAP;
    }

    /**
     * Moves the iterator to the specified position.
     *
     * @param  x  the new <var>x</var> coordinate of the position.
     * @param  y  the new <var>y</var> coordinate of the position.
     * @throws IllegalArgumentException if a coordinate is out of bounds.
     */
    @Override
    public void moveTo(final int x, final int y) {
        ArgumentChecks.ensureBetween("x", 0, size - 1, x);
        ArgumentChecks.ensureBetween("y", 0, size - 1, y);
        /*
         * Computes `shiftedSwapXY` from (x,y) iteratively from the top level down to the finest level.
         * At each level, the quadrant of the U shape is determined by the bits of `x` and `y` at that level,
         * after removing the swap and mirror of that level.
         * Then, the swap and mirror of the level below are updated as below:
         *
         * - In the first quadrant (00), the sub-curve is rotated: `swap` is toggled.
         * - In the last quadrant  (11), the sub-curve is rotated and mirrored: both `swap` and `mirror` are toggled.
         *
         * The first and last quadrants are the quadrants where the local coordinate which moves first
         * in the U shape is zero.
         */
        int mirror = 0;                     // Either 0 or all bits set.
        int swap = INITIAL_SWAP & -size;    // Keep the bits of top and upper levels.
        for (int mask = size; (mask >>>= 1) != 0;) {
            final int bx = (x ^ mirror) & mask;
            final int by = (y ^ mirror) & mask;
            if ((swap & (mask << 1)) != 0) {
                if (by != 0) {
                    swap |= mask;
                } else if (bx != 0) {
                    mirror = ~mirror;
                }
            } else if (bx == 0) {
                swap |= mask;
                if (by != 0) {
                    mirror = ~mirror;
                }
            }
        }
        shiftedSwapXY = swap;
        this.x = x;
        this.y = y;
    }

    /**
     * Returns the current position on the <var>x</var> axis.
     *
     * @return current <var>x</var> coordinate.
     */
    @Override
    public int x() {
        return x;
    }

    /**
     * Returns the current position on the <var>y</var> axis.
     *
     * @return current <var>y</var> coordinate.
     */
    @Override
    public int y() {
        return y;
    }

    /**
     * Returns the current position as a flat index in a row-major fashion.
     *
     * @return row-major index of current iterator position.
     */
    @Override
    public int flatIndex() {
        return x + y * size;
    }

    /**
     * Moves to the next position and returns whether the new position is valid.
     *
     * @return {@code true} if the next position is valid, or {@code false} if the iteration is finished.
     */
    @Override
    public boolean next() {
        /*
         * Bits of `quadrantLowBit` are set at all levels where the (x,y) point is in the second or last quadrant
         * of the U shape. Because the calculation uses XOR, it is invariant under the swap and mirror operations.
         * Bits of `firstOrLast` are set at all levels where the (x,y) point is in the first or last quadrant, as
         * inferred from the changes of swap state between consecutive levels (see `shiftedSwapXY` javadoc).
         * An AND between those two conditions gives all levels where the (x,y) point is in the last quadrant.
         * The move done by `next()` happens at the first level where the quadrant is not the last one.
         */
        final int quadrantLowBit = x ^ y;
        final int swapXY         = shiftedSwapXY >>> 1;
        final int firstOrLast    = shiftedSwapXY ^ swapXY;
        final int mask = Integer.lowestOneBit(~(quadrantLowBit & firstOrLast));
        if (mask >= size) {
            return false;
        }
        /*
         * Moving to the next quadrant at the level identified by the `mask` bit implies that all lower levels
         * move from the end of a sub-curve to the start of the next sub-curve. The coordinate which moves has
         * its `mask` bit flipped. All bits before `mask` are also flipped (e.g., from 011 to 100) so that the
         * difference between the old and new position is exactly 1. The other coordinate is unchanged.
         */
        final int flip = (mask << 1) - 1;
        if (((quadrantLowBit ^ swapXY) & mask) == 0) {
            x ^= flip;
        } else {
            y ^= flip;
        }
        if ((quadrantLowBit & mask) == 0) {
            /*
             * Done first or third quadrant. Next quadrant will have the U shape rotated and mirrored.
             * The line below toggles the swap state of all levels below the level identified by `mask`.
             * Because `shiftedSwapXY` is shifted by one bit, the `flip` mask can be applied directly.
             * This operation includes the bit of the virtual level below the finest one.
             */
            shiftedSwapXY ^= flip;
        }
        return true;
    }
}
