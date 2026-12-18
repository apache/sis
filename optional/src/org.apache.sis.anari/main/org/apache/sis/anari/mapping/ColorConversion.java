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
package org.apache.sis.anari.mapping;

import java.awt.Color;

/**
 * Converts {@link java.awt.Color}, used throughout the SIS scene model, into
 * normalized float components as expected by ANARI parameters.
 *
 * @author Johann Sorel
 */
public final class ColorConversion {

    private ColorConversion() {
    }

    /**
     * @return normalized (r,g,b) in [0,1], alpha ignored
     */
    public static float[] toFloat3(Color color) {
        return color.getRGBColorComponents(null);
    }

    /**
     * @return normalized (r,g,b,a) in [0,1]
     */
    public static float[] toFloat4(Color color) {
        final float[] rgb = color.getRGBColorComponents(null);
        return new float[]{rgb[0], rgb[1], rgb[2], color.getAlpha() / 255f};
    }

    /**
     * Color whose components are the linear values of the sRGB encoded components of the given color.
     * The SIS scene model does not say whether its colors are linear (glTF factors) or sRGB encoded
     * (colors chosen by users, styles), so {@link #toFloat3(Color)} gives them unchanged : this method
     * is for the callers knowing that their color is sRGB encoded, for example a color picked to match
     * the colors of an image. The alpha is unchanged.
     *
     * @param color sRGB encoded color
     * @return the same color with linear components
     */
    public static Color srgbToLinear(Color color) {
        final float[] c = color.getRGBColorComponents(null);
        for (int i = 0; i < 3; i++) {
            c[i] = (float) ((c[i] <= 0.04045) ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4));
        }
        return new Color(c[0], c[1], c[2], color.getAlpha() / 255f);
    }

    /**
     * Inverse of {@link #srgbToLinear(Color)} : the sRGB encoded color of a color with linear components.
     *
     * @param color color with linear components
     * @return the same color, sRGB encoded
     */
    public static Color linearToSrgb(Color color) {
        final float[] c = color.getRGBColorComponents(null);
        for (int i = 0; i < 3; i++) {
            final double v = Math.max(0, Math.min(1, c[i]));
            c[i] = (float) ((v <= 0.0031308) ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - 0.055);
        }
        return new Color(c[0], c[1], c[2], color.getAlpha() / 255f);
    }
}
