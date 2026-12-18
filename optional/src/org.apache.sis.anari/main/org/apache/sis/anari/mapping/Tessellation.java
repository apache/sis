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

import java.util.Arrays;

/**
 * Triangle meshes replacing the geometries a device does not support : points, line segments,
 * spheres, cylinders and cones. Triangles are counter-clockwise seen from the outside.
 *
 * @author Johann Sorel
 */
public final class Tessellation {

    /**
     * A triangle mesh.
     *
     * @param positions vertex positions (x,y,z)
     * @param normals vertex normals (x,y,z), unit length
     * @param indices three vertex indices per triangle
     * @param sourceVertices for each vertex, the vertex of the source geometry it comes from,
     *        used to copy the per-vertex attributes like colors
     */
    public record Mesh(float[] positions, float[] normals, int[] indices, int[] sourceVertices) {

        /**
         * Copy a per-vertex attribute of the source geometry to the vertices of this mesh.
         *
         * @param values attribute values of the source vertices
         * @param dimension number of values per vertex
         * @return attribute values of the mesh vertices
         */
        public float[] gather(float[] values, int dimension) {
            final float[] result = new float[sourceVertices.length * dimension];
            for (int i = 0; i < sourceVertices.length; i++) {
                System.arraycopy(values, sourceVertices[i] * dimension, result, i * dimension, dimension);
            }
            return result;
        }
    }

    /** Octahedron vertex directions : +x, -x, +y, -y, +z, -z. */
    private static final float[][] AXES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Octahedron faces, counter-clockwise seen from the outside. */
    private static final int[] OCTAHEDRON = {0, 2, 4, 1, 4, 2, 0, 4, 3, 1, 3, 4, 0, 5, 2, 1, 2, 5, 0, 3, 5, 1, 5, 3};

    private Tessellation() {
    }

    /**
     * A small octahedron around each point, for point geometries.
     *
     * @param centers point positions (x,y,z)
     * @param radius distance of the octahedron vertices to their point
     */
    public static Mesh points(float[] centers, float radius) {
        final int count = centers.length / 3;
        final Builder b = new Builder(count * 6, count * 8);
        for (int p = 0; p < count; p++) {
            final int first = b.vertexCount;
            for (float[] axis : AXES) {
                b.vertex(centers[3 * p] + radius * axis[0], centers[3 * p + 1] + radius * axis[1], centers[3 * p + 2] + radius * axis[2],
                         axis[0], axis[1], axis[2], p);
            }
            for (int i = 0; i < OCTAHEDRON.length; i += 3) {
                b.triangle(first + OCTAHEDRON[i], first + OCTAHEDRON[i + 1], first + OCTAHEDRON[i + 2]);
            }
        }
        return b.build();
    }

    /**
     * An open tube around each line segment, for line and curve geometries. Segments of zero length are skipped.
     *
     * @param positions vertex positions (x,y,z)
     * @param segments two vertex indices per segment
     * @param radius tube radius
     * @param sides number of sides of each tube
     */
    public static Mesh tubes(float[] positions, int[] segments, float radius, int sides) {
        final Builder b = new Builder(segments.length * sides, segments.length * sides);
        for (int s = 0; s + 1 < segments.length; s += 2) {
            final int ia = segments[s], ib = segments[s + 1];
            final float[] a = point(positions, ia), c = point(positions, ib);
            final float[][] frame = frame(a, c);
            if (frame == null) continue;
            final int first = b.vertexCount;
            ring(b, a, frame, radius, sides, ia, null);
            ring(b, c, frame, radius, sides, ib, null);
            side(b, first, first + sides, sides);
        }
        return b.build();
    }

    /**
     * A latitude-longitude sphere, for analytic spheres.
     *
     * @param center sphere center (x,y,z)
     * @param radius sphere radius
     * @param slices number of meridians
     * @param stacks number of parallels intervals, from pole to pole
     */
    public static Mesh sphere(float[] center, float radius, int slices, int stacks) {
        final Builder b = new Builder((slices + 1) * (stacks + 1), 2 * slices * stacks);
        for (int i = 0; i <= stacks; i++) {
            final double phi = Math.PI * i / stacks;
            for (int j = 0; j <= slices; j++) {
                final double theta = 2 * Math.PI * j / slices;
                final float nx = (float) (Math.sin(phi) * Math.cos(theta));
                final float ny = (float) (Math.sin(phi) * Math.sin(theta));
                final float nz = (float) Math.cos(phi);
                b.vertex(center[0] + radius * nx, center[1] + radius * ny, center[2] + radius * nz, nx, ny, nz, 0);
            }
        }
        for (int i = 0; i < stacks; i++) {
            for (int j = 0; j < slices; j++) {
                final int p0 = i * (slices + 1) + j, p1 = p0 + 1, p2 = p0 + slices + 1, p3 = p2 + 1;
                //the triangles touching a pole would have no area
                if (i > 0) b.triangle(p0, p2, p1);
                if (i < stacks - 1) b.triangle(p1, p2, p3);
            }
        }
        return b.build();
    }

    /**
     * A closed truncated cone, for analytic cylinders and cones.
     *
     * @param bottom center of the bottom disk (x,y,z)
     * @param top center of the top disk (x,y,z)
     * @param radiusBottom radius of the bottom disk
     * @param radiusTop radius of the top disk
     * @param sides number of sides
     */
    public static Mesh frustum(float[] bottom, float[] top, float radiusBottom, float radiusTop, int sides) {
        final float[][] frame = frame(bottom, top);
        final Builder b = new Builder(4 * sides + 2, 4 * sides);
        if (frame == null) return b.build();
        final float[] axis = frame[2];
        final float length = distance(bottom, top);
        //side normals : perpendicular to the slanted side
        final float slope = (radiusBottom - radiusTop) / length;
        final int side = b.vertexCount;
        ring(b, bottom, frame, radiusBottom, sides, 0, slope);
        ring(b, top, frame, radiusTop, sides, 1, slope);
        side(b, side, side + sides, sides);
        //bottom cap facing -axis, top cap facing +axis
        for (int end = 0; end < 2; end++) {
            final float[] center = (end == 0) ? bottom : top;
            final float radius = (end == 0) ? radiusBottom : radiusTop;
            final float sign = (end == 0) ? -1 : 1;
            final int c = b.vertexCount;
            b.vertex(center[0], center[1], center[2], sign * axis[0], sign * axis[1], sign * axis[2], end);
            for (int k = 0; k < sides; k++) {
                final float[] dir = direction(frame, k, sides);
                b.vertex(center[0] + radius * dir[0], center[1] + radius * dir[1], center[2] + radius * dir[2],
                         sign * axis[0], sign * axis[1], sign * axis[2], end);
            }
            for (int k = 0; k < sides; k++) {
                final int k1 = (k + 1) % sides;
                if (end == 0) b.triangle(c, c + 1 + k1, c + 1 + k);
                else b.triangle(c, c + 1 + k, c + 1 + k1);
            }
        }
        return b.build();
    }

    // -- helpers ------------------------------------------------------------

    private static float[] point(float[] positions, int i) {
        return new float[]{positions[3 * i], positions[3 * i + 1], positions[3 * i + 2]};
    }

    private static float distance(float[] a, float[] b) {
        final double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Orthonormal frame (u, v, axis) of the axis from a to b, with u × v = axis.
     *
     * @return the frame, null if a and b are the same point
     */
    private static float[][] frame(float[] a, float[] b) {
        final float length = distance(a, b);
        if (!(length > 1e-12f)) return null;
        final float[] d = {(b[0] - a[0]) / length, (b[1] - a[1]) / length, (b[2] - a[2]) / length};
        final float[] h = Math.abs(d[0]) < 0.9f ? new float[]{1, 0, 0} : new float[]{0, 1, 0};
        final float[] u = normalize(cross(h, d));
        final float[] v = cross(d, u);
        return new float[][]{u, v, d};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float[] normalize(float[] a) {
        final float n = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return new float[]{a[0] / n, a[1] / n, a[2] / n};
    }

    /** Direction of the vertex k of a ring, counter-clockwise around the frame axis. */
    private static float[] direction(float[][] frame, int k, int sides) {
        final double angle = 2 * Math.PI * k / sides;
        final float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        final float[] u = frame[0], v = frame[1];
        return new float[]{cos * u[0] + sin * v[0], cos * u[1] + sin * v[1], cos * u[2] + sin * v[2]};
    }

    /**
     * Add the vertices of a ring around a point.
     *
     * @param slope radius decrease per unit of length along the axis for the normals of a cone, null for radial normals
     */
    private static void ring(Builder b, float[] center, float[][] frame, float radius, int sides, int source, Float slope) {
        final float[] axis = frame[2];
        for (int k = 0; k < sides; k++) {
            final float[] dir = direction(frame, k, sides);
            float[] normal = dir;
            if (slope != null) {
                normal = normalize(new float[]{dir[0] + slope * axis[0], dir[1] + slope * axis[1], dir[2] + slope * axis[2]});
            }
            b.vertex(center[0] + radius * dir[0], center[1] + radius * dir[1], center[2] + radius * dir[2],
                     normal[0], normal[1], normal[2], source);
        }
    }

    /** Add the triangles between two rings. */
    private static void side(Builder b, int ringA, int ringB, int sides) {
        for (int k = 0; k < sides; k++) {
            final int k1 = (k + 1) % sides;
            b.triangle(ringA + k, ringA + k1, ringB + k1);
            b.triangle(ringA + k, ringB + k1, ringB + k);
        }
    }

    /** Growing arrays of a mesh. */
    private static final class Builder {
        float[] positions, normals;
        int[] indices, sources;
        int vertexCount, indexCount;

        Builder(int vertices, int triangles) {
            positions = new float[Math.max(1, vertices) * 3];
            normals = new float[positions.length];
            sources = new int[Math.max(1, vertices)];
            indices = new int[Math.max(1, triangles) * 3];
        }

        void vertex(float x, float y, float z, float nx, float ny, float nz, int source) {
            if (vertexCount == sources.length) {
                positions = Arrays.copyOf(positions, positions.length * 2);
                normals = Arrays.copyOf(normals, normals.length * 2);
                sources = Arrays.copyOf(sources, sources.length * 2);
            }
            final int i = 3 * vertexCount;
            positions[i] = x; positions[i + 1] = y; positions[i + 2] = z;
            normals[i] = nx; normals[i + 1] = ny; normals[i + 2] = nz;
            sources[vertexCount++] = source;
        }

        void triangle(int a, int b, int c) {
            if (indexCount + 3 > indices.length) indices = Arrays.copyOf(indices, indices.length * 2);
            indices[indexCount++] = a;
            indices[indexCount++] = b;
            indices[indexCount++] = c;
        }

        Mesh build() {
            return new Mesh(Arrays.copyOf(positions, 3 * vertexCount), Arrays.copyOf(normals, 3 * vertexCount),
                    Arrays.copyOf(indices, indexCount), Arrays.copyOf(sources, vertexCount));
        }
    }
}
