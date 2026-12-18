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
package org.apache.sis.geometries.adapter;

import java.util.List;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Empty;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.surface.Cylinder;
import org.apache.sis.geometries.surface.Sphere;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link WellKnownText3} and its text structure {@link TextGeometry}.
 *
 * @author Johann Sorel (Geomatys)
 */
public final class WellKnownText3Test {
    /**
     * The codec under test.
     */
    private final WellKnownText3 codec = new WellKnownText3();

    /**
     * Creates a new test case.
     */
    public WellKnownText3Test() {
    }

    /**
     * Asserts that parsing then writing a text structure gives the expected text.
     */
    private static void assertText(final String expected, final String text) {
        final List<TextGeometry> geometries = TextGeometry.parse(text);
        assertEquals(1, geometries.size(), text);
        assertEquals(expected, geometries.get(0).toString(), text);
    }

    /**
     * Asserts that decoding then encoding a geometry gives the expected text.
     */
    private void assertGeometry(final String expected, final String text) {
        assertEquals(expected, codec.encode(codec.decode(text)), text);
    }

    /**
     * Tests that the text structure writes back the texts in canonical form.
     */
    @Test
    public void testTextRoundTrip() {
        for (final String text : new String[] {
            "G_POINT [2.35 4.56]",
            "G_POINT <P:2, M:1> {P:crs='OGC:CRS84', P.0:name='lon', P.1:name='lat', M:unit='m'} [2.35 48.85] [123]",
            "G_LINESTRING <P/2> [30, 10, 2] [10, 30, 40]",
            "G_LINESTRING <P/2, T:1i64, SPEED:1i32 ; VEHICLE:1i32> {P:crs='OGC:CRS84', T:unit='s', T:epoch='2026-11-30T08:00:00Z', SPEED:unit='km/h'}"
                    + " [2.3, 2.31, 2.33] [48.8, 48.81, 48.81] [0, 192, 465] [42, 38, 0] [17]",
            "G_LINESTRING <P:2, Z:1> [0 0, 1 1, 2 2] [5, nan, 7]",
            "G_LINESTRING <P:2, Z:1> [0 0, 1 1, 2 2] [-inf, 3, inf]",
            "G_POLYGON <P:2, HOLE:1b ; ID:1i64> ([0 0, 10 0, 10 10, 0 10, 0 0] [F], [2 2, 4 2, 4 4, 2 4, 2 2] [T]) [42]",
            "G_COLLECTION <P:2> {P:crs='OGC:CRS84'} (G_POINT [4 6], G_LINESTRING <;ID:1i32> {ID:note='road identifier'} [4 6, 7 10] [2])",
            "G_COLLECTION (G_POINT <P:3> [1 2 3], G_LINESTRING [4 6, 7 10])",
            "G_POINT {P:note='it\\'s fine'} [1 2]",
            "G_POINT <P:2, ID:1u64> [1 2] [18446744073709551615]",
            "G_POINT <P:2, ID:1i64> [1 2] [9007199254740993]",
            "G_POINT <P:2, ID:1u32> [1 2] [4294967295]",
            "G_POINT <P:2f32> [0.1 2]",
            "G_GEOMETRY <P:3, T:1i64> EMPTY",
            "G_COLLECTION POINT EMPTY",
            "G_TRIANGLES <P:3, NORMAL:3f32, TEXCOORD_0:2f32 ; INDEX:1u32> [0 0 0, 1 0 0, 1 1 0, 0 1 0] [0 0 1] [0 0, 1 0, 1 1, 0 1] [0, 1, 2, 0, 2, 3]",
            "G_FRUSTUM <P:3> (G_PLANE <;NORMAL:3> [0 0 0] [1 0 0], G_PLANE <;NORMAL:3> [10 0 0] [-1 0 0])",
            "G_SPIRAL <P:2 ; FRAME:2, CURVATURE:2> [0 0] [1 0] [0 0, 10 0.02, 30 0.02]",
        }) {
            assertText(text, text);
        }
    }

    /**
     * Tests that the text structure writes non-canonical texts in canonical form.
     */
    @Test
    public void testTextCanonicalForm() {
        assertText("G_LINESTRING <P:2, Z:1> [0 0, 1 1] [5, nan]", "G_LINESTRING<P:2,Z:1>[0 0,1 1][5,]");
        assertText("G_POINT [1.5 20]", "G_POINT <P:2> [ +1.50  2e1 ]");
        assertText("G_RAY <P:2 ; DIRECTION:2> [0 0] [1 1]", "G_RAY <;DIRECTION:2> [0 0] [1 1]");
        assertText("G_POINT <P:2, OK:1b> [1 2] [T]", "G_POINT <P:2, OK:1b> [1 2] [1]");
        assertText("G_POINT {P:note='line1\\nline2 café'} [1 2]", "G_POINT {P:note='line1\\nline2 caf\\u00e9'} [1 2]");
        assertText("G_POINT {P:scale=0.5, P:offset=3} [1 2]", "G_POINT {P:scale=5e-1, P:offset=+3} [1 2]");
        assertText("G_POINT <P:2, ID:1i32, OK:1b> [1 2] [0] [F]", "G_POINT <P:2, ID:1i32, OK:1b> [1 2] [nan] [nan]");
        assertText("G_LINESTRING <P:2, ID:1i16> [0 0, 1 1] [0, 0]", "G_LINESTRING <P:2, ID:1i16> [0 0, 1 1] [, nan]");
        assertText("G_LINESTRING <P/3> [1, 2, 3] [4, 5, 6] [100, 100, 100]", "G_LINESTRING <P/3> [1, 2, 3] [4, 5, 6] [100]");
        assertEquals(2, TextGeometry.parse("G_POINT [1 2]\nG_LINESTRING [0 0, 1 1]").size());
    }

    /**
     * Tests that the text structure rejects malformed texts.
     */
    @Test
    public void testTextErrors() {
        for (final String text : new String[] {
            "G_POINT [1 2 3]",
            "G_LINESTRING <P:2, Z:1> [0 0, 1 1, 2 2] [5, 6]",
            "G_POINT <M:1> [1]",
            "G_POINT <P:2, P:3> [1 2]",
            "G_POINT []",
            "G_POINT <P:2i8> [1 200]",
            "G_POINT <P:2i32> [1 2.5]",
            "G_POINT [inf2 1]",
            "G_POINT [.5 1]",
            "G_POINT {Q:crs='EPSG:4326'} [1 2]",
            "G_POINT {P.2:name='z'} [1 2]",
            "G_POINT {P:scale='x'} [1 2]",
            "G_POINT {P:name='a', P:name='b'} [1 2]",
            "G_COLLECTION <P:2> {P:crs='OGC:CRS84'} (G_POINT {P:crs='EPSG:4326'} [4 6])",
            "G_COLLECTION <P:2> {P:name='xy'} (G_POINT {P.0:name='x'} [4 6])",
            "G_COLLECTION <P:2> (G_POINT <P:3> [1 2 3])",
            "G_POINT {P:note='bad\\q'} [1 2]",
            "G_POINT {P:note='\\ud800'} [1 2]",
            "G_POINT {P:note='unterminated} [1 2]",
            "G_POINT [1 2] trailing",
            "G_LINESTRING <P/2> [1, 2, 3] [4, 5]",
        }) {
            assertThrows(IllegalArgumentException.class, () -> TextGeometry.parse(text), text);
        }
    }

    /**
     * Tests that decoding then encoding the supported types gives the same text.
     */
    @Test
    public void testGeometryRoundTrip() {
        for (final String text : new String[] {
            "G_POINT [1 2]",
            "G_POINT <P:3, T:1i64> [2.35 48.85 35] [1790000000]",
            "G_POINT <P:2, ID:1i64> [1 2] [9007199254740993]",
            "G_LINE [0 0, 1 1]",
            "G_LINESTRING [0 0, 1 1, 2 0]",
            "G_LINEARRING [0 0, 4 0, 4 4, 0 0]",
            "G_CIRCULARSTRING [0 0, 1 1, 2 0, 3 -1, 4 0]",
            "G_GEODESIC {P:crs='EPSG:4326'} [48.85 2.35, 40.73 -73.99]",
            "G_RHUMB [0 0, 1 1]",
            "G_BBOX [0 0, 10 5]",
            "G_POLYGON ([0 0, 10 0, 10 10, 0 10, 0 0], [2 2, 4 2, 4 4, 2 4, 2 2])",
            "G_TRIANGLE ([0 0, 0 1, 1 1, 0 0])",
            "G_POLYHEDRALSURFACE <P:3> (([0 0 0, 0 1 0, 1 1 0, 1 0 0, 0 0 0]), ([0 0 0, 0 1 0, 0 1 1, 0 0 1, 0 0 0]))",
            "G_TIN <P:3> (([0 0 0, 0 0 1, 0 1 0, 0 0 0]), ([0 0 0, 0 1 0, 1 1 0, 0 0 0]))",
            "G_POLYHEDRON <P:3> ((([0 0 0, 0 1 0, 1 0 0, 0 0 0]), ([0 0 0, 1 0 0, 0 0 1, 0 0 0]),"
                    + " ([0 0 0, 0 0 1, 0 1 0, 0 0 0]), ([1 0 0, 0 1 0, 0 0 1, 1 0 0])))",
            "G_COMPOUNDCURVE (G_CIRCULARSTRING [0 0, 1 1, 2 0], G_LINESTRING [2 0, 3 1])",
            "G_CURVEPOLYGON (G_CIRCULARSTRING [-2 0, -1 -1, 0 0, 1 -1, 2 0, 0 2, -2 0], G_LINESTRING [-1 0, 0 0.5, 1 0, 0 1, -1 0])",
            "G_SOLID (G_TIN <P:3> (([0 0 0, 0 1 0, 1 0 0, 0 0 0]), ([0 0 0, 1 0 0, 0 0 1, 0 0 0])))",
            "G_COLLECTION POLYGON (G_POLYGON ([0 0, 4 0, 4 4, 0 0]), G_POLYGON ([5 5, 9 5, 9 9, 5 5]))",
            "G_COLLECTION (G_POINT <P:3> [1 2 3], G_LINESTRING [4 6, 7 10])",
            "G_COLLECTION POINT <P:2, T:1i64> [2.3 48.8, 2.4 48.9, 2.5 49] [10, 20, 30]",
            "G_COLLECTION POINT EMPTY",
            "G_RAY <P:2 ; DIRECTION:2> [0 0] [1 1]",
            "G_HYPERPLANE <P:3 ; NORMAL:3> [0 0 5] [0 0 1]",
            "G_PLANE <P:3 ; NORMAL:3> [0 0 0] [0 1 0]",
            "G_SPHERE <P:3, RADIUS:1> [0 0 0] [6371000]",
            "G_CYLINDER <P:3, RADIUS:1> [0 0 0, 0 0 10] [2, 0]",
            "G_CAPSULE <P:3, RADIUS:1> [0 0 0, 0 0 4] [1]",
            "G_PRISM <;RANGE:2> (G_POLYGON ([0 0, 10 0, 10 10, 0 10, 0 0])) [0 12]",
            "G_LINES <P:2 ; INDEX:1u32> [0 0, 1 0, 1 1] [0, 1, 1, 2]",
            "G_TRIANGLES <P:3, NORMAL:3f32 ; INDEX:1u32> [0 0 0, 1 0 0, 1 1 0, 0 1 0] [0 0 1, 0 0 1, 0 0 1, 0 0 1] [0, 1, 2, 0, 2, 3]",
            "G_QUADS <P:3 ; INDEX:1u32> [0 0 0, 1 0 0, 1 1 0, 0 1 0, 2 0 0, 2 1 0] [0, 1, 2, 3, 1, 4, 5, 2]",
            "G_GEOMETRY <P:3, T:1i64> EMPTY",
        }) {
            assertGeometry(text, text);
        }
    }

    /**
     * Tests the decoded geometries and their values.
     */
    @Test
    public void testDecode() {
        final Point point = assertInstanceOf(Point.class, codec.decode("G_POINT <P:2, M:1> [2.35 48.85] [123]"));
        assertArrayEquals(new double[] {2.35, 48.85}, point.getPosition().toArrayDouble());
        assertEquals(123, point.getAttribute("M").get(0));

        final Point zero = assertInstanceOf(Point.class, codec.decode("G_POINT <P:2, ID:1i32> [1 2] [nan]"));
        assertEquals(0, zero.getAttribute("ID").get(0));

        final LineString line = assertInstanceOf(LineString.class, codec.decode("G_LINESTRING <P:2, Z:1> [5 5] [0, 10, 20]"));
        final DataPoints points = line.getDataPoints();
        assertEquals(3, points.size());
        assertArrayEquals(new double[] {5, 5}, points.getPosition(2).toArrayDouble());
        assertEquals(20, points.getAttribute(2, "Z").get(0));

        final LineString quantized = assertInstanceOf(LineString.class,
                codec.decode("G_LINESTRING <P:2i32> {P:scale=1e-7} [23500000 488500000, 23510000 488510000]"));
        assertArrayEquals(new double[] {2.351, 48.851}, quantized.getDataPoints().getPosition(1).toArrayDouble(), 1E-12);

        final Point color = assertInstanceOf(Point.class, codec.decode("G_POINT <P:2, C:4u8> {C:normalized=true} [0 0] [255 0 51 255]"));
        assertArrayEquals(new double[] {1, 0, 0.2, 1}, color.getAttribute("C").toArrayDouble(), 1E-12);

        final Sphere sphere = assertInstanceOf(Sphere.class, codec.decode("G_SPHERE <P:3, RADIUS:1> [0 0 0] [10]"));
        assertEquals(10, sphere.getRadius());
        final Cylinder cone = assertInstanceOf(Cylinder.class, codec.decode("G_CYLINDER <P:3, RADIUS:1> [0 0 0, 0 0 10] [2, 0]"));
        assertEquals(2, cone.getRadiusBottom());
        assertEquals(0, cone.getRadiusTop());

        final MeshPrimitive mesh = assertInstanceOf(MeshPrimitive.class, codec.decode("G_LINES <P:2 ; INDEX:1u32> [0 0, 1 0, 1 1] [0, 1, 1, 2]"));
        assertArrayEquals(new double[] {0, 1, 1, 2}, mesh.getIndex().toArrayDouble());

        final GeometryCollection<?> collection = assertInstanceOf(GeometryCollection.class, codec.decode("G_COLLECTION CURVE (G_LINESTRING [0 0, 1 1])"));
        assertEquals(GeometryType.CURVE, collection.getElementType());
        assertInstanceOf(Empty.class, codec.decode("G_LINESTRING <P:3> EMPTY"));
        assertEquals(2, codec.decodeAll("G_POINT [1 2] G_POINT [3 4]").size());
    }

    /**
     * Tests the conversions which do not give back the same text.
     */
    @Test
    public void testDecodeEncode() {
        assertGeometry("G_COLLECTION (G_POINT {P:crs='EPSG:4326'} [4 6])", "G_COLLECTION <P:2> {P:crs='EPSG:4326'} (G_POINT [4 6])");
        assertGeometry("G_POLYGON ([0 0, 1 0, 1 1, 0 0])", "G_POLYGON <P:2 ; ID:1i64> ([0 0, 1 0, 1 1, 0 0]) [42]");
        assertGeometry("G_COLLECTION POINT <P:2, T:1i64> [2.3 48.8, 2.4 48.9] [10, 20]", "G_COLLECTION POINT <P/2, T:1i64> [2.3, 2.4] [48.8, 48.9] [10, 20]");
        assertGeometry("G_POINT <P:2, OK:1u8> [1 2] [1]", "G_POINT <P:2, OK:1b> [1 2] [T]");
        assertGeometry("G_LINESTRING <P:2, ID:1i64> [0 0, 1 1] [9007199254740993, 9007199254740993]",
                       "G_LINESTRING <P:2, ID:1i64> [0 0, 1 1] [9007199254740993]");
        assertGeometry("G_LINESTRING <P:2, ID:1u32> [0 0, 1 1] [4294967295, 4294967295]",
                       "G_LINESTRING <P:2, ID:1u32> [0 0, 1 1] [4294967295]");
        assertGeometry("G_GEOMETRY EMPTY", "G_LINESTRING EMPTY");
        assertGeometry("G_SOLID (G_TIN <P:3> (([0 0 0, 0 1 0, 1 0 0, 0 0 0])))", "G_SOLID <P:3> (G_TIN (([0 0 0, 0 1 0, 1 0 0, 0 0 0])))");
    }

    /**
     * Tests that the conversion rejects the geometries it cannot represent.
     */
    @Test
    public void testDecodeErrors() {
        for (final String text : new String[] {
            "G_SPIRAL <P:2 ; FRAME:2, CURVATURE:2> [0 0] [1 0] [0 0, 10 0.02]",
            "G_POINT [1 2, 3 4]",
            "G_CIRCULARSTRING [0 0, 1 1]",
            "G_COLLECTION POLYGON (G_POINT [1 2])",
            "G_TRIANGLE ([0 0, 0 1, 1 1, 0 0], [0 0, 0 1, 1 1, 0 0])",
            "G_POLYGON [0 0, 1 0, 1 1, 0 0]",
            "G_POINT <P:2, ID:1u64> [1 2] [5]",
            "G_LINES [0 0, 1 0, 1 1]",
            "G_LINES <P:2 ; INDEX:1u32> [0 0, 1 0] [0, 2]",
            "G_RAY [0 0]",
            "G_PLANE <P:3 ; NORMAL:3, UAXIS:3, SIZE:2> [0 0 0] [0 1 0] [1 0 0] [10 10]",
            "G_POINT [1 2] G_POINT [3 4]",
            "G_POINT POINT [1 2]",
        }) {
            assertThrows(IllegalArgumentException.class, () -> codec.decode(text), text);
        }
    }
}
