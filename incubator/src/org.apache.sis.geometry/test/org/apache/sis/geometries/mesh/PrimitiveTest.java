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

import java.util.Arrays;
import java.util.List;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.maths.NDArrays;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.apache.sis.geometries.GeometryTest;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public class PrimitiveTest extends GeometryTest {
    /**
     * Test remove duplicate method.
     * In this test vertex 0 and 3 are duplicates.
     */
    @Test
    public void testRemoveDuplicatesByPosition() {

        final MeshPrimitive primitive = new MeshPrimitive.TriangleStrip();
        primitive.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3),
                0,0,0, // <- duplicate
                0,1,0,
                1,0,0,
                0,0,0, // <- duplicate
                2,0,0));
        primitive.setNormals(NDArrays.of(3,
                1,0,0, // <- duplicate
                2,0,0,
                3,0,0,
                4,1,1, // <- duplicate, will not be preserved
                5,0,0));
        primitive.setIndex(NDArrays.ofUnsigned(1,
                0, 1, 2, 3,4));

        primitive.removeDuplicatesByPosition();

        final int[] positions = primitive.getPositions().toArrayInt();
        final int[] normals = primitive.getNormals().toArrayInt();
        final int[] index = primitive.getIndex().toArrayInt();

        assertArrayEquals(new int[]{0,1,2,0,3}, index);
        assertArrayEquals(new int[]{0,0,0, 0,1,0, 1,0,0, 2,0,0}, positions);
        assertArrayEquals(new int[]{1,0,0, 2,0,0, 3,0,0, 5,0,0}, normals);

    }

    /**
     * Test concatenating triangles.
     */
    @Test
    public void testConcatenateTriangles() {

        final MeshPrimitive ts0 = new MeshPrimitive.Triangles();
        ts0.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2}));
        ts0.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0,
            -1,-1,-1, //an unused position, must be added anyway, not the algo problem at this point
            -1,-1,-1 //an unused position, must be added anyway, not the algo problem at this point
        }));

        final MeshPrimitive ts1 = new MeshPrimitive.Triangles();
        ts1.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2}));
        ts1.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0,
            -1,-1,-1 //an unused position, must be added anyway, not the algo problem at this point
        }));

        final MeshPrimitive ts2 = new MeshPrimitive.Triangles();
        ts2.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2}));
        ts2.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0,
            -1,-1,-1 //an unused position, must be added anyway, not the algo problem at this point
        }));

        final MeshPrimitive ts = Geometries.concatenate(Arrays.asList(ts0, ts1, ts2));

        assertArrayEquals(new int[]{
            0,1,2, // +2 unused positions
            5,6,7, // +1 unused position
            9,10,11
        }, ts.getIndex().toArrayInt());

        ts.validate();
    }

    /**
     * Test concatenating triangle strips.
     * Strips must be joined by a degenerated triangle.
     */
    @Test
    public void testConcatenateTriangleStrip() {

        final MeshPrimitive ts0 = new MeshPrimitive.TriangleStrip();
        ts0.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2,3}));
        ts0.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0,
            5,6,0
        }));

        final MeshPrimitive ts1 = new MeshPrimitive.TriangleStrip();
        ts1.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2,3}));
        ts1.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0,
            5,6,0
        }));

        final MeshPrimitive ts2 = new MeshPrimitive.TriangleStrip();
        ts2.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2,3}));
        ts2.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0,
            5,6,0
        }));

        final MeshPrimitive ts = Geometries.concatenate(Arrays.asList(ts0, ts1, ts2));

        assertArrayEquals(new int[]{
            0,1,2,3,
            3,4, //linking degenerated triangle
            4,5,6,7,
            7,8, //linking degenerated triangle
            8,9,10,11
        }, ts.getIndex().toArrayInt());

        ts.validate();
    }

    /**
     * Test concatenating triangle strips.
     * strips reuse the same vertices in this test
     * Strips must be joined by a degenerated triangle.
     */
    @Test
    public void testConcatenateTriangleStrip2() {

        final MeshPrimitive ts0 = new MeshPrimitive.TriangleStrip();
        ts0.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2,1}));
        ts0.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0
        }));

        final MeshPrimitive ts1 = new MeshPrimitive.TriangleStrip();
        ts1.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,0,0}));
        ts1.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0
        }));

        final MeshPrimitive ts2 = new MeshPrimitive.TriangleStrip();
        ts2.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,1,2}));
        ts2.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            2,3,0,
            4,5,0
        }));

        final MeshPrimitive ts = Geometries.concatenate(Arrays.asList(ts0, ts1, ts2));

        assertArrayEquals(new int[]{
            0,1,2,1,
            1,3, //linking degenerated triangle
            3,4,3,3,
            3,5, //linking degenerated triangle
            5,6,6,7
        }, ts.getIndex().toArrayInt());

        ts.validate();
    }

    /**
     * Test splitting triangles.
     */
    @Test
    public void testSplitTriangles() {

        final MeshPrimitive ts0 = new MeshPrimitive.Triangles();
        ts0.setIndex(NDArrays.ofUnsigned(1, new int[]{0,2,3, 3,0,2}));
        ts0.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,1,0,
            -1,-1,-1, //an unused position, must be added anyway, not the algo problem at this point
            2,3,0,
            4,5,0,
            -1,-1,-1 //an unused position, must be added anyway, not the algo problem at this point
        }));

        final List<MeshPrimitive> primitives = Geometries.split(ts0, 3);
        assertEquals(2, primitives.size());
        final MeshPrimitive p0 = primitives.get(0);
        final MeshPrimitive p1 = primitives.get(1);

        assertEquals(1, p0.getDataPointsType().getAttributeNames().size());
        assertEquals(1, p1.getDataPointsType().getAttributeNames().size());
        assertEquals(MeshPrimitive.Type.TRIANGLES, p0.getType());
        assertEquals(MeshPrimitive.Type.TRIANGLES, p1.getType());

        assertArrayEquals(new int[]{0,1,2}, p0.getIndex().toArrayInt());
        assertArrayEquals(new int[]{0,1,2}, p1.getIndex().toArrayInt());
        assertArrayEquals(new int[]{0,1,0, 2,3,0, 4,5,0}, p0.getPositions().toArrayInt());
        assertArrayEquals(new int[]{4,5,0, 0,1,0, 2,3,0}, p1.getPositions().toArrayInt());
    }

    /**
     * Test concatenating quadrilaterals.
     */
    @Test
    public void testConcatenateQuads() {

        final MeshPrimitive q0 = new MeshPrimitive.Quads();
        q0.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2,3}));
        q0.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,0,0,
            1,0,0,
            1,1,0,
            0,1,0
        }));

        final MeshPrimitive q1 = new MeshPrimitive.Quads();
        q1.setIndex(NDArrays.ofUnsigned(1, new int[]{3,2,1,0}));
        q1.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,0,1,
            1,0,1,
            1,1,1,
            0,1,1
        }));

        final MeshPrimitive qs = Geometries.concatenate(Arrays.asList(q0, q1));

        assertEquals(MeshPrimitive.Type.QUADS, qs.getType());
        assertArrayEquals(new int[]{
            0,1,2,3,
            7,6,5,4
        }, qs.getIndex().toArrayInt());

        qs.validate();
    }

    /**
     * Test splitting quadrilaterals.
     */
    @Test
    public void testSplitQuads() {

        final MeshPrimitive q0 = new MeshPrimitive.Quads();
        q0.setIndex(NDArrays.ofUnsigned(1, new int[]{0,1,2,3, 0,3,2,1}));
        q0.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), new float[]{
            0,0,0,
            1,0,0,
            1,1,0,
            0,1,0
        }));

        final List<MeshPrimitive> primitives = Geometries.split(q0, 4);
        assertEquals(2, primitives.size());
        final MeshPrimitive p0 = primitives.get(0);
        final MeshPrimitive p1 = primitives.get(1);

        assertEquals(MeshPrimitive.Type.QUADS, p0.getType());
        assertEquals(MeshPrimitive.Type.QUADS, p1.getType());
        assertArrayEquals(new int[]{0,1,2,3}, p0.getIndex().toArrayInt());
        assertArrayEquals(new int[]{0,1,2,3}, p1.getIndex().toArrayInt());
        assertArrayEquals(new int[]{0,0,0, 1,0,0, 1,1,0, 0,1,0}, p0.getPositions().toArrayInt());
        assertArrayEquals(new int[]{0,0,0, 0,1,0, 1,1,0, 1,0,0}, p1.getPositions().toArrayInt());
    }

    /**
     * Tests {@link MeshPrimitive#validate()} on quadrilaterals: the index length must be a multiple of 4.
     */
    @Test
    public void testValidateQuads() {
        final MeshPrimitive quads = new MeshPrimitive.Quads();
        quads.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), 0,0,0,  1,0,0,  1,1,0,  0,1,0));
        quads.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 3));
        quads.validate();
        quads.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 3, 0, 2));
        assertThrows(IllegalArgumentException.class, quads::validate);
    }

    /**
     * Tests {@link MeshPrimitive#computeFaceNormals()} on a quadrilateral in the plane <var>z</var> = 1,
     * counterclockwise seen from above.
     */
    @Test
    public void testComputeFaceNormalsQuads() {
        final MeshPrimitive quads = new MeshPrimitive.Quads();
        quads.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), 0,0,1,  2,0,1,  2,1,1,  0,1,1));
        quads.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 3));
        quads.computeFaceNormals();
        assertArrayEquals(new float[] {0,0,1,  0,0,1,  0,0,1,  0,0,1}, quads.getNormals().toArrayFloat());
    }

    /**
     * Creates a unit square in the plane <var>z</var> = 0 made of two triangles,
     * with the normal (0 0 1) and the given texture coordinates.
     */
    private static MeshPrimitive square(final double... texCoords) {
        final MeshPrimitive primitive = new MeshPrimitive.Triangles();
        primitive.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), 0,0,0,  1,0,0,  1,1,0,  0,1,0));
        primitive.setNormals(NDArrays.of(3, 0,0,1,  0,0,1,  0,0,1,  0,0,1));
        primitive.setTexCoords(0, NDArrays.of(2, texCoords));
        primitive.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2,  0, 2, 3));
        return primitive;
    }

    /**
     * Tests {@link MeshPrimitive#computeTangents()}: the tangent follows the increasing <var>u</var> texture coordinate,
     * and the handedness is -1 when the texture is mirrored.
     */
    @Test
    public void testComputeTangents() {
        MeshPrimitive primitive = square(0,0,  1,0,  1,1,  0,1);
        primitive.computeTangents();
        assertArrayEquals(new float[] {1,0,0,1,  1,0,0,1,  1,0,0,1,  1,0,0,1}, primitive.getTangents().toArrayFloat(), 1E-6f);

        primitive = square(0,0,  -1,0,  -1,1,  0,1);
        primitive.computeTangents();
        assertArrayEquals(new float[] {-1,0,0,-1,  -1,0,0,-1,  -1,0,0,-1,  -1,0,0,-1}, primitive.getTangents().toArrayFloat(), 1E-6f);

        primitive = square(0,0,  0,1,  1,1,  1,0);
        primitive.computeTangents();
        assertArrayEquals(new float[] {0,1,0,-1,  0,1,0,-1,  0,1,0,-1,  0,1,0,-1}, primitive.getTangents().toArrayFloat(), 1E-6f);
    }

    /**
     * The tangents need texture coordinates.
     */
    @Test
    public void testComputeTangentsWithoutTexCoords() {
        final MeshPrimitive primitive = new MeshPrimitive.Triangles();
        primitive.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3), 0,0,0,  1,0,0,  1,1,0));
        primitive.setNormals(NDArrays.of(3, 0,0,1,  0,0,1,  0,0,1));
        assertThrows(IllegalStateException.class, primitive::computeTangents);
    }
}
