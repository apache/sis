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

import java.awt.Dimension;
import java.awt.image.WritableRaster;
import java.awt.image.RenderedImage;
import java.nio.DoubleBuffer;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.MathTransform1D;
import org.opengis.referencing.operation.TransformException;
import org.apache.sis.util.collection.BackingStoreException;
import org.apache.sis.coverage.internal.CompoundTransform;


/**
 * Interpolation followed by conversion from floating point values to the values to store as integers.
 * Used for combining {@link ResampledImage} and {@link BandedSampleConverter} in a single operation.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
class InterpolationAndPack extends Interpolation {
    /**
     * The object to use for performing interpolations.
     *
     * @see ResampledImage#interpolation
     */
    final Interpolation interpolation;

    /**
     * Conversion from floating point values resulting from interpolations to values to store as integers
     * in the destination image. This transform shall operate on all bands in one {@code transform(…)} call.
     */
    final MathTransform converter;

    /**
     * Creates a new object combining the given interpolation with the given conversion of sample values.
     *
     * @param  interpolation  the object to use for performing interpolations.
     * @param  converter      conversion from interpolation results to the values to store in the image.
     */
    private InterpolationAndPack(final Interpolation interpolation, final MathTransform converter) {
        this.interpolation = interpolation;
        this.converter = converter;
    }

    /**
     * Combines the given interpolation method with the given sample conversion.
     *
     * @param  interpolation  the object to use for performing interpolations.
     * @param  converter      conversion from interpolation results to the values to store in the image.
     * @return a combined interpolation-conversion.
     */
    static Interpolation combine(final Interpolation interpolation, final MathTransform1D[] converters) {
        final MathTransform converter = CompoundTransform.create(converters);
        if (converter.isIdentity()) {
            return interpolation;
        } else if (converter instanceof MathTransform1D) {
            return new InterpolationAndPack.OneBand(interpolation, (MathTransform1D) converter);
        } else {
            return new InterpolationAndPack(interpolation, converter);
        }
    }

    /**
     * This interpolation never need to be disabled.
     */
    @Override
    final Interpolation toCompatible(final RenderedImage source) {
        return this;
    }

    /**
     * Delegates to {@link Interpolation#getSupportSize()}.
     */
    @Override
    public final Dimension getSupportSize() {
        return interpolation.getSupportSize();
    }

    /**
     * Delegates to {@link #interpolation}, then convert sample values in all bands.
     *
     * @throws BackingStoreException if an error occurred while converting sample values.
     *         This exception should be unwrapped by {@link #computeTile(int, int, WritableRaster)}.
     */
    @Override
    public void interpolate(final DoubleBuffer source, final int numBands,
                            final double xfrac, final double yfrac,
                            final double[] writeTo, final int writeToOffset)
    {
        interpolation.interpolate(source, numBands, xfrac, yfrac, writeTo, writeToOffset);
        try {
            converter.transform(writeTo, writeToOffset, writeTo, writeToOffset, 1);
        } catch (TransformException e) {
            throw new BackingStoreException(e);     // Will be unwrapped by computeTile(…).
        }
    }

    /**
     * Same as {@link InterpolationAndPack} but optimized for the single-band case.
     * This class uses the more efficient {@link MathTransform1D#transform(double)} method.
     */
    private static final class OneBand extends InterpolationAndPack {
        /**
         * Conversion from floating point values to values to store as integers in the destination image.
         */
        private final MathTransform1D singleConverter;

        /**
         * Creates a new object combining the given interpolation with the given conversion of sample values.
         */
        OneBand(final Interpolation interpolation, final MathTransform1D converter) {
            super(interpolation, converter);
            singleConverter = converter;
        }

        /**
         * Delegates to {@link #interpolation}, then convert sample values in all bands.
         */
        @Override
        public void interpolate(final DoubleBuffer source, final int numBands,
                                final double xfrac, final double yfrac,
                                final double[] writeTo, final int writeToOffset)
        {
            interpolation.interpolate(source, numBands, xfrac, yfrac, writeTo, writeToOffset);
            try {
                writeTo[writeToOffset] = singleConverter.transform(writeTo[writeToOffset]);
            } catch (TransformException e) {
                throw new BackingStoreException(e);     // Will be unwrapped by computeTile(…).
            }
        }
    }
}
