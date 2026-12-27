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
package org.apache.sis.image;

import java.util.Optional;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.Raster;
import java.awt.image.RenderedImage;
import java.awt.image.WritableRaster;
import java.awt.image.WritableRenderedImage;
import org.apache.sis.image.curve.SpaceFilling;
import org.apache.sis.feature.internal.Resources;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.coverage.grid.SequenceType;


/**
 * A pixel iterator using a space-filling curve.
 * Example: Hilbert space-filling curve.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
final class SpaceFillingCurveIterator extends WritablePixelIterator {
    /**
     * The iteration order, as one of the space-filling curves.
     */
    private final SequenceType order;

    /**
     * The space-filling curve.
     */
    private final SpaceFilling curve;

    /**
     * Whether the iteration started. If {@code false}, then the next call to {@link #next()}
     * will move to the first position of the curve, which is the current {@link #curve} position.
     */
    private boolean started;

    /**
     * Whether the iteration finished.
     */
    private boolean done;

    /**
     * Creates an iterator for the given region in the given raster.
     *
     * @param  input    the raster which contains the sample values to read.
     * @param  output   the raster where to write the sample values, or {@code null} for read-only iterator.
     * @param  subArea  the raster region where to perform the iteration, or {@code null} for iterating over all the raster domain.
     * @param  window   size of the window to use in {@link #createWindow(TransferType)} method, or {@code null} if none.
     * @param  order    {@link SequenceType#HILBERT}. Other values may be added in future versions.
     */
    SpaceFillingCurveIterator(final Raster input, final WritableRaster output, final Rectangle subArea,
                              final Dimension window, final SequenceType order)
    {
        super(input, output, subArea, window);
        this.order = order;
        curve = curve();
    }

    /**
     * Creates an iterator for the given region in the given image.
     *
     * @param  input    the image which contains the sample values to read.
     * @param  output   the image where to write the sample values, or {@code null} for read-only iterator.
     * @param  subArea  the image region where to perform the iteration, or {@code null} for iterating over all the image domain.
     * @param  window   size of the window to use in {@link #createWindow(TransferType)} method, or {@code null} if none.
     * @param  order    {@link SequenceType#HILBERT}. Other values may be added in future versions.
     */
    SpaceFillingCurveIterator(final RenderedImage input, final WritableRenderedImage output,
                              final Rectangle subArea, final Dimension window, final SequenceType order)
    {
        super(input, output, subArea, window, order);
        this.order = order;
        curve = curve();
    }

    /**
     * Creates the value of the {@link #curve} field.
     */
    private SpaceFilling curve() {
        // No need to use `Math.subtractExact(…)` because validity was checked in the constructor.
        return SpaceFilling.create(order, upperX - lowerX, upperY - lowerY);
    }

    /**
     * Returns the order in which pixels are traversed.
     */
    @Override
    public Optional<SequenceType> getIterationOrder() {
        return Optional.of(order);
    }

    /**
     * Moves the pixel iterator to the given column (x) and row (y) indices.
     * The next call to {@link #next()} will continue the iteration along the curve from that position.
     *
     * @throws IndexOutOfBoundsException if the given indices are outside the iteration domain.
     */
    @Override
    public void moveTo(final int px, final int py) {
        super.moveTo(px, py);
        curve.moveTo(px - lowerX, py - lowerY);
        started = true;
        done = false;
    }

    /**
     * Moves the iterator to the next pixel.
     *
     * @return {@code true} if the current pixel is valid, or {@code false} if there are no more pixels.
     * @throws IllegalStateException if this iterator already reached end of iteration in a previous call
     *         to {@code next()}, and {@link #rewind()} or {@link #moveTo(int,int)} have not been invoked.
     */
    @Override
    public boolean next() {
        if (!started) {
            started = true;
            if (super.next()) {
                return true;
            }
        } else if (curve.next()) {
            super.moveTo(curve.x() + lowerX,
                         curve.y() + lowerY);
            return true;
        }
        if (done) {
            throw new IllegalStateException(Resources.format(Resources.Keys.IterationIsFinished));
        }
        done = true;
        releaseTile();      // Commit the changes in the writable raster, if any.
        endOfIteration();   // Set sentinel values for `getPosition()`.
        return false;
    }

    /**
     * Restores the iterator to the start position.
     */
    @Override
    public void rewind() {
        super.rewind();
        curve.moveTo(0, 0);
        started = false;
        done = false;
    }
}
