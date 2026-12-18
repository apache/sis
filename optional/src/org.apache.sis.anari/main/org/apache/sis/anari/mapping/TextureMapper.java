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

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.RenderedImage;
import java.awt.image.WritableRaster;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.sis.scene.Sampler.MagFilter;
import org.apache.sis.scene.Sampler.MinFilter;
import org.apache.sis.scene.Sampler.Wrap;
import org.apache.sis.scene.Texture;
import org.apache.sis.anari.api.Array2D;
import org.apache.sis.anari.api.DataType;

/**
 * Converts a SIS {@link Texture} (image + sampler settings) into an ANARI
 * {@link org.apache.sis.anari.api.Sampler.Image2D}.
 *
 * ANARI has a single {@code filter} parameter per sampler (no separate
 * min/mag filter), so {@link MagFilter} is used as the primary source and
 * {@link MinFilter} only as a fallback when the mag filter is {@code AUTO}.
 * The image is uploaded top-down (row 0 = image top), matching how it is
 * stored in {@link RenderedImage}; ANARI does not document a canonical
 * origin for sampler images, so this is a documented choice rather than a
 * verified convention.
 *
 * <p>Color textures (base color, diffuse, emissive) hold sRGB encoded values, like the image files :
 * they are uploaded as {@link DataType#UFIXED8_RGBA_SRGB}, so the devices convert them to linear values
 * when sampling, as the specification requires. The other textures (normals, occlusion...) hold linear
 * values and are uploaded as {@link DataType#UFIXED8_VEC4}. The {@code sis.anari.srgbTextures=false}
 * system property uploads all textures as linear values, for devices without sRGB textures.</p>
 *
 * @author Johann Sorel
 */
public final class TextureMapper {

    /** Whether color textures are uploaded as sRGB, true by default. */
    private static final boolean SRGB_TEXTURES = !"false".equals(System.getProperty("sis.anari.srgbTextures"));

    /** Linear value in [0,1] of each sRGB encoded byte. */
    private static final float[] SRGB_TO_LINEAR = new float[256];
    static {
        for (int i = 0; i < 256; i++) {
            final double c = i / 255.0;
            SRGB_TO_LINEAR[i] = (float) ((c <= 0.04045) ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
        }
    }

    private TextureMapper() {
    }

    /**
     * Map a color texture, its values are sRGB encoded.
     */
    public static org.apache.sis.anari.api.Sampler.Image2D map(AnariState state, Texture texture) throws Throwable {
        return map(state, texture, true);
    }

    /**
     * @param color true for a color texture (base color, diffuse, emissive) with sRGB encoded values,
     *        false for a texture of linear values (normals, occlusion, metallic, roughness...)
     */
    public static org.apache.sis.anari.api.Sampler.Image2D map(AnariState state, Texture texture, boolean color) throws Throwable {
        final Map<Texture, org.apache.sis.anari.api.Sampler> cache = color ? state.textureCache : state.linearTextureCache;
        final org.apache.sis.anari.api.Sampler cached = cache.get(texture);
        if (cached instanceof org.apache.sis.anari.api.Sampler.Image2D image2D) {
            return image2D;
        }

        final RenderedImage image = texture.getImage();
        final int width = image.getWidth();
        final int height = image.getHeight();
        final byte[] rgba = toRgba(image);

        //array memory is managed by the device, it is released with the sampler
        final DataType type = (color && SRGB_TEXTURES) ? DataType.UFIXED8_RGBA_SRGB : DataType.UFIXED8_VEC4;
        final Array2D imageArray = state.device.newArray2D(MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL, type, width, height)
                .set(true, rgba)
                .commit();

        final org.apache.sis.scene.Sampler samplerDef = texture.getSampler();
        final org.apache.sis.anari.api.Sampler.Image2D sampler = buildSampler(state, texture, samplerDef, imageArray, null, null);
        state.track(state.samplers, sampler);
        cache.put(texture, sampler);
        return sampler;
    }

    /**
     * Sampler of a color texture multiplied by a color factor, as the base color of glTF (factor × texture).
     * The alpha of the factor is not applied by the sampler: the materials give it as their opacity.
     *
     * @param factor the (r,g,b,a) factor; the sampler of {@link #map(AnariState, Texture, boolean)} if (r,g,b) is white
     */
    public static org.apache.sis.anari.api.Sampler.Image2D map(AnariState state, Texture texture, float[] factor) throws Throwable {
        if (factor == null || (factor[0] == 1f && factor[1] == 1f && factor[2] == 1f)) {
            return map(state, texture, true);
        }
        final List<Float> key = List.of(factor[0], factor[1], factor[2]);
        final Map<List<Float>, org.apache.sis.anari.api.Sampler> cache =
                state.tintedTextureCache.computeIfAbsent(texture, (t) -> new HashMap<>());
        if (cache.get(key) instanceof org.apache.sis.anari.api.Sampler.Image2D image2D) {
            return image2D;
        }
        final RenderedImage image = texture.getImage();
        final DataType type = SRGB_TEXTURES ? DataType.UFIXED8_RGBA_SRGB : DataType.UFIXED8_VEC4;
        final Array2D imageArray = state.device.newArray2D(MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL,
                type, image.getWidth(), image.getHeight()).set(true, toRgba(image)).commit();
        //column-major diagonal matrix, applied to the sampled (r,g,b,a)
        final float[] tint = {factor[0], 0, 0, 0,  0, factor[1], 0, 0,  0, 0, factor[2], 0,  0, 0, 0, 1};
        final org.apache.sis.anari.api.Sampler.Image2D sampler = buildSampler(state, texture, texture.getSampler(), imageArray, tint, null);
        state.track(state.samplers, sampler);
        cache.put(key, sampler);
        return sampler;
    }

    /**
     * Sampler of a normal map: the values stored in [0,1] become directions in [-1,1], as in glTF.
     *
     * @param scale multiplier of the x and y components of the normals
     */
    static org.apache.sis.anari.api.Sampler.Image2D mapNormal(AnariState state, Texture texture, float scale) throws Throwable {
        return map(state, texture, normalTransform(scale), normalOffset(scale));
    }

    /**
     * Sampler giving a single channel of a texture of linear values, multiplied by a factor, as its first component.
     *
     * @param channel index of the channel, from 0 for red to 3 for alpha
     * @param factor multiplier of the values
     */
    static org.apache.sis.anari.api.Sampler.Image2D mapChannel(AnariState state, Texture texture, int channel, float factor) throws Throwable {
        return map(state, texture, channelTransform(channel, factor), new float[4]);
    }

    /** Column-major matrix of {@link #mapNormal}, applied before {@link #normalOffset(float)}. */
    static float[] normalTransform(float scale) {
        return new float[] {2*scale, 0, 0, 0,  0, 2*scale, 0, 0,  0, 0, 2, 0,  0, 0, 0, 1};
    }

    /** Offset of {@link #mapNormal}. */
    static float[] normalOffset(float scale) {
        return new float[] {-scale, -scale, -1, 0};
    }

    /** Column-major matrix of {@link #mapChannel}: the channel goes to the first component, the last one is 1 for opaque images. */
    static float[] channelTransform(int channel, float factor) {
        final float[] matrix = new float[16];
        matrix[15] = 1;
        matrix[channel * 4] = factor;
        return matrix;
    }

    /**
     * Sampler of a texture of linear values, giving transform × value + offset.
     */
    private static org.apache.sis.anari.api.Sampler.Image2D map(AnariState state, Texture texture, float[] transform, float[] offset) throws Throwable {
        final List<Float> key = new ArrayList<>(transform.length + offset.length);
        for (float v : transform) key.add(v);
        for (float v : offset) key.add(v);
        final Map<List<Float>, org.apache.sis.anari.api.Sampler> cache =
                state.transformedTextureCache.computeIfAbsent(texture, (t) -> new HashMap<>());
        if (cache.get(key) instanceof org.apache.sis.anari.api.Sampler.Image2D image2D) {
            return image2D;
        }
        final RenderedImage image = texture.getImage();
        final Array2D imageArray = state.device.newArray2D(MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL,
                DataType.UFIXED8_VEC4, image.getWidth(), image.getHeight()).set(true, toRgba(image)).commit();
        final org.apache.sis.anari.api.Sampler.Image2D sampler = buildSampler(state, texture, texture.getSampler(), imageArray, transform, offset);
        state.track(state.samplers, sampler);
        cache.put(key, sampler);
        return sampler;
    }

    private static org.apache.sis.anari.api.Sampler.Image2D buildSampler(AnariState state, Texture texture,
            org.apache.sis.scene.Sampler samplerDef, Array2D imageArray, float[] outTransform, float[] outOffset) throws Throwable {

        final org.apache.sis.anari.api.Sampler.Image2D sampler =
                state.device.newSampler(org.apache.sis.anari.api.Sampler.SubType.IMAGE2D);
        sampler.setImage(imageArray);
        sampler.setInAttribute(toAttribute(texture.getTexCoord()));
        sampler.setFilter(toFilter(samplerDef.getMagFilter(), samplerDef.getMinFilter()));
        sampler.setWrapMode1(toWrap(samplerDef.getWrapS()));
        sampler.setWrapMode2(toWrap(samplerDef.getWrapT()));
        if (outTransform != null) sampler.setOutTransform(outTransform);
        if (outOffset != null) sampler.setOutOffset(outOffset);
        sampler.commit();
        imageArray.release();
        return sampler;
    }

    /**
     * Pixels of an image as R, G, B, A bytes, not premultiplied, rows from the top.
     * The pixels are read by rows, not one by one.
     */
    static byte[] toRgba(RenderedImage image) {
        final BufferedImage argb = toArgb(image);
        final int width = argb.getWidth(), height = argb.getHeight();
        final boolean opaque = argb.getType() == BufferedImage.TYPE_INT_RGB;
        final WritableRaster raster = argb.getRaster();
        final byte[] rgba = new byte[width * height * 4];
        final int[] row = new int[width];
        int p = 0;
        for (int y = 0; y < height; y++) {
            //packed 0xAARRGGBB pixels of the row
            raster.getDataElements(0, y, width, 1, row);
            for (int x = 0; x < width; x++) {
                final int pixel = row[x];
                rgba[p++] = (byte) (pixel >> 16);
                rgba[p++] = (byte) (pixel >> 8);
                rgba[p++] = (byte) pixel;
                rgba[p++] = opaque ? (byte) 0xFF : (byte) (pixel >>> 24);
            }
        }
        return rgba;
    }

    /**
     * Average color of an image, used instead of the texture by devices without texture support.
     * The colors are averaged as linear values : the pixels are sRGB encoded, the result is linear.
     *
     * @return (r,g,b,a) in [0,1]
     */
    public static float[] averageColor(RenderedImage image) {
        final BufferedImage buffered = toArgb(image);
        final int width = buffered.getWidth(), height = buffered.getHeight();
        final boolean opaque = buffered.getType() == BufferedImage.TYPE_INT_RGB;
        final WritableRaster raster = buffered.getRaster();
        final double[] sum = new double[4];
        final int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            raster.getDataElements(0, y, width, 1, row);
            for (int x = 0; x < width; x++) {
                final int argb = row[x];
                sum[0] += SRGB_TO_LINEAR[(argb >> 16) & 0xFF];
                sum[1] += SRGB_TO_LINEAR[(argb >> 8) & 0xFF];
                sum[2] += SRGB_TO_LINEAR[argb & 0xFF];
                sum[3] += (opaque ? 255 : (argb >>> 24)) / 255.0;
            }
        }
        final double count = Math.max(1, (double) width * height);
        return new float[]{(float) (sum[0] / count), (float) (sum[1] / count), (float) (sum[2] / count), (float) (sum[3] / count)};
    }

    /**
     * The image with {@code int} ARGB pixels, not premultiplied. Other images are drawn in a new image,
     * which converts their pixels with their color model : indexed colors, gray, RGB without alpha...
     */
    static BufferedImage toArgb(RenderedImage image) {
        if (image instanceof BufferedImage buffered) {
            final int type = buffered.getType();
            if (type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB) {
                return buffered;
            }
        }
        final BufferedImage argb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = argb.createGraphics();
        try {
            g.setComposite(AlphaComposite.Src);
            g.drawRenderedImage(image, AffineTransform.getTranslateInstance(-image.getMinX(), -image.getMinY()));
        } finally {
            g.dispose();
        }
        return argb;
    }

    private static String toAttribute(String texCoord) {
        if (texCoord == null) {
            return "attribute0";
        }
        final int idx = texCoord.lastIndexOf('_');
        if (idx >= 0) {
            try {
                final int n = Integer.parseInt(texCoord.substring(idx + 1));
                if (n >= 0 && n <= 3) {
                    return "attribute" + n;
                }
            } catch (NumberFormatException ex) {
                //fallback below
            }
        }
        return "attribute0";
    }

    private static String toFilter(MagFilter mag, MinFilter min) {
        if (mag == MagFilter.NEAREST) {
            return "nearest";
        }
        if (mag == MagFilter.LINEAR) {
            return "linear";
        }
        //mag is AUTO, fall back to min filter
        return switch (min) {
            case NEAREST, NEAREST_MIPMAP_NEAREST, NEAREST_MIPMAP_LINEAR -> "nearest";
            default -> "linear";
        };
    }

    private static String toWrap(Wrap wrap) {
        return switch (wrap) {
            case CLAMP_TO_EDGE -> "clampToEdge";
            case MIRRORED_REPEAT -> "mirrorRepeat";
            case REPEAT -> "repeat";
        };
    }
}
