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

import org.opengis.referencing.operation.MathTransform;


/**
 * Base class of algorithms for image resampling.
 * Apache <abbr>SIS</abbr> offers two types of resampling algorithms.
 * Each of them uses {@link MathTransform} in opposite direction:
 *
 * <p>{@linkplain Interpolation Interpolations}
 * are performed by sampling on a regular grid of pixels using a local neighborhood.
 * These algorithms iterate over pixels in the <em>destination</em> image
 * and convert their center coordinates to <em>source</em> pixel coordinates.
 * Usually, the conversion results are not in the center of source pixels.
 * Therefore, values are interpolated at the fractional coordinates in source images.
 * Such sampling by interpolations is performed by the {@link ResampledImage} class.</p>
 *
 * <p>{@linkplain Aggregation Aggregations}
 * are performed by computing the pixel values of an image from the values of overlapping pixels in source images.
 * These algorithms iterate over pixels in the <em>source</em> image and convert their footprints to <em>target</em>
 * pixel coordinates. Usually, many source pixels will overlap the same target pixel.
 * Therefore, some statistical aggregation such as weighted average is applied.
 * Such aggregation is performed by the {@link AggregatedImage} class.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
public class ResamplingMethod {
    /*
     * Automatic selection of the interpolation or aggregation method.
     * This method is not used by {@link ImageProcessor}, but is defined for other contexts
     * such as {@link rg.apache.sis.gui.coverage.CoverageCanvas#resamplingMethodProperty}.
     */
//  public static final ResamplingMethod AUTOMATIC = new ResamplingMethod();

    /**
     * Creates a new resampling method.
     */
    protected ResamplingMethod() {
    }
}
