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
import org.apache.sis.util.resources.Errors;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.coverage.grid.SequenceType;


/**
 * Base class of space-filling curves.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public abstract class SpaceFilling {
    /**
     * Constructs a new space-filling curve.
     */
    protected SpaceFilling() {
    }

    /**
     * Creates a space-filling curve of the specified type.
     *
     * @param  order   the type of space-filling curve to create.
     * @param  width   the width of the region to fill.
     * @param  height  the height of the region to fill.
     * @return space-filling curve for the given iteration order and region size.
     * @throws IllegalArgumentException if one of the argument has an unsupported value.
     */
    public static SpaceFilling create(final SequenceType order, final int width, final int height) {
        ArgumentChecks.ensurePositive("width",  width);
        ArgumentChecks.ensurePositive("height", height);
        if (order != SequenceType.LINEAR && width > 1 && height > 1) {
            if (order == SequenceType.HILBERT) {
                if (width == height) {
                    return new Hilbert2D(width);
                }
                throw new IllegalArgumentException(Errors.format(Errors.Keys.IllegalArgumentValue_2, "height", height));
            }
            throw new IllegalArgumentException(Errors.format(Errors.Keys.UnsupportedArgumentValue_1, order));
        }
        return new RowMajor(width, height);
    }

    /**
     * Moves the iterator to the specified position.
     *
     * @param  x  the new <var>x</var> coordinate of the position.
     * @param  y  the new <var>y</var> coordinate of the position.
     * @throws IllegalArgumentException if a coordinate is out of bounds.
     */
    public abstract void moveTo(int x, int y);

    /**
     * Returns the current position on the <var>x</var> axis.
     *
     * @return current <var>x</var> coordinate.
     */
    public abstract int x();

    /**
     * Returns the current position on the <var>y</var> axis.
     *
     * @return current <var>y</var> coordinate.
     */
    public abstract int y();

    /**
     * Returns the current position as a flat index in a row-major fashion.
     *
     * @return row-major index of current iterator position.
     */
    public abstract int flatIndex();

    /**
     * Moves to the next position and returns whether the new position is valid.
     *
     * @return {@code true} if the next position is valid, or {@code false} if the iteration is finished.
     */
    public abstract boolean next();

    /**
     * Returns the current iterator position for debugging purposes.
     *
     * @return string representation of current iterator position.
     */
    @Override
    public String toString() {
        return getClass().getSimpleName() + '[' + x() + ' ' + y() + ']';
    }
}
