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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.internal.shared.ArrayDataPoints;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.NDArrays;


/**
 * One level of Catmull-Clark subdivision of a quadrilateral mesh.
 * Every point of the subdivided mesh is a weighted sum of vertices of the source mesh, its <cite>stencil</cite>.
 * The values of each attribute are interpolated with those weights by
 * {@link org.apache.sis.geometries.DataPoints#interpolateAttribute(String, int[], double[])}.
 *
 * <p>The stencils of an attribute are computed on the mesh where two vertices are the same vertex when
 * they have the same position and the same value of that attribute, whatever their index. Positions are
 * therefore smooth across duplicated vertices, while a seam of texture coordinates stays a boundary of
 * the texture coordinates, as with face-varying interpolation.</p>
 *
 * <p>The subdivided mesh contains the vertices of the source mesh, with their index unchanged,
 * then one vertex per edge in order of first use, then one vertex per quadrilateral.</p>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see "Catmull E., Clark J., Recursively generated B-spline surfaces on arbitrary topological meshes, Computer-Aided Design 10(6), 1978"
 */
final class CatmullClark {
    /**
     * The mesh to subdivide.
     */
    private final MeshPrimitive.Quads source;

    /**
     * Four indices of source vertices per quadrilateral.
     */
    private final int[] quads;

    /**
     * Number of vertices of the source mesh, used or not by the quadrilaterals.
     */
    private final int vertexCount;

    /**
     * Positions of the source vertices.
     */
    private final double[] positions;

    /**
     * The two source vertices of each edge of the source mesh, in order of first use.
     */
    private final int[] edges;

    /**
     * Index of the subdivided vertex of each edge, by {@linkplain #edgeKey(int, int) edge key}.
     */
    private final Map<Long, Integer> edgeVertices;

    /**
     * Prepares the subdivision of the given mesh.
     */
    CatmullClark(final MeshPrimitive.Quads source) {
        this.source = source;
        vertexCount = Math.toIntExact(source.getPositions().getLength());
        positions = source.getPositions().toArrayDouble();
        final Array index = source.getIndex();
        if (index != null) {
            quads = index.toArrayInt(0, source.getNumPatches() * 4);
        } else {
            quads = new int[source.getNumPatches() * 4];
            for (int i = 0; i < quads.length; i++) quads[i] = i;
        }
        edgeVertices = new HashMap<>();
        final List<Integer> pairs = new ArrayList<>();
        for (int f = 0; f < quads.length; f += 4) {
            for (int k = 0; k < 4; k++) {
                final int a = quads[f + k], b = quads[f + (k + 1) % 4];
                if (edgeVertices.putIfAbsent(edgeKey(a, b), vertexCount + pairs.size() / 2) == null) {
                    pairs.add(a);
                    pairs.add(b);
                }
            }
        }
        edges = pairs.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Returns a key of the edge between two vertices, the same in both directions.
     */
    private static long edgeKey(final int a, final int b) {
        return (((long) Math.min(a, b)) << 32) | (Math.max(a, b) & 0xFFFFFFFFL);
    }

    /**
     * Computes the subdivided mesh.
     *
     * @return the subdivided mesh, with four quadrilaterals per source quadrilateral.
     */
    MeshPrimitive.Quads subdivide() {
        final ArrayDataPoints points = source.getDataPoints();
        final DataPointsType type = points.getType();
        final int faceCount = quads.length / 4;
        final int count = vertexCount + edges.length / 2 + faceCount;
        // Attributes welding the same vertices share their stencils.
        final List<int[]> welds = new ArrayList<>();
        final List<Stencil[]> stencils = new ArrayList<>();
        final Map<String, Array> attributes = new LinkedHashMap<>();
        for (final String name : type.getAttributeNames()) {
            final int[] weld = weld(name);
            int t = 0;
            while (t < welds.size() && !Arrays.equals(welds.get(t), weld)) t++;
            if (t == welds.size()) {
                welds.add(weld);
                stencils.add(stencils(new Topology(weld, quads)));
            }
            final Stencil[] weights = stencils.get(t);
            final Array values = NDArrays.of(type.getAttributeSystem(name), type.getAttributeType(name), count);
            for (int i = 0; i < count; i++) {
                values.set(i, points.interpolateAttribute(name, weights[i].vertices, weights[i].weights));
            }
            attributes.put(name, values);
        }
        final int[] index = new int[quads.length * 4];
        for (int f = 0, i = 0; f < quads.length; f += 4) {
            final int center = vertexCount + edges.length / 2 + f / 4;
            for (int k = 0; k < 4; k++) {
                final int vertex = quads[f + k];
                index[i++] = vertex;
                index[i++] = edgeVertices.get(edgeKey(vertex, quads[f + (k + 1) % 4]));
                index[i++] = center;
                index[i++] = edgeVertices.get(edgeKey(quads[f + (k + 3) % 4], vertex));
            }
        }
        final MeshPrimitive.Quads result = new MeshPrimitive.Quads(new ArrayDataPoints(attributes));
        result.setIndex(NDArrays.ofUnsigned(1, index));
        return result;
    }

    /**
     * Returns, for each source vertex, the identifier of the vertex of same position and same value of the given attribute.
     * Identifiers are attributed in order of first source vertex.
     */
    private int[] weld(final String attribute) {
        final int dimension = positions.length / Math.max(1, vertexCount);
        final double[] values;
        final int length;
        if (DataPointsType.ATT_POSITION.equals(attribute)) {
            values = null;
            length = dimension;
        } else {
            values = source.getAttribute(attribute).toArrayDouble();
            length = dimension + values.length / Math.max(1, vertexCount);
        }
        final int[] weld = new int[vertexCount];
        final Map<Values, Integer> ids = new HashMap<>();
        for (int v = 0; v < vertexCount; v++) {
            final double[] key = new double[length];
            for (int k = 0; k < dimension; k++) {
                key[k] = positions[v * dimension + k] + 0.0;          // + 0.0 for making -0.0 equal to 0.0.
            }
            for (int k = dimension; k < length; k++) {
                key[k] = values[v * (length - dimension) + k - dimension] + 0.0;
            }
            final Integer previous = ids.putIfAbsent(new Values(key), ids.size());
            weld[v] = (previous != null) ? previous : ids.size() - 1;
        }
        return weld;
    }

    /**
     * Computes the stencils of all subdivided vertices on the given topology, as indices of source vertices.
     */
    private Stencil[] stencils(final Topology topology) {
        final Stencil[] stencils = new Stencil[vertexCount + edges.length / 2 + quads.length / 4];
        for (int v = 0; v < vertexCount; v++) {
            stencils[v] = topology.vertexPoint(topology.weld[v]);
        }
        for (int e = 0; e < edges.length; e += 2) {
            stencils[vertexCount + e / 2] = topology.edgePoint(topology.weld[edges[e]], topology.weld[edges[e + 1]]);
        }
        for (int f = 0; f < quads.length / 4; f++) {
            stencils[vertexCount + edges.length / 2 + f] = topology.facePoint(f);
        }
        return stencils;
    }

    /**
     * Values compared by content, as hash map keys.
     */
    private record Values(double[] values) {
        @Override
        public int hashCode() {
            return Arrays.hashCode(values);
        }

        @Override
        public boolean equals(final Object other) {
            return (other instanceof Values v) && Arrays.equals(values, v.values);
        }
    }

    /**
     * Source vertices and their weights for computing one subdivided vertex.
     * The weights sum to 1.
     */
    private static final class Stencil {
        /** Indices of the source vertices. */
        final int[] vertices;

        /** Weight of each source vertex. */
        final double[] weights;

        /**
         * Creates a stencil from weights by vertex, in their iteration order.
         */
        Stencil(final Map<Integer, Double> weightsByVertex) {
            vertices = new int[weightsByVertex.size()];
            weights  = new double[vertices.length];
            int i = 0;
            for (final Map.Entry<Integer, Double> entry : weightsByVertex.entrySet()) {
                vertices[i] = entry.getKey();
                weights[i++] = entry.getValue();
            }
        }
    }

    /**
     * The quadrilaterals connected by their welded vertices, with the Catmull-Clark rules.
     * Stencils are built on welded vertices and returned with a representative source vertex of each.
     */
    private static final class Topology {
        /**
         * An edge between two welded vertices, with up to two of its quadrilaterals.
         */
        private static final class Edge {
            final int a, b;
            int faceCount, face1, face2;

            Edge(final int a, final int b) {
                this.a = a;
                this.b = b;
            }

            int other(final int vertex) {
                return (vertex == a) ? b : a;
            }

            boolean isBoundary() {
                return faceCount != 2;
            }
        }

        /** Welded vertex of each source vertex. */
        final int[] weld;

        /** A source vertex of each welded vertex. */
        private final int[] representative;

        /** Four source vertices per quadrilateral. */
        private final int[] quads;

        /** Edges by key of their welded vertices. */
        private final Map<Long, Edge> edges;

        /** Edges of each welded vertex. */
        private final List<List<Edge>> vertexEdges;

        /** Quadrilaterals of each welded vertex. */
        private final List<List<Integer>> vertexFaces;

        /**
         * Connects the given quadrilaterals by welded vertices.
         */
        Topology(final int[] weld, final int[] quads) {
            this.weld  = weld;
            this.quads = quads;
            final int count = Arrays.stream(weld).max().orElse(-1) + 1;
            representative = new int[count];
            Arrays.fill(representative, -1);
            for (int v = 0; v < weld.length; v++) {
                if (representative[weld[v]] < 0) representative[weld[v]] = v;
            }
            edges = new HashMap<>();
            vertexEdges = new ArrayList<>(count);
            vertexFaces = new ArrayList<>(count);
            for (int v = 0; v < count; v++) {
                vertexEdges.add(new ArrayList<>(4));
                vertexFaces.add(new ArrayList<>(4));
            }
            for (int f = 0; f < quads.length / 4; f++) {
                for (int k = 0; k < 4; k++) {
                    final int a = weld[quads[f*4 + k]];
                    final int b = weld[quads[f*4 + (k + 1) % 4]];
                    final List<Integer> faces = vertexFaces.get(a);
                    if (!faces.contains(f)) faces.add(f);
                    final Edge edge = edges.computeIfAbsent(edgeKey(a, b), (key) -> {
                        final Edge e = new Edge(a, b);
                        vertexEdges.get(a).add(e);
                        if (b != a) vertexEdges.get(b).add(e);
                        return e;
                    });
                    if (edge.faceCount == 0) edge.face1 = f;
                    else if (edge.faceCount == 1) edge.face2 = f;
                    edge.faceCount++;
                }
            }
        }

        /**
         * Adds the weight of a welded vertex, under the index of its representative source vertex.
         */
        private void add(final Map<Integer, Double> stencil, final int vertex, final double weight) {
            stencil.merge(representative[vertex], weight, Double::sum);
        }

        /**
         * Adds the given weight shared equally by the four vertices of a quadrilateral.
         */
        private void addFace(final Map<Integer, Double> stencil, final int face, final double weight) {
            for (int k = 0; k < 4; k++) {
                add(stencil, weld[quads[face*4 + k]], weight / 4);
            }
        }

        /**
         * Returns the stencil of the centroid of a quadrilateral.
         */
        Stencil facePoint(final int face) {
            final Map<Integer, Double> stencil = new LinkedHashMap<>();
            addFace(stencil, face, 1);
            return new Stencil(stencil);
        }

        /**
         * Returns the stencil of the subdivided vertex of an edge:
         * the mean of its ends and of the centroids of its two quadrilaterals,
         * or the middle of the edge on a boundary.
         */
        Stencil edgePoint(final int a, final int b) {
            final Edge edge = edges.get(edgeKey(a, b));
            final Map<Integer, Double> stencil = new LinkedHashMap<>();
            if (edge.isBoundary()) {
                add(stencil, a, 0.5);
                add(stencil, b, 0.5);
            } else {
                add(stencil, a, 0.25);
                add(stencil, b, 0.25);
                addFace(stencil, edge.face1, 0.25);
                addFace(stencil, edge.face2, 0.25);
            }
            return new Stencil(stencil);
        }

        /**
         * Returns the stencil of the new position of a vertex.
         *
         * <ul>
         *   <li>Interior vertex of <var>n</var> edges: (<var>F</var> + 2<var>R</var> + (<var>n</var> − 3)<var>P</var>) / <var>n</var>
         *       where <var>F</var> is the mean of the centroids of its quadrilaterals
         *       and <var>R</var> the mean of the middles of its edges.</li>
         *   <li>Boundary vertex: (<var>A</var> + 6<var>P</var> + <var>B</var>) / 8
         *       where <var>A</var> and <var>B</var> are its neighbors along the boundary.</li>
         *   <li>Vertex of a single quadrilateral, unused vertex or vertex of a non-manifold mesh: unchanged.</li>
         * </ul>
         */
        Stencil vertexPoint(final int vertex) {
            final Map<Integer, Double> stencil = new LinkedHashMap<>();
            final List<Edge> incident = vertexEdges.get(vertex);
            final List<Integer> faces = vertexFaces.get(vertex);
            final List<Edge> boundary = incident.stream().filter(Edge::isBoundary).toList();
            if (boundary.isEmpty() && !faces.isEmpty()) {
                final double n = incident.size();
                add(stencil, vertex, (n - 2) / n);
                for (final Edge edge : incident) {
                    add(stencil, edge.other(vertex), 1 / (n * n));
                }
                for (final int face : faces) {
                    addFace(stencil, face, 1 / (n * faces.size()));
                }
            } else if (boundary.size() == 2 && faces.size() > 1) {
                add(stencil, vertex, 0.75);
                add(stencil, boundary.get(0).other(vertex), 0.125);
                add(stencil, boundary.get(1).other(vertex), 0.125);
            } else {
                add(stencil, vertex, 1);
            }
            return new Stencil(stencil);
        }
    }
}
