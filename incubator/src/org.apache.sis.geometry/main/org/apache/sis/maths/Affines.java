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
package org.apache.sis.maths;

import org.opengis.geometry.Envelope;
import org.apache.sis.util.ArgumentChecks;


/**
 * Affine utilities, including the affines placing a box in another box.
 *
 * @author Johann Sorel
 */
public final class Affines {

    private Affines(){}

    public static Vector<?> transformNormal(ReadOnly.Affine<?> affine, Vector<?> t) {
        return affine.toMatrix().transform(t.extend(0.0)).shrink(3);
    }

    /**
     * Returns the affine scaling the source box by the given factor and moving its center on the center of the target box.
     *
     * @param  source  the box to place.
     * @param  target  the box to place it in, of the same dimension.
     * @param  scale   the scale factor, 1 for a translation only.
     * @return the affine from source to target coordinates.
     */
    public static Affine<?> centered(final Envelope source, final Envelope target, final double scale) {
        final int dimension = source.getDimension();
        ArgumentChecks.ensureDimensionMatches("target", dimension, target);
        final Affine<?> affine = AffineND.create(dimension);
        for (int i = 0; i < dimension; i++) {
            affine.set(i, i, scale);
            affine.set(i, dimension, target.getMedian(i) - scale * source.getMedian(i));
        }
        return affine;
    }

    /**
     * Returns the affine fitting the whole source box inside the target box, centered.
     * The scale is the same on all axes, so the source box touches the target box on one axis
     * and leaves margins on the other ones.
     *
     * @param  source  the box to place.
     * @param  target  the box to place it in, of the same dimension.
     * @return the affine from source to target coordinates.
     */
    public static Affine<?> fitInside(final Envelope source, final Envelope target) {
        double scale = Double.POSITIVE_INFINITY;
        for (int i = 0; i < source.getDimension(); i++) {
            scale = Math.min(scale, target.getSpan(i) / source.getSpan(i));
        }
        return centered(source, target, scale);
    }

    /**
     * Returns the affine scaling the source box to cover the whole target box, centered.
     * The scale is the same on all axes, so the source box matches the target box on one axis
     * and goes beyond it on the other ones.
     *
     * @param  source  the box to place.
     * @param  target  the box to cover, of the same dimension.
     * @return the affine from source to target coordinates.
     */
    public static Affine<?> cover(final Envelope source, final Envelope target) {
        double scale = 0;
        for (int i = 0; i < source.getDimension(); i++) {
            scale = Math.max(scale, target.getSpan(i) / source.getSpan(i));
        }
        return centered(source, target, scale);
    }

    /**
     * Returns the affine scaling the source box to the span of the target box on the given axis, centered.
     * The scale is the same on all axes.
     *
     * @param  source  the box to place.
     * @param  target  the box to place it in, of the same dimension.
     * @param  axis    index of the axis on which the spans shall match.
     * @return the affine from source to target coordinates.
     */
    public static Affine<?> fitAxis(final Envelope source, final Envelope target, final int axis) {
        return centered(source, target, target.getSpan(axis) / source.getSpan(axis));
    }

    /**
     * Returns the affine mapping the source box exactly on the target box.
     * The scale differs on each axis, so the proportions of the source box are not kept.
     *
     * @param  source  the box to place.
     * @param  target  the box to map it on, of the same dimension.
     * @return the affine from source to target coordinates.
     *
     * @see org.apache.sis.referencing.operation.matrix.Matrices#createTransform(Envelope, Envelope)
     */
    public static Affine<?> stretch(final Envelope source, final Envelope target) {
        final int dimension = source.getDimension();
        return AffineND.create(dimension).setFromMatrix(MatrixND.create(dimension + 1, dimension + 1)
                .setFromGeoapi(org.apache.sis.referencing.operation.matrix.Matrices.createTransform(source, target)));
    }

    /**
     * Returns the affine translating the source box inside the target box, without scale.
     * On each axis, a ratio of 0 aligns the minimums of the boxes, 1 their maximums and 0.5 their centers.
     *
     * @param  source  the box to place.
     * @param  target  the box to place it in, of the same dimension.
     * @param  ratios  position of the source box in the target box, one value per axis.
     * @return the affine from source to target coordinates.
     */
    public static Affine<?> align(final Envelope source, final Envelope target, final double... ratios) {
        final int dimension = source.getDimension();
        ArgumentChecks.ensureDimensionMatches("target", dimension, target);
        ArgumentChecks.ensureDimensionMatches("ratios", dimension, ratios);
        final Affine<?> affine = AffineND.create(dimension);
        for (int i = 0; i < dimension; i++) {
            affine.set(i, dimension, target.getMinimum(i) - source.getMinimum(i)
                                     + ratios[i] * (target.getSpan(i) - source.getSpan(i)));
        }
        return affine;
    }
}
