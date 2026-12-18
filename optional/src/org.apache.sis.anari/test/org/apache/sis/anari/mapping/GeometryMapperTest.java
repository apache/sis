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

import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.maths.NDArrays;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests the parts of {@link GeometryMapper} converting geometries to triangles.
 *
 * @author Johann Sorel
 */
public class GeometryMapperTest {

    /**
     * A polyline of n vertices in order is made of n-1 segments.
     */
    @Test
    public void testPolylineSegments() {
        assertArrayEquals(new int[]{0, 1, 1, 2, 2, 3}, GeometryMapper.polylineSegments(4));
        assertArrayEquals(new int[0], GeometryMapper.polylineSegments(1));
        assertArrayEquals(new int[0], GeometryMapper.polylineSegments(0));
    }

    /**
     * Each quadrilateral (v0, v1, v2, v3) becomes the triangles (v0, v1, v2) and (v0, v2, v3),
     * with or without index.
     */
    @Test
    public void testQuadTriangles() {
        final MeshPrimitive quads = new MeshPrimitive.Quads();
        quads.setPositions(NDArrays.of(Geometries.getUndefinedCRS(3),
                0,0,0,  1,0,0,  1,1,0,  0,1,0,
                2,0,0,  2,1,0,  3,0,0,  3,1,0));
        assertArrayEquals(new int[]{0,1,2, 0,2,3,  4,5,6, 4,6,7}, GeometryMapper.quadTriangles(quads));
        quads.setIndex(NDArrays.ofUnsigned(1, 0,1,2,3,  1,4,5,2));
        assertArrayEquals(new int[]{0,1,2, 0,2,3,  1,4,5, 1,5,2}, GeometryMapper.quadTriangles(quads));
    }

    /**
     * The colors of the source vertices are copied to the triangle vertices made from them.
     */
    @Test
    public void testColorsFollowVertices() {
        final Tessellation.Mesh mesh = Tessellation.points(new float[]{0, 0, 0, 5, 5, 5}, 1);
        final float[] colors = mesh.gather(new float[]{1, 0, 0, 0, 1, 0}, 3);
        assertEquals(12 * 3, colors.length);
        assertArrayEquals(new float[]{1, 0, 0}, java.util.Arrays.copyOfRange(colors, 0, 3));
        assertArrayEquals(new float[]{0, 1, 0}, java.util.Arrays.copyOfRange(colors, 33, 36));
    }
}
