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
package org.apache.sis.geometries.mesh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.internal.shared.Vertex;
import org.apache.sis.geometries.surface.PolyhedralSurface;
import org.apache.sis.geometries.surface.TIN;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests for MeshGeometry visitor.
 *
 * @author Johann Sorel (Geomatys)
 */
public class PrimitiveVisitorTest {

    private static final CoordinateReferenceSystem CRS3D = Geometries.getUndefinedCRS(3);

    /**
     * Test visiting Points.
     */
    @Test
    public void testPoints() {

        final MeshPrimitive.Points geometry = new MeshPrimitive.Points();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5));

        final List<String> expected = Arrays.asList(
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]"
        );

        visit(geometry, expected);

        //test geometry collection
        assertEquals(2, geometry.getNumGeometries());
        assertEquals(Vector.of(0.0, 1.0, 2.0), geometry.getGeometryN(0).getPosition());
        assertEquals(Vector.of(3.0, 4.0, 5.0), geometry.getGeometryN(1).getPosition());
    }

    /**
     * Test visiting indexed Points.
     */
    @Test
    public void testIndexedPoints() {

        final MeshPrimitive.Points geometry = new MeshPrimitive.Points();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5));
        geometry.setIndex(NDArrays.ofUnsigned(1, 0, 1, 0));

        final List<String> expected = Arrays.asList(
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:0 POSITION[0.0, 1.0, 2.0]"
        );

        visit(geometry, expected);

        //test geometry collection
        assertEquals(3, geometry.getNumGeometries());
        assertEquals(Vector.of(0.0, 1.0, 2.0), geometry.getGeometryN(0).getPosition());
        assertEquals(Vector.of(3.0, 4.0, 5.0), geometry.getGeometryN(1).getPosition());
        assertEquals(Vector.of(0.0, 1.0, 2.0), geometry.getGeometryN(2).getPosition());
    }

    /**
     * Test visiting Lines.
     */
    @Test
    public void testLines() {

        final MeshPrimitive.Lines geometry = new MeshPrimitive.Lines();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));

        final List<String> expected = Arrays.asList(
                "LINESTRING Z (0 1 2, 3 4 5)",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "LINESTRING Z (6 7 8, 9 10 11)",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "V:3 POSITION[9.0, 10.0, 11.0]"
        );

        visit(geometry, expected);

        //test geometry collection
        assertEquals(2, geometry.getNumGeometries());
        assertEquals("LINESTRING Z (0 1 2, 3 4 5)", geometry.getGeometryN(0).asText());
        assertEquals("LINESTRING Z (6 7 8, 9 10 11)", geometry.getGeometryN(1).asText());
    }

    /**
     * Test visiting indexed Lines.
     */
    @Test
    public void testIndexedLines() {

        final MeshPrimitive.Lines geometry = new MeshPrimitive.Lines();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));
        geometry.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 3, 1, 3));

        final List<String> expected = Arrays.asList(
                "LINESTRING Z (0 1 2, 3 4 5)",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "LINESTRING Z (6 7 8, 9 10 11)",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "V:3 POSITION[9.0, 10.0, 11.0]",
                "LINESTRING Z (3 4 5, 9 10 11)",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:3 POSITION[9.0, 10.0, 11.0]"
        );

        visit(geometry, expected);

        //test geometry collection
        assertEquals(3, geometry.getNumGeometries());
        assertEquals("LINESTRING Z (0 1 2, 3 4 5)", geometry.getGeometryN(0).asText());
        assertEquals("LINESTRING Z (6 7 8, 9 10 11)", geometry.getGeometryN(1).asText());
        assertEquals("LINESTRING Z (3 4 5, 9 10 11)", geometry.getGeometryN(2).asText());
    }

    /**
     * Test visiting Line strip.
     */
    @Test
    public void testLineStrip() {

        final MeshPrimitive.LineStrip geometry = new MeshPrimitive.LineStrip();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));

        final List<String> expected = Arrays.asList(
                "LINESTRING Z (0 1 2, 3 4 5)",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "LINESTRING Z (3 4 5, 6 7 8)",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "LINESTRING Z (6 7 8, 9 10 11)",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "V:3 POSITION[9.0, 10.0, 11.0]"
        );
        visit(geometry, expected);

        //test geometry as LineString
        assertTrue(geometry instanceof LineString);
        assertEquals("LINESTRING Z (0 1 2, 3 4 5, 6 7 8, 9 10 11)", geometry.asText());
    }

    /**
     * Test visiting indexed Line strip.
     */
    @Test
    public void testIndexedLineStrip() {

        final MeshPrimitive.LineStrip geometry = new MeshPrimitive.LineStrip();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));
        geometry.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 3, 0, 2));

        final List<String> expected = Arrays.asList(
                "LINESTRING Z (0 1 2, 3 4 5)",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "LINESTRING Z (3 4 5, 6 7 8)",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "LINESTRING Z (6 7 8, 9 10 11)",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "V:3 POSITION[9.0, 10.0, 11.0]",
                "LINESTRING Z (9 10 11, 0 1 2)",
                "V:3 POSITION[9.0, 10.0, 11.0]",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "LINESTRING Z (0 1 2, 6 7 8)",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:2 POSITION[6.0, 7.0, 8.0]"
        );
        visit(geometry, expected);

        //test geometry as LineString
        assertTrue(geometry instanceof LineString);
        assertEquals("LINESTRING Z (0 1 2, 3 4 5, 6 7 8, 9 10 11, 0 1 2, 6 7 8)", geometry.asText());
    }

    /**
     * Test visiting Triangles.
     */
    @Test
    public void testTriangles() {

        final MeshPrimitive.Triangles geometry = new MeshPrimitive.Triangles();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11,
                12,13,14,
                15,16,17));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 1 2, 3 4 5, 6 7 8, 0 1 2))",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "TRIANGLE Z ((9 10 11, 12 13 14, 15 16 17, 9 10 11))",
                "V:3 POSITION[9.0, 10.0, 11.0]",
                "V:4 POSITION[12.0, 13.0, 14.0]",
                "V:5 POSITION[15.0, 16.0, 17.0]"
        );

        visit(geometry, expected);

        //test geometry as TIN
        assertTrue(geometry instanceof TIN);
        assertEquals(2, geometry.getNumPatches());
        assertEquals("TRIANGLE Z ((0 1 2, 3 4 5, 6 7 8, 0 1 2))", geometry.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((9 10 11, 12 13 14, 15 16 17, 9 10 11))", geometry.getPatchN(1).asText());
    }

    /**
     * Test visiting indexed Triangles.
     */
    @Test
    public void testIndexedTriangles() {

        final MeshPrimitive.Triangles geometry = new MeshPrimitive.Triangles();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));
        geometry.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 2, 3, 1));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 1 2, 3 4 5, 6 7 8, 0 1 2))",
                "V:0 POSITION[0.0, 1.0, 2.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "TRIANGLE Z ((6 7 8, 9 10 11, 3 4 5, 6 7 8))",
                "V:2 POSITION[6.0, 7.0, 8.0]",
                "V:3 POSITION[9.0, 10.0, 11.0]",
                "V:1 POSITION[3.0, 4.0, 5.0]"
        );

        visit(geometry, expected);

        //test geometry as TIN
        assertTrue(geometry instanceof TIN);
        assertEquals(2, geometry.getNumPatches());
        assertEquals("TRIANGLE Z ((0 1 2, 3 4 5, 6 7 8, 0 1 2))", geometry.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((6 7 8, 9 10 11, 3 4 5, 6 7 8))", geometry.getPatchN(1).asText());
    }

    /**
     * Test visiting Triangle Fan.
     * Triangles index is clockwise.
     *
     *   1  2
     *   +--+
     *   | /|
     *   |/ |
     * 0 +--+ 3
     *   |\ |
     *   | \|
     *   +--+
     *   5  4
     */
    @Test
    public void testTriangleFan() {

        final MeshPrimitive.TriangleFan geometry = new MeshPrimitive.TriangleFan();
        geometry.setPositions(NDArrays.of(CRS3D,
                0, 0,0,
                0, 1,0,
                1, 1,0,
                1, 0,0,
                1,-1,0,
                0,-1,0));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 0 0, 0 1 0, 1 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:1 POSITION[0.0, 1.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 1 0, 1 0 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "V:3 POSITION[1.0, 0.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 0 0, 1 -1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:3 POSITION[1.0, 0.0, 0.0]",
                "V:4 POSITION[1.0, -1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 -1 0, 0 -1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:4 POSITION[1.0, -1.0, 0.0]",
                "V:5 POSITION[0.0, -1.0, 0.0]"
        );

        visit(geometry, expected);

        //test geometry as TIN
        assertTrue(geometry instanceof TIN);
        assertEquals(4, geometry.getNumPatches());
        assertEquals("TRIANGLE Z ((0 0 0, 0 1 0, 1 1 0, 0 0 0))", geometry.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 1 1 0, 1 0 0, 0 0 0))", geometry.getPatchN(1).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 1 0 0, 1 -1 0, 0 0 0))", geometry.getPatchN(2).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 1 -1 0, 0 -1 0, 0 0 0))", geometry.getPatchN(3).asText());
    }

    /**
     * Test visiting Triangle Fan.
     * Triangles index is clockwise.
     *
     *   1  2
     *   +--+
     *   | /|
     *   |/ |
     * 0 +--+ 3
     *   |\ |
     *   | \|
     *   +--+
     *   5  4
     */
    @Test
    public void testIndexedTriangleFan() {

        final MeshPrimitive.TriangleFan geometry = new MeshPrimitive.TriangleFan();
        geometry.setPositions(NDArrays.of(CRS3D,
                0, 0,0,
                0, 1,0,
                1, 1,0,
                1, 0,0,
                1,-1,0,
                0,-1,0));
        geometry.setIndex(NDArrays.ofUnsigned(1,
                0, 1, 2, 3, 4, 5, 2));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 0 0, 0 1 0, 1 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:1 POSITION[0.0, 1.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 1 0, 1 0 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "V:3 POSITION[1.0, 0.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 0 0, 1 -1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:3 POSITION[1.0, 0.0, 0.0]",
                "V:4 POSITION[1.0, -1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 -1 0, 0 -1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:4 POSITION[1.0, -1.0, 0.0]",
                "V:5 POSITION[0.0, -1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 0 -1 0, 1 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:5 POSITION[0.0, -1.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]"
        );

        visit(geometry, expected);

        //test geometry as TIN
        assertTrue(geometry instanceof TIN);
        assertEquals(5, geometry.getNumPatches());
        assertEquals("TRIANGLE Z ((0 0 0, 0 1 0, 1 1 0, 0 0 0))", geometry.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 1 1 0, 1 0 0, 0 0 0))", geometry.getPatchN(1).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 1 0 0, 1 -1 0, 0 0 0))", geometry.getPatchN(2).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 1 -1 0, 0 -1 0, 0 0 0))", geometry.getPatchN(3).asText());
        assertEquals("TRIANGLE Z ((0 0 0, 0 -1 0, 1 1 0, 0 0 0))", geometry.getPatchN(4).asText());
    }

    /**
     * Test visiting Triangle Strip.
     * Triangles index is clockwise.
     *
     *   1  3  5  7
     *   +--+--+--+
     *   |\ |\ |\ |
     *   | \| \| \|
     *   +--+--+--+
     *   0  2  4  6
     */
    @Test
    public void testTriangleStrip() {

        final MeshPrimitive.TriangleStrip geometry = new MeshPrimitive.TriangleStrip();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,0,0,
                0,1,0,
                1,0,0,
                1,1,0,
                2,0,0,
                2,1,0,
                3,0,0,
                3,1,0));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 0 0, 0 1 0, 1 0 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:1 POSITION[0.0, 1.0, 0.0]",
                "V:2 POSITION[1.0, 0.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 0 1 0, 1 1 0, 1 0 0))",
                "V:2 POSITION[1.0, 0.0, 0.0]",
                "V:1 POSITION[0.0, 1.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 1 1 0, 2 0 0, 1 0 0))",
                "V:2 POSITION[1.0, 0.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "TRIANGLE Z ((2 0 0, 1 1 0, 2 1 0, 2 0 0))",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "TRIANGLE Z ((2 0 0, 2 1 0, 3 0 0, 2 0 0))",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "V:6 POSITION[3.0, 0.0, 0.0]",
                "TRIANGLE Z ((3 0 0, 2 1 0, 3 1 0, 3 0 0))",
                "V:6 POSITION[3.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "V:7 POSITION[3.0, 1.0, 0.0]"
        );

        visit(geometry, expected);

        //test geometry as TIN
        assertTrue(geometry instanceof TIN);
        assertEquals(6, geometry.getNumPatches());
        assertEquals("TRIANGLE Z ((0 0 0, 0 1 0, 1 0 0, 0 0 0))", geometry.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((1 0 0, 0 1 0, 1 1 0, 1 0 0))", geometry.getPatchN(1).asText());
        assertEquals("TRIANGLE Z ((1 0 0, 1 1 0, 2 0 0, 1 0 0))", geometry.getPatchN(2).asText());
        assertEquals("TRIANGLE Z ((2 0 0, 1 1 0, 2 1 0, 2 0 0))", geometry.getPatchN(3).asText());
        assertEquals("TRIANGLE Z ((2 0 0, 2 1 0, 3 0 0, 2 0 0))", geometry.getPatchN(4).asText());
        assertEquals("TRIANGLE Z ((3 0 0, 2 1 0, 3 1 0, 3 0 0))", geometry.getPatchN(5).asText());
    }

    /**
     * Test visiting Triangle Strip.
     * Triangles index is clockwise.
     *
     *   1  3  5
     *   +--+--+
     *   |\ |\ |\
     *   | \| \| \
     *   +--+--+--+
     *   0  2  4  6
     */
    @Test
    public void testIndexedTriangleStrip() {

        final MeshPrimitive.TriangleStrip geometry = new MeshPrimitive.TriangleStrip();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,0,0,
                0,1,0,
                1,0,0,
                1,1,0,
                2,0,0,
                2,1,0,
                3,0,0,
                3,1,0));
        geometry.setIndex(NDArrays.ofUnsigned(1,
                0, 1, 2, 3, 4, 5, 6, 3));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 0 0, 0 1 0, 1 0 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:1 POSITION[0.0, 1.0, 0.0]",
                "V:2 POSITION[1.0, 0.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 0 1 0, 1 1 0, 1 0 0))",
                "V:2 POSITION[1.0, 0.0, 0.0]",
                "V:1 POSITION[0.0, 1.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 1 1 0, 2 0 0, 1 0 0))",
                "V:2 POSITION[1.0, 0.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "TRIANGLE Z ((2 0 0, 1 1 0, 2 1 0, 2 0 0))",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "TRIANGLE Z ((2 0 0, 2 1 0, 3 0 0, 2 0 0))",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "V:6 POSITION[3.0, 0.0, 0.0]",
                "TRIANGLE Z ((3 0 0, 2 1 0, 1 1 0, 3 0 0))",
                "V:6 POSITION[3.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "V:3 POSITION[1.0, 1.0, 0.0]"
        );

        visit(geometry, expected);

        //test geometry as TIN
        assertTrue(geometry instanceof TIN);
        assertEquals(6, geometry.getNumPatches());
        assertEquals("TRIANGLE Z ((0 0 0, 0 1 0, 1 0 0, 0 0 0))", geometry.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((1 0 0, 0 1 0, 1 1 0, 1 0 0))", geometry.getPatchN(1).asText());
        assertEquals("TRIANGLE Z ((1 0 0, 1 1 0, 2 0 0, 1 0 0))", geometry.getPatchN(2).asText());
        assertEquals("TRIANGLE Z ((2 0 0, 1 1 0, 2 1 0, 2 0 0))", geometry.getPatchN(3).asText());
        assertEquals("TRIANGLE Z ((2 0 0, 2 1 0, 3 0 0, 2 0 0))", geometry.getPatchN(4).asText());
        assertEquals("TRIANGLE Z ((3 0 0, 2 1 0, 1 1 0, 3 0 0))", geometry.getPatchN(5).asText());
    }

    /**
     * Test visiting Quads: each quadrilateral is visited as two triangles.
     *
     *   3  2  7  6
     *   +--+  +--+
     *   | /|  | /|
     *   |/ |  |/ |
     *   +--+  +--+
     *   0  1  4  5
     */
    @Test
    public void testQuads() {

        final MeshPrimitive.Quads geometry = new MeshPrimitive.Quads();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,0,0,
                1,0,0,
                1,1,0,
                0,1,0,
                1,0,0,
                2,0,0,
                2,1,0,
                1,1,0));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 0 0, 1 0 0, 1 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:1 POSITION[1.0, 0.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 1 0, 0 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "V:3 POSITION[0.0, 1.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 2 0 0, 2 1 0, 1 0 0))",
                "V:4 POSITION[1.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 0.0, 0.0]",
                "V:6 POSITION[2.0, 1.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 2 1 0, 1 1 0, 1 0 0))",
                "V:4 POSITION[1.0, 0.0, 0.0]",
                "V:6 POSITION[2.0, 1.0, 0.0]",
                "V:7 POSITION[1.0, 1.0, 0.0]"
        );

        visit(geometry, expected);

        //test geometry as polyhedral surface
        assertTrue(geometry instanceof PolyhedralSurface);
        assertEquals(2, geometry.getNumPatches());
        assertEquals("POLYGON Z ((0 0 0, 1 0 0, 1 1 0, 0 1 0, 0 0 0))", geometry.getPatchN(0).asText());
        assertEquals("POLYGON Z ((1 0 0, 2 0 0, 2 1 0, 1 1 0, 1 0 0))", geometry.getPatchN(1).asText());
    }

    /**
     * Test visiting indexed Quads sharing an edge.
     *
     *   3  2  5
     *   +--+--+
     *   | /| /|
     *   |/ |/ |
     *   +--+--+
     *   0  1  4
     */
    @Test
    public void testIndexedQuads() {

        final MeshPrimitive.Quads geometry = new MeshPrimitive.Quads();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,0,0,
                1,0,0,
                1,1,0,
                0,1,0,
                2,0,0,
                2,1,0));
        geometry.setIndex(NDArrays.ofUnsigned(1,
                0, 1, 2, 3,
                1, 4, 5, 2));

        final List<String> expected = Arrays.asList(
                "TRIANGLE Z ((0 0 0, 1 0 0, 1 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:1 POSITION[1.0, 0.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "TRIANGLE Z ((0 0 0, 1 1 0, 0 1 0, 0 0 0))",
                "V:0 POSITION[0.0, 0.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]",
                "V:3 POSITION[0.0, 1.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 2 0 0, 2 1 0, 1 0 0))",
                "V:1 POSITION[1.0, 0.0, 0.0]",
                "V:4 POSITION[2.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "TRIANGLE Z ((1 0 0, 2 1 0, 1 1 0, 1 0 0))",
                "V:1 POSITION[1.0, 0.0, 0.0]",
                "V:5 POSITION[2.0, 1.0, 0.0]",
                "V:2 POSITION[1.0, 1.0, 0.0]"
        );

        visit(geometry, expected);

        assertEquals(2, geometry.getNumPatches());
        assertEquals("POLYGON Z ((0 0 0, 1 0 0, 1 1 0, 0 1 0, 0 0 0))", geometry.getPatchN(0).asText());
        assertEquals("POLYGON Z ((1 0 0, 2 0 0, 2 1 0, 1 1 0, 1 0 0))", geometry.getPatchN(1).asText());
    }

    private void visit(MeshPrimitive geometry, List<String> exp) {
        final List<String> expected = new ArrayList<>(exp);

        final MeshPrimitiveVisitor visitor = new MeshPrimitiveVisitor(geometry) {
            @Override
            protected void visit(Triangle candidate) {
                assertEquals(expected.remove(0), candidate.toString());
                super.visit(candidate);
            }

            @Override
            protected void visit(LineString candidate) {
                assertEquals(expected.remove(0), candidate.toString());
                super.visit(candidate);
            }

            @Override
            protected void visit(Point candidate) {
                assertEquals(expected.remove(0), candidate.toString());
                super.visit(candidate);
            }

            @Override
            protected void visit(Vertex vertex) {
                assertEquals(expected.remove(0), vertex.toString());
            }
        };
        visitor.visit();

        assertEquals(0, expected.size());
    }

}
