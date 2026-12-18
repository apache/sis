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
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests the pixel conversions of {@link TextureMapper} and the color conversions.
 *
 * @author Johann Sorel
 */
public class TextureMapperTest {

    private static int u(byte b) {
        return b & 0xFF;
    }

    /**
     * Indexed images give the colors of their palette, not their indices.
     */
    @Test
    public void testIndexedImage() {
        final IndexColorModel palette = new IndexColorModel(8, 2,
                new byte[]{10, (byte) 200}, new byte[]{20, (byte) 150}, new byte[]{30, (byte) 100});
        final BufferedImage image = new BufferedImage(2, 1, BufferedImage.TYPE_BYTE_INDEXED, palette);
        image.getRaster().setSample(0, 0, 0, 1);
        image.getRaster().setSample(1, 0, 0, 0);
        final byte[] rgba = TextureMapper.toRgba(image);
        assertArrayEquals(new int[]{200, 150, 100, 255, 10, 20, 30, 255},
                new int[]{u(rgba[0]), u(rgba[1]), u(rgba[2]), u(rgba[3]), u(rgba[4]), u(rgba[5]), u(rgba[6]), u(rgba[7])});
    }

    /**
     * Images without alpha are opaque, the rows go from the top.
     */
    @Test
    public void testOpaqueImages() {
        for (int type : new int[]{BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_INT_RGB}) {
            final BufferedImage image = new BufferedImage(1, 2, type);
            image.setRGB(0, 0, 0x112233);
            image.setRGB(0, 1, 0x445566);
            final byte[] rgba = TextureMapper.toRgba(image);
            assertArrayEquals(new int[]{0x11, 0x22, 0x33, 255, 0x44, 0x55, 0x66, 255},
                    new int[]{u(rgba[0]), u(rgba[1]), u(rgba[2]), u(rgba[3]), u(rgba[4]), u(rgba[5]), u(rgba[6]), u(rgba[7])},
                    "image type " + type);
        }
    }

    /**
     * The average color is computed from the linear values of the sRGB pixels.
     */
    @Test
    public void testAverageIsLinear() {
        final BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x808080);
        final float[] average = TextureMapper.averageColor(image);
        //sRGB 128 is the linear value 0.2158
        assertEquals(0.2158f, average[0], 1e-3f);
        assertEquals(1f, average[3], 1e-6f);
    }

    /** Result of matrix × value + offset, with a column-major matrix as in ANARI. */
    private static float[] apply(float[] matrix, float[] offset, float... value) {
        final float[] result = offset.clone();
        for (int c = 0; c < 4; c++) {
            for (int r = 0; r < 4; r++) result[r] += matrix[c*4 + r] * value[c];
        }
        return result;
    }

    /**
     * The values of normal maps in [0,1] are directions in [-1,1], the scale applies to x and y only.
     */
    @Test
    public void testNormalTransform() {
        for (float scale : new float[] {1, 0.5f, 0}) {
            final float[] m = TextureMapper.normalTransform(scale), t = TextureMapper.normalOffset(scale);
            assertArrayEquals(new float[] {0, 0, 1, 1}, apply(m, t, 0.5f, 0.5f, 1, 1), 1e-6f);
            assertArrayEquals(new float[] {scale, -scale, 0, 1}, apply(m, t, 1, 0, 0.5f, 1), 1e-6f);
        }
    }

    /**
     * Each channel of a packed texture is given as the first component.
     */
    @Test
    public void testChannelTransform() {
        final float[] value = {0.1f, 0.2f, 0.3f, 1};
        for (int channel = 0; channel < 3; channel++) {
            assertEquals(value[channel] * 0.5f, apply(TextureMapper.channelTransform(channel, 0.5f), new float[4], value)[0], 1e-6f);
        }
    }

    @Test
    public void testColorConversion() {
        final Color srgb = new Color(165, 170, 145);
        final Color linear = ColorConversion.srgbToLinear(srgb);
        assertTrue(linear.getRed() < srgb.getRed());
        final Color back = ColorConversion.linearToSrgb(linear);
        assertEquals(srgb.getRed(), back.getRed(), 1);
        assertEquals(srgb.getGreen(), back.getGreen(), 1);
        assertEquals(srgb.getBlue(), back.getBlue(), 1);
    }
}
