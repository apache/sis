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

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link Tessellation}, the triangle meshes replacing the geometries a device does not support.
 *
 * @author Johann Sorel
 */
public class TessellationTest {

    private static float[] vertex(Tessellation.Mesh mesh, int i) {
        return new float[]{mesh.positions()[3 * i], mesh.positions()[3 * i + 1], mesh.positions()[3 * i + 2]};
    }

    private static float distance(float[] a, float[] b) {
        return (float) Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    /**
     * Check that every triangle faces away from the inside point of its part : the triangle normal
     * (counter-clockwise winding) and the direction from the inside to the triangle center agree.
     */
    private static void assertOutward(Tessellation.Mesh mesh, java.util.function.IntFunction<float[]> inside) {
        final int[] t = mesh.indices();
        assertEquals(0, t.length % 3);
        for (int i = 0; i < t.length; i += 3) {
            final float[] a = vertex(mesh, t[i]), b = vertex(mesh, t[i + 1]), c = vertex(mesh, t[i + 2]);
            final float[] u = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            final float[] v = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
            final float[] n = {u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]};
            final float[] center = {(a[0] + b[0] + c[0]) / 3, (a[1] + b[1] + c[1]) / 3, (a[2] + b[2] + c[2]) / 3};
            final float[] in = inside.apply(i / 3);
            final float dot = n[0] * (center[0] - in[0]) + n[1] * (center[1] - in[1]) + n[2] * (center[2] - in[2]);
            assertTrue(dot > 0, "triangle " + (i / 3) + " faces inward");
        }
        assertEquals(mesh.positions().length, mesh.normals().length);
        assertEquals(mesh.positions().length / 3, mesh.sourceVertices().length);
    }

    /**
     * Points : a small octahedron around each point.
     */
    @Test
    public void testPoints() {
        final float[] centers = {0, 0, 0, 10, 0, 0};
        final Tessellation.Mesh mesh = Tessellation.points(centers, 1);
        assertEquals(12, mesh.positions().length / 3);
        assertEquals(16, mesh.indices().length / 3);
        for (int i = 0; i < 12; i++) {
            final int source = mesh.sourceVertices()[i];
            assertEquals(i / 6, source);
            assertEquals(1, distance(vertex(mesh, i), new float[]{centers[3 * source], 0, 0}), 1e-5f);
        }
        assertOutward(mesh, t -> new float[]{t < 8 ? 0 : 10, 0, 0});
    }

    /**
     * Line segments : an open tube around each segment, zero-length segments are skipped.
     */
    @Test
    public void testTubes() {
        final float[] positions = {0, 0, 0, 0, 0, 2, 5, 5, 5};
        final Tessellation.Mesh mesh = Tessellation.tubes(positions, new int[]{0, 1, 2, 2}, 0.5f, 6);
        assertEquals(12, mesh.positions().length / 3);
        assertEquals(12, mesh.indices().length / 3);
        for (int i = 0; i < 12; i++) {
            final float[] p = vertex(mesh, i);
            assertEquals(0.5f, Math.hypot(p[0], p[1]), 1e-5f);
            assertEquals(mesh.sourceVertices()[i] == 0 ? 0 : 2, p[2], 1e-5f);
        }
        assertOutward(mesh, t -> {
            final int[] idx = mesh.indices();
            final float z = (vertex(mesh, idx[3 * t])[2] + vertex(mesh, idx[3 * t + 1])[2] + vertex(mesh, idx[3 * t + 2])[2]) / 3;
            return new float[]{0, 0, z};
        });
    }

    /**
     * Analytic sphere : a latitude-longitude mesh.
     */
    @Test
    public void testSphere() {
        final float[] center = {1, 2, 3};
        final Tessellation.Mesh mesh = Tessellation.sphere(center, 2, 16, 8);
        for (int i = 0; i < mesh.positions().length / 3; i++) {
            assertEquals(2, distance(vertex(mesh, i), center), 1e-4f);
        }
        assertTrue(mesh.indices().length / 3 >= 16 * 8);
        assertOutward(mesh, t -> center);
    }

    /**
     * Analytic cylinder or cone : the side and the two caps.
     */
    @Test
    public void testFrustum() {
        final Tessellation.Mesh mesh = Tessellation.frustum(new float[]{0, 0, 0}, new float[]{0, 0, 2}, 1, 0.5f, 8);
        assertEquals(4 * 8, mesh.indices().length / 3);
        for (int i = 0; i < mesh.positions().length / 3; i++) {
            final float[] p = vertex(mesh, i);
            final double r = Math.hypot(p[0], p[1]);
            if (p[2] == 0) assertTrue(Math.abs(r - 1) < 1e-5 || r < 1e-6, "bottom radius");
            else assertTrue(Math.abs(r - 0.5) < 1e-5 || r < 1e-6, "top radius");
        }
        assertOutward(mesh, t -> new float[]{0, 0, 1});
    }
}
