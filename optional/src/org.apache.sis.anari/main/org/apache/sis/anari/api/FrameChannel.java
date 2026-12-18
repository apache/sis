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
package org.apache.sis.anari.api;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;

/**
 * Pixels of a mapped frame channel, in the type given by the device. A device may return another
 * type than the one requested with the frame parameters, for example floats instead of bytes.
 * Rows go from the bottom of the image, like in OpenGL. The 8 bits colors are in the order R, G, B, A,
 * or B, G, R, A with the colors multiplied by the alpha when the frame asked for the pixels of JavaFX,
 * see {@link Frame#setChannelColorBgraPremultiplied(boolean)}.
 *
 * @param data pixels, valid until the channel is unmapped
 * @param width image width in pixels
 * @param height image height in pixels
 * @param type pixel type returned by the device
 * @param bgraPremultiplied whether the 8 bits pixels are B, G, R, A bytes with the colors multiplied by the alpha
 *
 * @author Johann Sorel
 */
public record FrameChannel(MemorySegment data, int width, int height, DataType type, boolean bgraPremultiplied) {

    /** Values of 4 bytes in the native order, unaligned : the frame pixels are not always aligned. */
    private static final ValueLayout.OfInt PIXEL = ValueLayout.JAVA_INT_UNALIGNED;
    /**
     * Pixels of 4 bytes read in the little endian order: R, G, B, A bytes are {@code 0xAABBGGRR}, and B, G, R, A
     * bytes are {@code 0xAARRGGBB}.
     */
    private static final ValueLayout.OfInt BYTES = ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat COMPONENT = ValueLayout.JAVA_FLOAT_UNALIGNED;

    /** Steps of the linear to sRGB conversion table, the error is below a quarter of a byte unit. */
    private static final int LUT_STEPS = 16384;
    /** sRGB encoded bytes of the linear values {@code i / LUT_STEPS}. */
    private static final byte[] LINEAR_TO_SRGB = new byte[LUT_STEPS + 1];
    static {
        for (int i = 0; i <= LUT_STEPS; i++) {
            final double v = i / (double) LUT_STEPS;
            final double encoded = (v <= 0.0031308) ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - 0.055;
            LINEAR_TO_SRGB[i] = (byte) Math.round(encoded * 255);
        }
    }

    /**
     * Pixels of a channel, 8 bits colors in the order R, G, B, A.
     *
     * @param data pixels, valid until the channel is unmapped
     * @param width image width in pixels
     * @param height image height in pixels
     * @param type pixel type returned by the device
     */
    public FrameChannel(MemorySegment data, int width, int height, DataType type) {
        this(data, width, height, type, false);
    }

    /**
     * @param type pixel type
     * @return bytes per pixel of the types converted by {@link #toRgba8()}, 0 for the other types
     */
    static int bytesPerPixel(DataType type) {
        return switch (type) {
            case UFIXED8_RGBA_SRGB, UFIXED8_VEC4 -> 4;
            case FLOAT32_VEC4 -> 16;
            default -> 0;
        };
    }

    /**
     * @return true if the pixels can be converted by this class
     */
    public boolean isConvertible() {
        return bytesPerPixel(type) != 0;
    }

    /**
     * @return true if the channel has no pixels, for example a channel not enabled on the frame
     */
    public boolean isEmpty() {
        return data.byteSize() == 0 || width < 1 || height < 1;
    }

    /**
     * Values of a float channel, like {@code channel.depth} or a {@code FLOAT32_VEC4} color channel,
     * rows from the bottom, all components of a pixel together.
     *
     * @return {@code width * height * components} values
     * @throws IllegalStateException if the pixel type is not {@code FLOAT32} or a {@code FLOAT32} vector
     */
    public float[] toFloats() {
        if (type.primitiveClass != float.class) throw unsupported();
        final float[] values = new float[width * height * type.nbComponent];
        MemorySegment.copy(data, COMPONENT, 0, values, 0, values.length);
        return values;
    }

    /**
     * Values of a {@code UINT32} channel, like {@code channel.objectId}, rows from the bottom.
     * Values above {@code Integer.MAX_VALUE} are negative : the "no object" value {@code ~0u} is -1.
     *
     * @return {@code width * height} values
     * @throws IllegalStateException if the pixel type is not {@code UINT32}
     */
    public int[] toInts() {
        if (type != DataType.UINT32) throw unsupported();
        final int[] values = new int[width * height];
        MemorySegment.copy(data, PIXEL, 0, values, 0, values.length);
        return values;
    }

    /**
     * Pixels as 8 bits RGBA, sRGB encoded, rows from the bottom. Byte pixels are copied, float
     * pixels are linear values : the colors are clamped to [0,1] and sRGB encoded, the alpha clamped.
     *
     * @return {@code width * height * 4} bytes
     * @throws IllegalStateException if the pixel type is not supported
     */
    public byte[] toRgba8() {
        final int count = width * height;
        final byte[] rgba = new byte[count * 4];
        switch (type) {
            case UFIXED8_RGBA_SRGB, UFIXED8_VEC4 -> {
                if (bgraPremultiplied) {
                    final MemorySegment target = MemorySegment.ofArray(rgba);
                    for (long offset = 0; offset < rgba.length; offset += 4) {
                        target.set(BYTES, offset, swapRedBlue(unpremultiply(data.get(BYTES, offset))));
                    }
                } else {
                    MemorySegment.copy(data, ValueLayout.JAVA_BYTE, 0, rgba, 0, rgba.length);
                }
            }
            case FLOAT32_VEC4 -> {
                long offset = 0;
                for (int i = 0; i < rgba.length; i += 4, offset += 16) {
                    rgba[i]     = srgb(data.get(COMPONENT, offset));
                    rgba[i + 1] = srgb(data.get(COMPONENT, offset + 4));
                    rgba[i + 2] = srgb(data.get(COMPONENT, offset + 8));
                    rgba[i + 3] = alpha(data.get(COMPONENT, offset + 12));
                }
            }
            default -> throw unsupported();
        }
        return rgba;
    }

    /**
     * One row of pixels as packed {@code 0xAARRGGBB} integers, not premultiplied, sRGB encoded.
     * Float pixels are converted as in {@link #toRgba8()}.
     *
     * @param row row index, 0 is the bottom row of the image
     * @param target receives {@link #width()} pixels
     * @param offset index of the first pixel in the target
     * @throws IllegalStateException if the pixel type is not supported
     */
    public void toArgbRow(int row, int[] target, int offset) {
        final long start = (long) row * width * bytesPerPixel(type);
        switch (type) {
            case UFIXED8_RGBA_SRGB, UFIXED8_VEC4 -> {
                MemorySegment.copy(data, BYTES, start, target, offset, width);
                for (int x = offset; x < offset + width; x++) {
                    target[x] = bgraPremultiplied ? unpremultiply(target[x]) : swapRedBlue(target[x]);
                }
            }
            case FLOAT32_VEC4 -> {
                long p = start;
                for (int x = 0; x < width; x++, p += 16) {
                    target[offset + x] = (alpha(data.get(COMPONENT, p + 12)) & 0xFF) << 24
                            | (srgb(data.get(COMPONENT, p)) & 0xFF) << 16
                            | (srgb(data.get(COMPONENT, p + 4)) & 0xFF) << 8
                            | (srgb(data.get(COMPONENT, p + 8)) & 0xFF);
                }
            }
            default -> throw unsupported();
        }
    }

    /**
     * Pixels as 8 bits BGRA with premultiplied alpha, the format of the JavaFX pixel buffers,
     * rows from the bottom. Written in the given array, so it can be reused between frames.
     * The pixels of a channel already in this format are copied.
     *
     * @param target receives {@code width * height * 4} bytes
     * @throws IllegalStateException if the pixel type is not supported
     * @throws IndexOutOfBoundsException if the target is too small
     */
    public void toBgraPre(byte[] target) {
        final int count = width * height;
        if (target.length < count * 4) {
            throw new IndexOutOfBoundsException("Target of " + target.length + " bytes for " + count + " pixels");
        }
        switch (type) {
            case UFIXED8_RGBA_SRGB, UFIXED8_VEC4 -> {
                if (bgraPremultiplied) {
                    MemorySegment.copy(data, ValueLayout.JAVA_BYTE, 0, target, 0, count * 4);
                } else {
                    //by rows of integers, much faster than by bytes
                    final MemorySegment pixels = MemorySegment.ofArray(target);
                    final int[] row = new int[width];
                    for (int y = 0; y < height; y++) {
                        final long offset = (long) y * width * 4;
                        MemorySegment.copy(data, BYTES, offset, row, 0, width);
                        for (int x = 0; x < width; x++) {
                            row[x] = premultiply(swapRedBlue(row[x]));
                        }
                        MemorySegment.copy(row, 0, pixels, BYTES, offset, width);
                    }
                }
            }
            case FLOAT32_VEC4 -> {
                long p = 0;
                for (int i = 0; i < count * 4; i += 4, p += 16) {
                    putBgraPre(target, i, (alpha(data.get(COMPONENT, p + 12)) & 0xFF) << 24
                            | (srgb(data.get(COMPONENT, p)) & 0xFF) << 16
                            | (srgb(data.get(COMPONENT, p + 4)) & 0xFF) << 8
                            | (srgb(data.get(COMPONENT, p + 8)) & 0xFF));
                }
            }
            default -> throw unsupported();
        }
    }

    /**
     * Swap the bytes of red and blue: R, G, B, A bytes read in the little endian order become {@code 0xAARRGGBB},
     * and the reverse.
     */
    private static int swapRedBlue(int pixel) {
        return (pixel & 0xFF00FF00) | ((pixel >>> 16) & 0xFF) | ((pixel & 0xFF) << 16);
    }

    /**
     * @param argb a pixel as {@code 0xAARRGGBB}
     * @return the pixel with the colors multiplied by the alpha, rounded as {@code (c a + 127) / 255}
     */
    private static int premultiply(int argb) {
        final int a = argb >>> 24;
        if (a == 0xFF) return argb;
        final int r = (((argb >>> 16) & 0xFF) * a + 127) / 255;
        final int g = (((argb >>> 8) & 0xFF) * a + 127) / 255;
        final int b = ((argb & 0xFF) * a + 127) / 255;
        return a << 24 | r << 16 | g << 8 | b;
    }

    /**
     * @param argb a pixel as {@code 0xAARRGGBB} with the colors multiplied by the alpha
     * @return the pixel with the colors divided by the alpha, transparent black if the alpha is 0
     */
    private static int unpremultiply(int argb) {
        final int a = argb >>> 24;
        if (a == 0xFF) return argb;
        if (a == 0) return 0;
        final int r = Math.min(255, (((argb >>> 16) & 0xFF) * 255 + a / 2) / a);
        final int g = Math.min(255, (((argb >>> 8) & 0xFF) * 255 + a / 2) / a);
        final int b = Math.min(255, ((argb & 0xFF) * 255 + a / 2) / a);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /**
     * Write a pixel as B, G, R, A bytes with the colors premultiplied by the alpha.
     */
    private static void putBgraPre(byte[] target, int i, int argb) {
        final int a = argb >>> 24;
        int r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        if (a != 0xFF) {
            r = (r * a + 127) / 255;
            g = (g * a + 127) / 255;
            b = (b * a + 127) / 255;
        }
        target[i]     = (byte) b;
        target[i + 1] = (byte) g;
        target[i + 2] = (byte) r;
        target[i + 3] = (byte) a;
    }

    private IllegalStateException unsupported() {
        return new IllegalStateException("Unsupported frame pixel type " + type);
    }

    /** Linear value in [0,1] (NaN as 0), encoded with the sRGB transfer function. */
    private static byte srgb(float linear) {
        return LINEAR_TO_SRGB[(int) (clamp(linear) * LUT_STEPS + 0.5)];
    }

    /** Alpha value in [0,1] (NaN as 0) as a byte. */
    private static byte alpha(float value) {
        return (byte) Math.round(clamp(value) * 255);
    }

    private static double clamp(float v) {
        return (v > 0) ? Math.min(1, v) : 0;     //NaN as 0
    }
}
