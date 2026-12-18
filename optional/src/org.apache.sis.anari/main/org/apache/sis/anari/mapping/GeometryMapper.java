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

import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.Vector;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.mesh.MeshPrimitiveIndexes;
import org.apache.sis.anari.api.Array1D;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Geometry;
import org.apache.sis.anari.api.Properties;

/**
 * Converts a SIS {@link org.apache.sis.geometries.Geometry} into an ANARI
 * {@link Geometry}.
 *
 * Covers all 8 {@link MeshPrimitive.Type} values on a best-effort basis:
 * TRIANGLES/TRIANGLE_FAN/TRIANGLE_STRIP become an ANARI {@code triangle}
 * (fans/strips expanded to a triangle soup, mirroring the winding logic of
 * {@code MeshPrimitive.TriangleFan}/{@code TriangleStrip}); QUADS becomes an
 * ANARI {@code quad}, or two triangles per quadrilateral on devices without
 * quads; LINES becomes an
 * ANARI {@code cylinder} (a thin tube, since ANARI has no zero-width line
 * primitive and {@code cylinder}'s pair-indexed primitives are the only
 * ANARI geometry that can represent arbitrary, non-adjacent vertex pairs);
 * LINE_STRIP/LINE_LOOP become an ANARI {@code curve} (whose primitive.index
 * only supports "start index + implicit next vertex" segments, so vertices
 * are first gathered into a fresh, contiguous array in polyline order);
 * POINTS becomes an ANARI {@code sphere} with a fixed default radius (no
 * per-point radius attribute exists in this model).
 *
 * Also covers the analytic {@link org.apache.sis.geometries.surface.Sphere} and
 * {@link org.apache.sis.geometries.surface.Cylinder} geometries directly.
 *
 * Geometry subtypes the device does not support (see {@link AnariState#capabilities()})
 * are converted to triangles with {@link Tessellation} : points become small octahedra,
 * lines and curves become thin tubes, spheres, cylinders and cones become meshes.
 *
 * @author Johann Sorel
 */
public final class GeometryMapper {

    /** Uniform radius used for POINTS converted to ANARI sphere geometry. */
    public static float defaultPointRadius = 0.01f;
    /** Uniform radius used for LINES converted to ANARI cylinder geometry. */
    public static float defaultLineRadius = 0.005f;

    /** Number of sides of the tubes replacing lines and curves. */
    private static final int TUBE_SIDES = 6;
    /** Number of sides of the meshes replacing cylinders and cones. */
    private static final int CYLINDER_SIDES = 24;
    /** Meridians and parallels of the meshes replacing spheres. */
    private static final int SPHERE_SLICES = 24, SPHERE_STACKS = 12;

    private GeometryMapper() {
    }

    public static Geometry map(AnariState state, org.apache.sis.geometries.Geometry geometry) throws Throwable {
        if (geometry instanceof MeshPrimitive mp) {
            return mapMesh(state, mp);
        } else if (geometry instanceof org.apache.sis.geometries.surface.Sphere sphere) {
            return mapSphere(state, sphere);
        } else if (geometry instanceof org.apache.sis.geometries.surface.Cylinder cylinder) {
            return mapCylinder(state, cylinder);
        }
        throw new UnsupportedOperationException("Unsupported geometry type " + geometry.getClass());
    }

    private static Geometry mapMesh(AnariState state, MeshPrimitive mp) throws Throwable {
        switch (mp.getType()) {
            case TRIANGLES:
                return buildTriangles(state, mp, resolveIndices(mp));
            case TRIANGLE_FAN:
                return buildTriangles(state, mp, expandFan(mp));
            case TRIANGLE_STRIP:
                return buildTriangles(state, mp, expandStrip(mp));
            case QUADS:
                if (supports(state, Geometry.SubType.QUAD)) {
                    return buildQuads(state, mp);
                }
                return buildTriangles(state, mp, quadTriangles(mp));
            case LINES:
                return buildLines(state, mp);
            case LINE_STRIP:
                return buildPolyline(state, mp, false);
            case LINE_LOOP:
                return buildPolyline(state, mp, true);
            case POINTS:
                return buildPoints(state, mp);
            default:
                throw new UnsupportedOperationException("Unsupported mesh primitive type " + mp.getType());
        }
    }

    // -- triangles (TRIANGLES / TRIANGLE_FAN / TRIANGLE_STRIP) --------------

    private static int[] resolveIndices(MeshPrimitive mp) {
        final org.apache.sis.maths.Array index = mp.getIndex();
        return index == null ? null : index.toArrayInt();
    }

    private static int[] expandFan(MeshPrimitive mp) {
        final int[] index = resolveIndices(mp);
        final long count = (index == null) ? mp.getPositions().getLength() : index.length;
        final int numPatches = (int) (count - 2);
        final int[] triangles = new int[numPatches * 3];
        for (int n = 0; n < numPatches; n++) {
            final int i0, i1, i2;
            if (index == null) {
                i0 = 0;
                i1 = 1 + n;
                i2 = 2 + n;
            } else {
                i0 = index[0];
                i1 = index[1 + n];
                i2 = index[2 + n];
            }
            triangles[n * 3] = i0;
            triangles[n * 3 + 1] = i1;
            triangles[n * 3 + 2] = i2;
        }
        return triangles;
    }

    private static int[] expandStrip(MeshPrimitive mp) {
        final int[] index = resolveIndices(mp);
        final long count = (index == null) ? mp.getPositions().getLength() : index.length;
        final int numPatches = (int) (count - 2);
        final int[] triangles = new int[numPatches * 3];
        for (int n = 0; n < numPatches; n++) {
            int i0, i1, i2;
            if (index == null) {
                i0 = n;
                i1 = n + 1;
                i2 = n + 2;
            } else {
                i0 = index[n];
                i1 = index[n + 1];
                i2 = index[n + 2];
            }
            //preserve winding: strip triangles alternate orientation
            if (n % 2 != 0) {
                final int t = i0;
                i0 = i1;
                i1 = t;
            }
            triangles[n * 3] = i0;
            triangles[n * 3 + 1] = i1;
            triangles[n * 3 + 2] = i2;
        }
        return triangles;
    }

    /**
     * Two triangles (v0, v1, v2) and (v0, v2, v3) per quadrilateral of a {@code QUADS} primitive,
     * for devices without the ANARI {@code quad} geometry.
     */
    static int[] quadTriangles(MeshPrimitive mp) {
        org.apache.sis.maths.Array index = mp.getIndex();
        if (index == null) {
            //no index : each four consecutive vertices form one quadrilateral
            final int[] sequence = new int[Math.toIntExact(mp.getPositions().getLength())];
            for (int i = 0; i < sequence.length; i++) sequence[i] = i;
            index = NDArrays.ofUnsigned(1, sequence);
        }
        return MeshPrimitiveIndexes.toTriangles(index, MeshPrimitive.Type.QUADS).toArrayInt();
    }

    private static Geometry.Triangle buildTriangles(AnariState state, MeshPrimitive mp, int[] triangleIndex) throws Throwable {
        final Geometry.Triangle geom = state.device.newGeometry(Geometry.SubType.TRIANGLE);
        setVertexAttributes(state, geom, mp);

        if (triangleIndex != null && triangleIndex.length > 0) {
            final Array1D indexArray = state.device.newArray1D(DataType.UINT32_VEC3, triangleIndex.length / 3)
                    .set(true, triangleIndex).commit();
            geom.setPrimitiveIndex(indexArray);
            indexArray.release();
        }

        geom.commit();
        return geom;
    }

    // -- QUADS: quadrilaterals in ring order -> quad -------------------------

    private static Geometry.Quad buildQuads(AnariState state, MeshPrimitive mp) throws Throwable {
        final Geometry.Quad geom = state.device.newGeometry(Geometry.SubType.QUAD);
        setVertexAttributes(state, geom, mp);

        //SIS QUADS index is a flat sequence of quadrilaterals in ring order,
        //the same memory layout as ANARI's UINT32_VEC4 primitive.index.
        final org.apache.sis.maths.Array index = mp.getIndex();
        if (index != null && !index.isEmpty()) {
            final int[] flat = index.toArrayInt();
            final Array1D indexArray = state.device.newArray1D(DataType.UINT32_VEC4, flat.length / 4)
                    .set(true, flat).commit();
            geom.setPrimitiveIndex(indexArray);
            indexArray.release();
        }
        //if index is null, ANARI defaults to "quad soup": each four
        //consecutive vertices form one quad, matching SIS QUADS semantics.

        geom.commit();
        return geom;
    }

    /**
     * Sets the vertex arrays shared by the triangle and quad geometries:
     * positions, then normals, tangents, first colors and first texture coordinates when present.
     */
    private static void setVertexAttributes(AnariState state, Geometry<?> geom, MeshPrimitive mp) throws Throwable {
        setVertexArray(state, geom, Properties.Geometry.PARAM_VERTEX_POSITION, mp.getPositions(), DataType.FLOAT32_VEC3);
        setVertexArray(state, geom, Properties.Geometry.PARAM_VERTEX_NORMAL, mp.getNormals(), DataType.FLOAT32_VEC3);
        setVertexArray(state, geom, Properties.Geometry.PARAM_VERTEX_TANGENT, mp.getTangents(), DataType.FLOAT32_VEC4);
        final org.apache.sis.maths.Array colors = mp.getColors(0);
        if (colors != null) {
            setVertexArray(state, geom, Properties.Geometry.PARAM_VERTEX_COLOR, colors, colorType(colors));
        }
        setVertexArray(state, geom, Properties.Geometry.PARAM_VERTEX_ATTRIBUTE0, mp.getTexCoords(0), DataType.FLOAT32_VEC2);
    }

    /**
     * Sets a vertex array of the given geometry, or does nothing if the attribute is absent.
     */
    private static void setVertexArray(AnariState state, Geometry<?> geom, String name,
            org.apache.sis.maths.Array attribute, DataType type) throws Throwable
    {
        if (attribute != null) {
            final Array1D array = toArray1D(state, attribute, type);
            geom.setObject(name, DataType.ARRAY1D, array);
            array.release();
        }
    }

    // -- LINES: independent segments, arbitrary vertex pairs -> cylinder ----

    private static Geometry buildLines(AnariState state, MeshPrimitive mp) throws Throwable {
        if (!supports(state, Geometry.SubType.CYLINDER)) {
            final org.apache.sis.maths.Array index = mp.getIndex();
            final float[] positions = mp.getPositions().toArrayFloat();
            //no index : each two consecutive vertices form one segment
            final int[] segments = (index != null) ? index.toArrayInt() : pairs(positions.length / 3);
            final org.apache.sis.maths.Array colors = mp.getColors(0);
            return buildMesh(state, Tessellation.tubes(positions, segments, defaultLineRadius, TUBE_SIDES),
                    colors == null ? null : colors.toArrayFloat(), colors == null ? 0 : colors.getDimension());
        }
        final Geometry.Cylinder geom = state.device.newGeometry(Geometry.SubType.CYLINDER);

        final Array1D positions = toArray1D(state, mp.getPositions(), DataType.FLOAT32_VEC3);
        geom.setVertexPosition(positions);
        positions.release();

        final org.apache.sis.maths.Array colors = mp.getColors(0);
        if (colors != null) {
            final Array1D colorArray = toArray1D(state, colors, colorType(colors));
            geom.setVertexColor(colorArray);
            colorArray.release();
        }

        //SIS LINES index is already a flat sequence of pairs [(a0,b0),(a1,b1),...],
        //the exact same memory layout as ANARI's UINT32_VEC2 primitive.index.
        final org.apache.sis.maths.Array index = mp.getIndex();
        if (index != null) {
            final int[] flat = index.toArrayInt();
            final Array1D indexArray = state.device.newArray1D(DataType.UINT32_VEC2, flat.length / 2)
                    .set(true, flat).commit();
            geom.setPrimitiveIndex(indexArray);
            indexArray.release();
        }
        //if index is null, ANARI defaults to "cylinder soup": each two
        //consecutive vertices form one cylinder, matching SIS LINES semantics.

        geom.setRadius(defaultLineRadius);
        geom.commit();
        return geom;
    }

    // -- LINE_STRIP / LINE_LOOP: connected polyline -> curve -----------------

    private static Geometry buildPolyline(AnariState state, MeshPrimitive mp, boolean closeLoop) throws Throwable {
        final float[] positions = gatherOrdered(mp, mp.getPositions(), closeLoop);
        if (!supports(state, Geometry.SubType.CURVE)) {
            final org.apache.sis.maths.Array colors = mp.getColors(0);
            return buildMesh(state, Tessellation.tubes(positions, polylineSegments(positions.length / 3), defaultLineRadius, TUBE_SIDES),
                    colors == null ? null : gatherOrdered(mp, colors, closeLoop), colors == null ? 0 : colors.getDimension());
        }
        final Geometry.Curve geom = state.device.newGeometry(Geometry.SubType.CURVE);

        final Array1D posArray = state.device.newArray1D(DataType.FLOAT32_VEC3, positions.length / 3)
                .set(true, positions).commit();
        geom.setVertexPosition(posArray);
        posArray.release();

        final org.apache.sis.maths.Array colors = mp.getColors(0);
        if (colors != null) {
            final float[] colorData = gatherOrdered(mp, colors, closeLoop);
            final Array1D colorArray = state.device.newArray1D(colorType(colors), colorData.length / colors.getDimension())
                    .set(true, colorData).commit();
            geom.setVertexColor(colorArray);
            colorArray.release();
        }

        //no primitive.index: a single curve connecting all vertices in order
        geom.setRadius(defaultLineRadius);
        geom.commit();
        return geom;
    }

    /**
     * Gather an attribute array in polyline vertex order (resolving the mesh
     * index if present), optionally duplicating the first vertex at the end
     * to close a loop. ANARI curve segments only connect adjacent array
     * entries, so arbitrary index order must be materialized into a fresh array.
     */
    private static float[] gatherOrdered(MeshPrimitive mp, org.apache.sis.maths.Array attribute, boolean closeLoop) {
        final org.apache.sis.maths.Array index = mp.getIndex();
        final int dimension = attribute.getDimension();
        final float[] flat = attribute.toArrayFloat();
        final int[] order;
        if (index == null) {
            order = null; //natural order, no gathering needed
        } else {
            order = index.toArrayInt();
        }

        final int count = (order == null) ? (flat.length / dimension) : order.length;
        final int total = closeLoop ? count + 1 : count;
        final float[] result = new float[total * dimension];
        for (int i = 0; i < count; i++) {
            final int srcIndex = (order == null) ? i : order[i];
            System.arraycopy(flat, srcIndex * dimension, result, i * dimension, dimension);
        }
        if (closeLoop) {
            System.arraycopy(result, 0, result, count * dimension, dimension);
        }
        return result;
    }

    // -- POINTS: no per-point radius in this model -> sphere -----------------

    private static Geometry buildPoints(AnariState state, MeshPrimitive mp) throws Throwable {
        final org.apache.sis.maths.Array index = mp.getIndex();
        if (!supports(state, Geometry.SubType.SPHERE)) {
            final org.apache.sis.maths.Array colors = mp.getColors(0);
            return buildMesh(state, Tessellation.points(gatherOrdered(mp, mp.getPositions(), false), defaultPointRadius),
                    colors == null ? null : gatherOrdered(mp, colors, false), colors == null ? 0 : colors.getDimension());
        }
        final Geometry.Sphere geom = state.device.newGeometry(Geometry.SubType.SPHERE);

        final Array1D positions;
        if (index == null) {
            positions = toArray1D(state, mp.getPositions(), DataType.FLOAT32_VEC3);
        } else {
            final float[] gathered = gatherOrdered(mp, mp.getPositions(), false);
            positions = state.device.newArray1D(DataType.FLOAT32_VEC3, gathered.length / 3).set(true, gathered).commit();
        }
        geom.setVertexPosition(positions);
        positions.release();

        final org.apache.sis.maths.Array colors = mp.getColors(0);
        if (colors != null) {
            final Array1D colorArray;
            if (index == null) {
                colorArray = toArray1D(state, colors, colorType(colors));
            } else {
                final float[] gathered = gatherOrdered(mp, colors, false);
                colorArray = state.device.newArray1D(colorType(colors), gathered.length / colors.getDimension()).set(true, gathered).commit();
            }
            geom.setVertexColor(colorArray);
            colorArray.release();
        }

        geom.setRadius(defaultPointRadius);
        geom.commit();
        return geom;
    }

    // -- analytic geometries --------------------------------------------------

    private static Geometry mapSphere(AnariState state, org.apache.sis.geometries.surface.Sphere sphere) throws Throwable {
        final Vector<?> center = sphere.getCenter();
        if (!supports(state, Geometry.SubType.SPHERE)) {
            return buildMesh(state, Tessellation.sphere(new float[]{(float) center.get(0), (float) center.get(1), (float) center.get(2)},
                    (float) sphere.getRadius(), SPHERE_SLICES, SPHERE_STACKS), null, 0);
        }
        final Geometry.Sphere geom = state.device.newGeometry(Geometry.SubType.SPHERE);
        final Array1D positions = state.device.newArray1D(DataType.FLOAT32_VEC3, 1)
                .set(true, new float[]{(float) center.get(0), (float) center.get(1), (float) center.get(2)})
                .commit();
        geom.setVertexPosition(positions);
        positions.release();
        geom.setRadius((float) sphere.getRadius());
        geom.commit();
        return geom;
    }

    private static Geometry mapCylinder(AnariState state, org.apache.sis.geometries.surface.Cylinder cylinder) throws Throwable {
        //the cylinder axis goes from the bottom circle center (position 0) to the top one (position 1)
        final float[] bottom = cylinder.getDataPoints().getPosition(0).toArrayFloat();
        final float[] top = cylinder.getDataPoints().getPosition(1).toArrayFloat();
        final double radiusBottom = cylinder.getRadiusBottom();
        final double radiusTop = cylinder.getRadiusTop();
        if (!supports(state, radiusBottom == radiusTop ? Geometry.SubType.CYLINDER : Geometry.SubType.CONE)) {
            return buildMesh(state, Tessellation.frustum(bottom, top, (float) radiusBottom, (float) radiusTop, CYLINDER_SIDES), null, 0);
        }

        final Array1D positions = state.device.newArray1D(DataType.FLOAT32_VEC3, 2)
                .set(true, new float[]{bottom[0], bottom[1], bottom[2], top[0], top[1], top[2]})
                .commit();

        final Geometry geom;
        if (radiusBottom == radiusTop) {
            final Geometry.Cylinder cyl = state.device.newGeometry(Geometry.SubType.CYLINDER);
            cyl.setVertexPosition(positions);
            cyl.setRadius((float) radiusBottom);
            cyl.commit();
            geom = cyl;
        } else {
            final Geometry.Cone cone = state.device.newGeometry(Geometry.SubType.CONE);
            cone.setVertexPosition(positions);
            final Array1D radii = state.device.newArray1D(DataType.FLOAT32, 2)
                    .set(true, new float[]{(float) radiusBottom, (float) radiusTop})
                    .commit();
            cone.setVertexRadius(radii);
            radii.release();
            cone.commit();
            geom = cone;
        }
        positions.release();
        return geom;
    }

    // -- triangles replacing the unsupported geometries ---------------------

    /**
     * Line segments as ANARI cylinders, or as triangle tubes on devices without cylinders.
     *
     * @param state conversion state
     * @param positions vertex positions (x,y,z)
     * @param segments two vertex indices per segment
     * @param radius line radius
     */
    public static Geometry lines(AnariState state, float[] positions, int[] segments, float radius) throws Throwable {
        if (!supports(state, Geometry.SubType.CYLINDER)) {
            return buildMesh(state, Tessellation.tubes(positions, segments, radius, TUBE_SIDES), null, 0);
        }
        final Array1D positionArray = state.device.newArray1D(DataType.FLOAT32_VEC3, positions.length / 3)
                .set(true, positions).commit();
        final Array1D segmentArray = state.device.newArray1D(DataType.UINT32_VEC2, segments.length / 2)
                .set(true, segments).commit();
        final Geometry.Cylinder geometry = state.device.newGeometry(Geometry.SubType.CYLINDER)
                .setVertexPosition(positionArray)
                .setPrimitiveIndex(segmentArray)
                .setRadius(radius)
                .commit();
        positionArray.release();
        segmentArray.release();
        return geometry;
    }

    private static boolean supports(AnariState state, Geometry.SubType<?> subtype) {
        return state.capabilities().supports(DataType.GEOMETRY, subtype.name);
    }

    /**
     * @return segments (i, i+1) between the vertices of a polyline in order
     */
    static int[] polylineSegments(int vertexCount) {
        final int[] segments = new int[2 * Math.max(0, vertexCount - 1)];
        for (int i = 0; i + 1 < vertexCount; i++) {
            segments[2 * i] = i;
            segments[2 * i + 1] = i + 1;
        }
        return segments;
    }

    /**
     * @return segments (0,1), (2,3)... of independent line segments without index
     */
    private static int[] pairs(int vertexCount) {
        final int[] segments = new int[vertexCount - vertexCount % 2];
        for (int i = 0; i < segments.length; i++) segments[i] = i;
        return segments;
    }

    /**
     * Triangle geometry of a mesh.
     *
     * @param colors per-vertex colors of the source geometry, null if none
     * @param colorDimension number of components per color, 3 or 4
     */
    private static Geometry.Triangle buildMesh(AnariState state, Tessellation.Mesh mesh, float[] colors, int colorDimension) throws Throwable {
        final Geometry.Triangle geom = state.device.newGeometry(Geometry.SubType.TRIANGLE);
        final int vertexCount = mesh.positions().length / 3;
        if (vertexCount > 0) {
            final Array1D positions = state.device.newArray1D(DataType.FLOAT32_VEC3, vertexCount).set(true, mesh.positions()).commit();
            geom.setVertexPosition(positions);
            positions.release();
            final Array1D normals = state.device.newArray1D(DataType.FLOAT32_VEC3, vertexCount).set(true, mesh.normals()).commit();
            geom.setVertexNormal(normals);
            normals.release();
            if (colors != null) {
                final Array1D colorArray = state.device.newArray1D(colorDimension >= 4 ? DataType.FLOAT32_VEC4 : DataType.FLOAT32_VEC3, vertexCount)
                        .set(true, mesh.gather(colors, colorDimension)).commit();
                geom.setVertexColor(colorArray);
                colorArray.release();
            }
            final Array1D index = state.device.newArray1D(DataType.UINT32_VEC3, mesh.indices().length / 3).set(true, mesh.indices()).commit();
            geom.setPrimitiveIndex(index);
            index.release();
        }
        geom.commit();
        return geom;
    }

    // -- shared helpers ---------------------------------------------------

    private static Array1D toArray1D(AnariState state, org.apache.sis.maths.Array array, DataType type) throws Throwable {
        return state.device.newArray1D(type, array.getLength()).set(true, array.toArrayFloat()).commit();
    }

    /** Color attributes may be authored as 3 or 4 component tuples; ANARI accepts both. */
    private static DataType colorType(org.apache.sis.maths.Array colors) {
        return colors.getDimension() >= 4 ? DataType.FLOAT32_VEC4 : DataType.FLOAT32_VEC3;
    }
}
