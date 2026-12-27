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
 * Fills space in approximate increasing distance from the (0,0) corner.
 * Current implementation is restricted to square region, for simplicity.
 * Support of non-square regions would require implementing a jump when
 * the iterator reaches the shortest size.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class RadialFromCorner extends SpaceFilling {
    /**
     * The with and height of the region filled by the curve.
     */
    private final int size;

    /**
     * Current position.
     */
    private int x, y;

    /**
     * Creates a new space-filling curve using row-major iteration order.
     *
     * @param size  width and height of the region of interest.
     */
    public RadialFromCorner(final int size) {
        this.size  = size;
    }

    /**
     * Moves the iterator to the specified position.
     */
    @Override
    public void moveTo(final int x, final int y) {
        ArgumentChecks.ensureBetween("x", 0, size - 1, x);
        ArgumentChecks.ensureBetween("y", 0, size - 1, y);
        this.x = x;
        this.y = y;
    }

    /**
     * Returns the current position on the <var>x</var> axis.
     */
    @Override
    public int x() {
        return x;
    }

    /**
     * Returns the current position on the <var>y</var> axis.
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
     */
    @Override
    public boolean next() {
        if (x >= y) {
            if ((x & 1) != 0) {
                if (++y <= x) return true;
                y = x;
                return (--x >= 0);
            } else {
                if (--y >= 0) return true;
                y = 0;
                return (++x < size);
            }
        } else {
            if ((y & 1) == 0) {
                if (++x <= y) return true;
                x = y;
                return (--y >= 0);
            } else {
                if (--x >= 0) return true;
                x = 0;
                return (++y < size);
            }
        }
    }
}
