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

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link FrameChannel}.
 *
 * @author Johann Sorel
 */
public class FrameChannelTest {

    private static int u(byte b) {
        return b & 0xFF;
    }

    @Test
    public void testBytesAreCopied() {
        try (Arena arena = Arena.ofConfined()) {
            final byte[] values = {1, 2, 3, 4, (byte) 250, 6, 7, (byte) 255};
            final MemorySegment data = arena.allocateFrom(ValueLayout.JAVA_BYTE, values);
            for (DataType type : new DataType[]{DataType.UFIXED8_RGBA_SRGB, DataType.UFIXED8_VEC4}) {
                assertArrayEquals(values, new FrameChannel(data, 2, 1, type).toRgba8());
            }
        }
    }

    @Test
    public void testFloatsAreEncoded() {
        try (Arena arena = Arena.ofConfined()) {
            //linear values : sRGB encoded, clamped to [0,1], alpha kept linear
            final float[] values = {0, 0.5f, 1, 1, 2, -1, Float.NaN, 0.5f};
            final MemorySegment data = arena.allocateFrom(ValueLayout.JAVA_FLOAT, values);
            final byte[] rgba = new FrameChannel(data, 2, 1, DataType.FLOAT32_VEC4).toRgba8();
            assertEquals(8, rgba.length);
            assertEquals(0, u(rgba[0]));
            assertEquals(188, u(rgba[1]));
            assertEquals(255, u(rgba[2]));
            assertEquals(255, u(rgba[3]));
            assertEquals(255, u(rgba[4]));
            assertEquals(0, u(rgba[5]));
            assertEquals(0, u(rgba[6]));
            assertEquals(128, u(rgba[7]));
        }
    }

    /**
     * The sRGB encoding table gives the value of the transfer function, within one unit.
     */
    @Test
    public void testEncodingAccuracy() {
        try (Arena arena = Arena.ofConfined()) {
            final int count = 4096;
            final MemorySegment data = arena.allocate(ValueLayout.JAVA_FLOAT, count * 4L);
            for (int i = 0; i < count; i++) {
                data.setAtIndex(ValueLayout.JAVA_FLOAT, i * 4L, i / (float) (count - 1));
            }
            final byte[] rgba = new FrameChannel(data, count, 1, DataType.FLOAT32_VEC4).toRgba8();
            for (int i = 0; i < count; i++) {
                final double v = i / (double) (count - 1);
                final double exact = 255 * ((v <= 0.0031308) ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - 0.055);
                assertEquals(exact, u(rgba[i * 4]), 1, "linear value " + v);
            }
        }
    }

    /**
     * Rows as packed ARGB integers, bytes and floats.
     */
    @Test
    public void testArgbRow() {
        try (Arena arena = Arena.ofConfined()) {
            //two rows of one pixel, the second row is red and half transparent
            final MemorySegment bytes = arena.allocateFrom(ValueLayout.JAVA_BYTE, new byte[]{1, 2, 3, 4, (byte) 255, 0, 0, (byte) 128});
            final int[] row = new int[3];
            new FrameChannel(bytes, 1, 2, DataType.UFIXED8_RGBA_SRGB).toArgbRow(1, row, 2);
            assertEquals(0x80FF0000, row[2]);
            new FrameChannel(bytes, 1, 2, DataType.UFIXED8_VEC4).toArgbRow(0, row, 0);
            assertEquals(0x04010203, row[0]);

            final MemorySegment floats = arena.allocateFrom(ValueLayout.JAVA_FLOAT, 1, 0.5f, 0, 1);
            new FrameChannel(floats, 1, 1, DataType.FLOAT32_VEC4).toArgbRow(0, row, 1);
            assertEquals(0xFFFFBC00, row[1]);
        }
    }

    /**
     * Pixels as BGRA bytes premultiplied by the alpha, for JavaFX.
     */
    @Test
    public void testBgraPre() {
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment bytes = arena.allocateFrom(ValueLayout.JAVA_BYTE,
                    new byte[]{10, 20, 30, (byte) 255, (byte) 200, 100, 50, (byte) 128});
            final byte[] bgra = new byte[8];
            new FrameChannel(bytes, 2, 1, DataType.UFIXED8_VEC4).toBgraPre(bgra);
            //opaque pixel : swapped only
            assertEquals(30, u(bgra[0]));
            assertEquals(20, u(bgra[1]));
            assertEquals(10, u(bgra[2]));
            assertEquals(255, u(bgra[3]));
            //half transparent pixel : premultiplied
            assertEquals(25, u(bgra[4]));
            assertEquals(50, u(bgra[5]));
            assertEquals(100, u(bgra[6]));
            assertEquals(128, u(bgra[7]));
            assertThrows(IndexOutOfBoundsException.class, () -> new FrameChannel(bytes, 2, 1, DataType.UFIXED8_VEC4).toBgraPre(new byte[4]));
        }
    }

    /**
     * The conversion to BGRA by rows gives the bytes of the formula, for every alpha and on several rows.
     */
    @Test
    public void testBgraPreOfRows() {
        try (Arena arena = Arena.ofConfined()) {
            final int width = 37, height = 23, count = width * height;
            final byte[] rgba = new byte[count * 4];
            new java.util.Random(7).nextBytes(rgba);
            for (int i = 3; i < rgba.length; i += 16) rgba[i] = (byte) 255;     //some opaque pixels
            final byte[] bgra = new byte[count * 4];
            new FrameChannel(arena.allocateFrom(ValueLayout.JAVA_BYTE, rgba), width, height, DataType.UFIXED8_RGBA_SRGB).toBgraPre(bgra);
            for (int i = 0; i < rgba.length; i += 4) {
                final int a = u(rgba[i + 3]);
                for (int c = 0; c < 3; c++) {
                    final int value = u(rgba[i + 2 - c]);
                    assertEquals((a == 255) ? value : (value * a + 127) / 255, u(bgra[i + c]), "pixel " + i / 4);
                }
                assertEquals(a, u(bgra[i + 3]));
            }
        }
    }

    /**
     * A channel given by the device in the order B, G, R, A, premultiplied: copied for JavaFX, converted back for the others.
     */
    @Test
    public void testBgraPremultipliedChannel() {
        try (Arena arena = Arena.ofConfined()) {
            //opaque, half transparent, transparent
            final byte[] values = {30, 20, 10, (byte) 255, 25, 50, 100, (byte) 128, 0, 0, 0, 0};
            final FrameChannel channel = new FrameChannel(arena.allocateFrom(ValueLayout.JAVA_BYTE, values), 3, 1,
                    DataType.UFIXED8_RGBA_SRGB, true);
            final byte[] bgra = new byte[12];
            channel.toBgraPre(bgra);
            assertArrayEquals(values, bgra);
            final int[] row = new int[3];
            channel.toArgbRow(0, row, 0);
            assertEquals(0xFF0A141E, row[0]);
            assertEquals(0x80C76432, row[1]);       //divided by the alpha: 199, 100, 50 (200 before, the multiplication rounds)
            assertEquals(0, row[2]);
            final byte[] rgba = channel.toRgba8();
            assertArrayEquals(new byte[]{10, 20, 30, (byte) 255, (byte) 199, 100, 50, (byte) 128, 0, 0, 0, 0}, rgba);
        }
    }

    /**
     * The opaque pixels converted to BGRA and back are the same.
     */
    @Test
    public void testBgraRoundTrip() {
        try (Arena arena = Arena.ofConfined()) {
            final byte[] rgba = new byte[64 * 4];
            new java.util.Random(3).nextBytes(rgba);
            for (int i = 3; i < rgba.length; i += 4) rgba[i] = (byte) 255;
            final byte[] bgra = new byte[rgba.length];
            new FrameChannel(arena.allocateFrom(ValueLayout.JAVA_BYTE, rgba), 8, 8, DataType.UFIXED8_VEC4).toBgraPre(bgra);
            final FrameChannel back = new FrameChannel(arena.allocateFrom(ValueLayout.JAVA_BYTE, bgra), 8, 8, DataType.UFIXED8_VEC4, true);
            assertArrayEquals(rgba, back.toRgba8());
        }
    }

    @Test
    public void testUnsupportedType() {
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment data = arena.allocate(8);
            assertThrows(IllegalStateException.class, () -> new FrameChannel(data, 1, 1, DataType.FLOAT64).toRgba8());
        }
    }
}
