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

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests for {@link Vector3D#fromLatLon(double, double) } and
 * {@link Vector3D#toLatLon() }.
 *
 * @author Johann Sorel (Geomatys)
 */
public class Vector3DTest {

    private static final double TOLERANCE = 1e-12;
    private static final double HALF_SQRT2 = Math.sqrt(2) / 2;

    /**
     * Tests {@link Vector3D.Double#copy(DataType)} and the copy of vectors of long and unsigned values.
     * The values are converted from their double values: integer types wrap around,
     * except a long beyond the integer range which saturates.
     */
    @Test
    public void testCopy() {
        final Vector3D.Double v = new Vector3D.Double(300.7, -1.2, 70000);
        assertSame(v, v.copy(DataType.DOUBLE));
        assertInstanceOf(Vector3D.Byte.class, v.copy(DataType.BYTE));
        assertArrayEquals(new double[] {44, -1, 112}, v.copy(DataType.BYTE).toArrayDouble());
        assertArrayEquals(new double[] {44, 255, 112}, v.copy(DataType.UBYTE).toArrayDouble());
        assertArrayEquals(new double[] {300, 4294967295.0, 70000}, v.copy(DataType.UINT).toArrayDouble());
        assertArrayEquals(new double[] {300.7f, -1.2f, 70000}, v.copy(DataType.FLOAT).toArrayDouble());
        final Vector3D.Long large = new Vector3D.Long(1L << 40, -3, 7);
        assertSame(large, large.copy(DataType.LONG));
        assertArrayEquals(new double[] {2147483647, -3, 7}, large.copy(DataType.INT).toArrayDouble());
        final Vector3D.UInt unsigned = new Vector3D.UInt((int) 3000000000L, 5, 7);
        assertArrayEquals(new double[] {-1, 5, 7}, unsigned.copy(DataType.BYTE).toArrayDouble());         // Saturated to int.
        assertArrayEquals(new double[] {3000000000.0, 5, 7}, unsigned.copy(DataType.LONG).toArrayDouble());
        final Vector3D.UByte ubyte = new Vector3D.UByte((byte) 200, (byte) 5, (byte) 7);
        assertArrayEquals(new double[] {200, 5, 7}, ubyte.copy(DataType.SHORT).toArrayDouble());
        assertArrayEquals(new double[] {-56, 5, 7}, ubyte.copy(DataType.BYTE).toArrayDouble());
        assertThrows(UnsupportedOperationException.class, () -> v.copy(DataType.NORMALIZED_BYTE));
    }

    /**
     * fromLatLon test on remarkable points : equator/meridian origin,
     * poles, and a quadrant point.
     */
    @Test
    public void fromLatLonTest() {
        Vector3D.Double v;

        v = Vector3D.fromLatLon(0, 0);
        assertArrayEquals(new double[]{1, 0, 0}, v.toArrayDouble(), TOLERANCE);

        v = Vector3D.fromLatLon(0, Math.PI / 2);
        assertArrayEquals(new double[]{0, 1, 0}, v.toArrayDouble(), TOLERANCE);

        v = Vector3D.fromLatLon(0, Math.PI);
        assertArrayEquals(new double[]{-1, 0, 0}, v.toArrayDouble(), TOLERANCE);

        v = Vector3D.fromLatLon(Math.PI / 2, 0);
        assertArrayEquals(new double[]{0, 0, 1}, v.toArrayDouble(), TOLERANCE);

        v = Vector3D.fromLatLon(-Math.PI / 2, 0);
        assertArrayEquals(new double[]{0, 0, -1}, v.toArrayDouble(), TOLERANCE);

        v = Vector3D.fromLatLon(Math.PI / 4, Math.PI / 4);
        assertArrayEquals(new double[]{0.5, 0.5, HALF_SQRT2}, v.toArrayDouble(), TOLERANCE);
    }

    /**
     * toLatLon test on remarkable unit vectors : axis directions and a
     * quadrant point.
     */
    @Test
    public void toLatLonTest() {
        assertArrayEquals(new double[]{0, 0},
                Vector.of(1.0, 0.0, 0.0).toLatLon(), TOLERANCE);

        assertArrayEquals(new double[]{0, Math.PI / 2},
                Vector.of(0.0, 1.0, 0.0).toLatLon(), TOLERANCE);

        assertArrayEquals(new double[]{0, Math.PI},
                Vector.of(-1.0, 0.0, 0.0).toLatLon(), TOLERANCE);

        assertArrayEquals(new double[]{Math.PI / 2, 0},
                Vector.of(0.0, 0.0, 1.0).toLatLon(), TOLERANCE);

        assertArrayEquals(new double[]{-Math.PI / 2, 0},
                Vector.of(0.0, 0.0, -1.0).toLatLon(), TOLERANCE);

        assertArrayEquals(new double[]{Math.PI / 4, Math.PI / 4},
                Vector.of(0.5, 0.5, HALF_SQRT2).toLatLon(), TOLERANCE);
    }

    /**
     * Round trip test : converting latitude/longitude to a vector and back
     * must return the original angles, for a set of angles away from the
     * poles where longitude stays well defined.
     */
    @Test
    public void latLonRoundTripTest() {
        final double[] latitudes = {-Math.PI / 3, -Math.PI / 6, 0, Math.PI / 6, Math.PI / 3};
        final double[] longitudes = {-3 * Math.PI / 4, -Math.PI / 3, 0, Math.PI / 3, 3 * Math.PI / 4};

        Vector3D.Double v;
        for (double lat : latitudes) {
            for (double lon : longitudes) {
                v = Vector3D.fromLatLon(lat, lon);
                final double[] latLon = v.toLatLon();
                assertEquals(lat, latLon[0], TOLERANCE);
                assertEquals(lon, latLon[1], TOLERANCE);
            }
        }
    }

}
