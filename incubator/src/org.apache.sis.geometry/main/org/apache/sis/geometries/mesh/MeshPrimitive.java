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

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.Representation;
import static org.apache.sis.geometries.DataPointsType.ATT_COLOR;
import static org.apache.sis.geometries.DataPointsType.ATT_JOINTS;
import static org.apache.sis.geometries.DataPointsType.ATT_NORMAL;
import static org.apache.sis.geometries.DataPointsType.ATT_POSITION;
import static org.apache.sis.geometries.DataPointsType.ATT_TANGENT;
import static org.apache.sis.geometries.DataPointsType.ATT_TEXCOORD;
import static org.apache.sis.geometries.DataPointsType.ATT_WEIGHTS;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.internal.shared.ArrayDataPoints;
import org.apache.sis.geometries.internal.shared.Vertex;
import org.apache.sis.geometries.surface.Polygon;
import org.apache.sis.geometries.surface.PolyhedralSurface;
import org.apache.sis.geometries.surface.TIN;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.Cursor;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Maths;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.NDRange;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vector1D;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.util.ArgumentChecks;


/**
 * A mesh geometry is a structure which mimics the natural primitives used
 * by GPUs.
 *
 * Inspired by GLTF 2.0 :
 * https://github.com/KhronosGroup/glTF/blob/master/specification/2.0/README.md#geometry
 *
 * Relation to OGC Simple Feature Access :
 * A primitive is a efficient batch of simple geometries, we view it as a GeometryCollection.
 *
 * @author Johann Sorel (Geomatys)
 */
public sealed interface MeshPrimitive extends Geometry
        permits MeshPrimitive.Abs
{

    public static final Logger LOGGER = Logger.getLogger("org.apache.sis.geometries");

    /**
     * Enumeration of GPU supported primitive types.
     */
    public static enum Type {
        POINTS,
        LINES,
        LINE_LOOP,
        LINE_STRIP,
        TRIANGLES,
        TRIANGLE_FAN,
        TRIANGLE_STRIP,
        /**
         * One quadrilateral per group of four vertices, in the order of their ring.
         * Quadrilaterals were removed from core OpenGL, but ray tracers such as ANARI devices render them natively.
         * Algorithms working on triangles split each quadrilateral (v₀, v₁, v₂, v₃)
         * in the triangles (v₀, v₁, v₂) and (v₀, v₂, v₃).
         *
         * @see "ANARI 1.0 specification, quad geometry"
         */
        QUADS;
    }

    public static MeshPrimitive create(Type type) {
        switch (type) {
            case POINTS: return new Points();
            case LINES: return new Lines();
            case LINE_LOOP: return new LineLoop();
            case LINE_STRIP: return new LineStrip();
            case TRIANGLES: return new Triangles();
            case TRIANGLE_FAN: return new TriangleFan();
            case TRIANGLE_STRIP: return new TriangleStrip();
            case QUADS: return new Quads();
            default: throw new IllegalArgumentException("Unknown type " + type);
        }
    }

    public static MeshPrimitive create(Type type, ArrayDataPoints dataPoints) {
        switch (type) {
            case POINTS: return new Points(dataPoints);
            case LINES: return new Lines(dataPoints);
            case LINE_LOOP: return new LineLoop(dataPoints);
            case LINE_STRIP: return new LineStrip(dataPoints);
            case TRIANGLES: return new Triangles(dataPoints);
            case TRIANGLE_FAN: return new TriangleFan(dataPoints);
            case TRIANGLE_STRIP: return new TriangleStrip(dataPoints);
            case QUADS: return new Quads(dataPoints);
            default: throw new IllegalArgumentException("Unknown type " + type);
        }
    }

    public static MeshPrimitive createEmpty(Type type, DataPointsType attDef) {
        return create(type, new ArrayDataPoints(attDef));
    }

    /**
     * @return a Mesh is TESSELLATED
     */
    @Override
    default Representation getRepresentation() {
        return Representation.TESSELLATED;
    }

    /**
     * @return primitive (and positions) CRS.
     */
    @Override
    CoordinateReferenceSystem getCoordinateReferenceSystem();

    /**
     * Change primitive CRS, this will modify the position Record type.
     */
    @Override
    void setCoordinateReferenceSystem(CoordinateReferenceSystem crs);

    /**
     * Calculate envelope of this primitive.
     *
     * @return Envelope of the mesh
     */
    @Override
    Envelope getEnvelope();

    /**
     * @return OpenGL primtive type
     */
    Type getType();

    /**
     * Primitive is empty if :
     * - index is null and position array is empty
     * - index is not null and is empty
     */
    @Override
    boolean isEmpty();

    /**
     * Returns tuple array for given name.
     *
     * @param name seached attribute name
     * @return attribute array or null.
     */
    Array getAttribute(String name);

    /**
     * @param name attribute name
     * @param array if null, will remove the attribute
     */
    void setAttribute(String name, Array array);

    /**
     * Replaces all attributes at once. Attributes not in the given map are removed.
     * Used when all attributes are rebuilt with a new length, which {@link #setAttribute(String, Array)}
     * cannot do one attribute at a time.
     *
     * @param attributes the new attributes, which must contain the positions.
     * @throws IllegalArgumentException if positions are missing or the arrays have different lengths.
     */
    void setAttributes(Map<String,Array> attributes);

    /**
     * Get geometry index.
     * The index combined with the index range define the different primitives.
     * If index is null all points in the geometry are used.
     *
     * @return vertex indices, may be null
     */
    Array getIndex();

    /**
     * Set geometry index.
     * If index is null all points in the geometry are used.
     *
     * @param index can be null.
     */
    void setIndex(Array index);

    /**
     * @return standard positions attribute
     */
    Array getPositions();

    /**
     * Change positions.
     * Caution : changing the positions will change the primitive CRS,
     *           the positions crs is used as primitive CRS.
     * @param array not null
     */
    void setPositions(Array array);

    /**
     * @return standard normals attribute
     */
    Array getNormals();

    void setNormals(Array array);

    /**
     * @return standard tangents attribute
     */
    Array getTangents();

    void setTangents(Array array);

    /**
     * @return standard indexed color attribute
     */
    Array getColors(int index);

    void setColors(int index, Array array);

    /**
     * @return standard indexed texture coordinate attribute
     */
    Array getTexCoords(int index);

    void setTexCoords(int index, Array array);

    /**
     * @return standard indexed joints attribute
     */
    Array getJoints(int index);

    void setJoints(int index, Array array);

    /**
     * @return standard indexed weights attribute
     */
    Array getWeights(int index);

    void setWeights(int index, Array array);

    /**
     * Check geometry definition.
     */
    void validate();

    /**
     * Get vertex at index.
     *
     * @param index vertex index.
     * @return Vertex
     */
    Vertex getVertex(long index);

    /**
     * Create a deep copy of this primitive.
     *
     * Note : this method will clone all attributes.
     *
     * @return copied primitive
     */
    MeshPrimitive deepCopy();

    /**
     * Set each vertex normal by computing the normal of the triangle
     * where it is used.
     * This method should not be used if vertices are shared by multiple
     * triangles or it will cause visual glitches.
     *
     * <ul>
     *   <li>Only {@link Type#TRIANGLES} and {@link Type#QUADS} primitives are supported,
     *       other primitives are left unchanged.</li>
     * </ul>
     */
    void computeFaceNormals();

    /**
     * Set each vertex normal by computing the normal of the triangle
     * where it is used.
     */
    void computeSmoothNormals();

    /**
     * Sets the tangent of each vertex from the normals and the first texture coordinates, as needed by normal mapping.
     * The tangent has 4 components: the unit tangent vector in the direction of increasing <var>u</var> texture
     * coordinate, then the handedness, 1 or -1, giving the direction of the bitangent as
     * <var>w</var>⋅(<var>normal</var> × <var>tangent</var>).
     *
     * <ul>
     *   <li>The tangents of the triangles sharing a vertex are averaged, then made perpendicular to the normal.</li>
     *   <li>Triangles whose texture coordinates are aligned contribute nothing.</li>
     *   <li>A vertex without contribution gets any unit vector perpendicular to its normal.</li>
     * </ul>
     *
     * @throws IllegalStateException if this primitive has no normals or no texture coordinates.
     *
     * @see "glTF 2.0 specification, TANGENT vertex attribute"
     */
    void computeTangents();


    /**
     * Removes any duplicated vertice.
     * Compare operation is based on vertice position.
     *
     * Only the first duplicated vertex attributes are preserved.
     */
    void removeDuplicatesByPosition();

    public static abstract sealed class Abs implements MeshPrimitive
            permits Points,
                    Lines,
                    LineLoop,
                    LineStrip,
                    Triangles,
                    TriangleFan,
                    TriangleStrip,
                    Quads
    {

        /**
         * Checks Array change for position is in the same crs as the geometry.
         */
        protected final ArrayDataPoints dataPoints;
        protected Array index;
        protected final Type type;
        //keep it as variable for fast access, used a lot
        protected Array positions;

        private Map<String, Object> userProperties;

        protected Abs(Type type) {
            this(type, new ArrayDataPoints(NDArrays.of(SampleSystem.of(Geometries.RIGHT_HAND_3D), new double[0])));
        }

        protected Abs(Type type, ArrayDataPoints dataPoints) {
            this.dataPoints = dataPoints;
            this.positions = dataPoints.getAttribute(ATT_POSITION);
            this.type = type;
        }

        /**
         * @return primitive (and positions) CRS.
         */
        @Override
        public CoordinateReferenceSystem getCoordinateReferenceSystem() {
            return getPositions().getCoordinateReferenceSystem();
        }

        /**
         * Change primitive CRS, this will modify the position Record type.
         */
        @Override
        public void setCoordinateReferenceSystem(CoordinateReferenceSystem crs) {
            getPositions().setSampleSystem(SampleSystem.of(crs));
        }

        /**
         * Returns the vertices of this primitive, in storage order, regardless of the index.
         * Subclasses viewed as a sequence of points may return the vertices in index order instead.
         */
        @Override
        public ArrayDataPoints getDataPoints() {
            return dataPoints;
        }

        /**
         * Returns a copy of the vertices in the order of the index, or in storage order if there is no index.
         *
         * @param close whether to repeat the first point at the end.
         * @return vertices in index order.
         */
        protected ArrayDataPoints indexedDataPoints(boolean close) {
            if (index == null && !close) {
                return dataPoints;
            }
            final int[] indices;
            if (index == null) {
                indices = new int[dataPoints.size()];
                for (int i = 0; i < indices.length; i++) indices[i] = i;
            } else {
                indices = index.toArrayInt();
            }
            if (close && indices.length > 0) {
                final int[] closed = Arrays.copyOf(indices, indices.length + 1);
                closed[indices.length] = indices[0];
                return (ArrayDataPoints) dataPoints.subset(closed);
            }
            return (ArrayDataPoints) dataPoints.subset(indices);
        }

        @Override
        public DataPointsType getDataPointsType() {
            return dataPoints.getType();
        }

        /**
         * Calculate envelope of this primitive.
         *
         * @return Envelope of the mesh
         */
        @Override
        public Envelope getEnvelope() {
            final Array positions = dataPoints.getAttribute(ATT_POSITION);
            if (positions.isEmpty()) {
                final GeneralEnvelope env = new GeneralEnvelope(getCoordinateReferenceSystem());
                env.setToNaN();
                return env;
            }
            return NDArrays.computeRange(positions);
        }

        @Override
        public Geometry getBoundary() {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        public List<Geometry> getComponents() {
            final List<Geometry> elements = new ArrayList<>();
            MeshPrimitiveVisitor visitor = new MeshPrimitiveVisitor(this) {
                @Override
                protected void visit(Vertex vertex) {
                }

                @Override
                protected void visit(LineString candidate) {
                    elements.add(candidate);
                }

                @Override
                protected void visit(Point candidate) {
                    elements.add(candidate);
                }

                @Override
                protected void visit(Triangle candidate) {
                    elements.add(candidate);
                }
            };
            visitor.visit();
            return elements;
        }

        /**
         * @return OpenGL primtive type
         */
        @Override
        public Type getType() {
            return type;
        }

        /**
         * Primitive is empty if :
         * - index is null and position array is empty
         * - index is not null and is empty
         */
        @Override
        public boolean isEmpty() {
            if (index != null) {
                return index.isEmpty();
            }

            final Array positions = getPositions();
            return positions == null || positions.isEmpty();
        }

        /**
         * Returns tuple array for given name.
         *
         * @param name seached attribute name
         * @return attribute array or null.
         */
        @Override
        public Array getAttribute(String name) {
            return dataPoints.getAttribute(name);
        }

        /**
         * @param name attribute name
         * @param array if null, will remove the attribute
         */
        @Override
        public void setAttribute(String name, Array array) {
            if (ATT_POSITION.equals(name)) {
                //makes extract verifications
                setPositions(array);
            } else if (array == null) {
                dataPoints.setAttribute(name, null);
            } else {
                dataPoints.setAttribute(name, array);
            }
        }

        @Override
        public void setAttributes(Map<String,Array> attributes) {
            dataPoints.setAttributes(attributes);
            positions = dataPoints.getAttribute(ATT_POSITION);
        }

        /**
         * Get geometry index.
         * The index combined with the index range define the different primitives.
         *
         * @return vertex indices, may be null
         */
        @Override
        public Array getIndex() {
            return index;
        }

        /**
         * Set geometry index.
         *
         * @param index can be null.
         */
        @Override
        public void setIndex(Array index) {
            if (index != null) {
                //verify type
                DataType dataType = index.getDataType();
                switch (dataType) {
                    case BYTE :
                    case SHORT :
                    case INT :
                    case LONG :
                    case FLOAT :
                    case DOUBLE :
                        throw new IllegalArgumentException("Index must be of positive integer types.");
                }
                if (index.getDimension() != 1) {
                    throw new IllegalArgumentException("Index dimensions must be 1.");
                }
                if (index.getCoordinateReferenceSystem() != null) {
                    throw new IllegalArgumentException("Index array must no have a CRS");
                }
            }
            this.index = index;
        }

        /**
         * @return standard positions attribute
         */
        @Override
        public Array getPositions() {
            return positions;
        }

        /**
         * Change positions.
         * Caution : changing the positions will change the primitive CRS,
         *           the positions crs is used as primitive CRS.
         * @param array not null
         */
        @Override
        public void setPositions(Array array) {
            ArgumentChecks.ensureNonNull(ATT_POSITION, array);
            ArgumentChecks.ensureNonNull("positions crs", array.getCoordinateReferenceSystem());
            this.positions = array;
            dataPoints.setAttribute(ATT_POSITION, array);
        }

        /**
         * @return standard normals attribute
         */
        @Override
        public Array getNormals() {
            return dataPoints.getAttribute(ATT_NORMAL);
        }

        @Override
        public void setNormals(Array array) {
            dataPoints.setAttribute(ATT_NORMAL, array);
        }

        /**
         * @return standard tangents attribute
         */
        @Override
        public Array getTangents() {
            return getAttribute(ATT_TANGENT);
        }

        @Override
        public void setTangents(Array array) {
            dataPoints.setAttribute(ATT_TANGENT, array);
        }

        /**
         * @return standard indexed color attribute
         */
        @Override
        public Array getColors(int index) {
            return getAttribute(ATT_COLOR + "_" + index);
        }

        @Override
        public void setColors(int index, Array array) {
            dataPoints.setAttribute(ATT_COLOR + "_" + index, array);
        }

        /**
         * @return standard indexed texture coordinate attribute
         */
        @Override
        public Array getTexCoords(int index) {
            return getAttribute(ATT_TEXCOORD + "_" + index);
        }

        @Override
        public void setTexCoords(int index, Array array) {
            dataPoints.setAttribute(ATT_TEXCOORD + "_" + index, array);
        }

        /**
         * @return standard indexed joints attribute
         */
        @Override
        public Array getJoints(int index) {
            return getAttribute(ATT_JOINTS + "_" + index);
        }

        @Override
        public void setJoints(int index, Array array) {
            dataPoints.setAttribute(ATT_JOINTS + "_" + index, array);
        }

        /**
         * @return standard indexed weights attribute
         */
        @Override
        public Array getWeights(int index) {
            return getAttribute(ATT_WEIGHTS + "_" + index);
        }

        @Override
        public void setWeights(int index, Array array) {
            dataPoints.setAttribute(ATT_WEIGHTS + "_" + index, array);
        }

        /**
         * Check geometry definition.
         */
        @Override
        public void validate() {
            Array positions = getPositions();
            if (positions == null) {
                throw new IllegalArgumentException("Positions attribute is undefined");
            }

            long size = -1;
            for (String attName : dataPoints.getAttributeNames()) {
                Array array = dataPoints.getAttribute(attName);
                validate(attName, array);
                if (size == -1) {
                    size = array.getLength();
                } else if (size != array.getLength()) {
                    throw new IllegalArgumentException("Attributes have different tuple array lengths.");
                }
            }
            if (index != null) {
                validate("index", index);

                //check no index value is greater the array size
                final Set<Long> usedIndexes = new HashSet<>();
                final Cursor cursor = index.cursor();
                while (cursor.next()) {
                    long i = (long) cursor.getSamples().get(0);
                    if (i < 0 || i >= size) throw new IllegalArgumentException("Index " + i + " is not in range 0:"+size);
                    usedIndexes.add(i);
                }

                final List<Long> unusedIndex = new ArrayList<>();
                for (long i = 0, n = positions.getLength(); i < n; i++) {
                    if (!usedIndexes.contains(i)) {
                        unusedIndex.add(i);
                    }
                }
                if (!unusedIndex.isEmpty()) {
                    //may not be a bug, tuple arrays may be shared by multiple primitives
                    LOGGER.log(Level.INFO, "Unused indexes {0}", Arrays.toString(unusedIndex.toArray()));
                }
            }

            //check index size type
            final long nbEntries;
            if (index != null) {
                nbEntries = index.getLength();
            } else {
                nbEntries = positions.getLength();
            }
            switch (type) {
                case POINTS :
                    if (nbEntries < 1) throw new IllegalArgumentException("Points index range should have a length of at least one");
                    break;
                case LINES :
                    if (nbEntries < 2) throw new IllegalArgumentException("Lines index range should have a length of at least two");
                    if ((nbEntries % 2) != 0) throw new IllegalArgumentException("Lines index range must be a factor of 2");
                    break;
                case LINE_STRIP :
                    if (nbEntries < 2) throw new IllegalArgumentException("Line strip index range should have a length of at least two");
                    break;
                case TRIANGLES :
                    if (nbEntries < 3) throw new IllegalArgumentException("Triangles index range should have a length of at least three");
                    if ((nbEntries % 3) != 0) throw new IllegalArgumentException("Triangles index range must be a factor of 3");
                    break;
                case TRIANGLE_FAN :
                    if (nbEntries < 3) throw new IllegalArgumentException("Triangle fan index range should have a length of at least three");
                    break;
                case TRIANGLE_STRIP :
                    if (nbEntries < 3) throw new IllegalArgumentException("Triangle strip index range should have a length of at least three");
                    break;
                case QUADS :
                    if (nbEntries < 4) throw new IllegalArgumentException("Quads index range should have a length of at least four");
                    if ((nbEntries % 4) != 0) throw new IllegalArgumentException("Quads index range must be a factor of 4");
                    break;
                default : //do nothing
                    break;
            }

            //check normals
            final Array normals = getNormals();
            if (normals != null) {
                for (long i = 0, n = normals.getLength(); i < n; i++) {
                    Vector normal = normals.get(i);
                    if (!normal.isFinite()) {
                        throw new IllegalArgumentException("Normal " + i + " is not finite. " + normal);
                    } else if ( Math.abs(normal.length() - 1.0) > 1e-6) {
                        throw new IllegalArgumentException("Normal " + i + " is not unitary. " + normal);
                    }
                }
            }

        }

        private void validate(String name, Array ta) {

            final long length = ta.getLength();
            for (long i = 0; i < length; i++) {
                if (!ta.get(i).isFinite()) {
                    throw new IllegalArgumentException("Found a NaN on attribute " + name +" at index "+ i);
                }
            }
        }

        /**
         * Get vertex at index.
         *
         * @param index vertex index.
         * @return Vertex
         */
        @Override
        public Vertex getVertex(long index) {
            return dataPoints.getPoint(Math.toIntExact(index));
        }

        /**
         * Create a deep copy of this primitive.
         *
         * Note : this method will clone all attributes.
         *
         * @return copied primitive
         */
        @Override
        public MeshPrimitive deepCopy() {
            final Abs copy = (Abs) create(type);

            for (String attName : dataPoints.getAttributeNames()) {
                copy.dataPoints.setAttribute(attName, dataPoints.getAttribute(attName).copy());
            }

            //copy index and ranges
            if (index != null) {
                copy.setIndex(index.copy());
            }
            copy.positions = copy.dataPoints.getAttribute(DataPointsType.ATT_POSITION);
            return copy;
        }

        /**
         * Set each vertex normal by computing the normal of the triangle
         * where it is used.
         * This method should not be used if vertices are shared by multiple
         * triangles or it will cause visual glitches.
         */
        @Override
        public void computeFaceNormals() {
            if (type == Type.TRIANGLES || type == Type.QUADS) {
                /*
                 * Positions are read in double precision: geocentric coordinates are millions of meters,
                 * in float precision the edges of small triangles would be mostly rounding noise.
                 * The not normalized cross products are accumulated, so each triangle contributes
                 * in proportion of its area, and degenerated triangles contribute nothing.
                 */
                final int[] idx = MeshPrimitiveIndexes.toTriangles(getIndex(), type).toArrayInt();
                final double[] xyz = getPositions().toArrayDouble();
                final int dim = getPositions().getDimension();
                final int size = xyz.length / dim;
                final double[] sum = new double[size * 3];
                final boolean[] used = new boolean[size];
                for (int i = 0; i + 2 < idx.length; i += 3) {
                    final int a = idx[i] * dim, b = idx[i+1] * dim, c = idx[i+2] * dim;
                    final double ux = xyz[b] - xyz[a], uy = xyz[b+1] - xyz[a+1], uz = xyz[b+2] - xyz[a+2];
                    final double vx = xyz[c] - xyz[a], vy = xyz[c+1] - xyz[a+1], vz = xyz[c+2] - xyz[a+2];
                    final double nx = uy*vz - uz*vy, ny = uz*vx - ux*vz, nz = ux*vy - uy*vx;
                    for (int k = 0; k < 3; k++) used[idx[i+k]] = true;
                    if (!Double.isFinite(nx + ny + nz) || (nx == 0 && ny == 0 && nz == 0)) {
                        //degenerated triangle, it has no normal
                        continue;
                    }
                    for (int k = 0; k < 3; k++) {
                        final int v = idx[i+k] * 3;
                        sum[v] += nx; sum[v+1] += ny; sum[v+2] += nz;
                    }
                }

                //normalize normals
                final float[] normals = new float[size * 3];
                for (int v = 0; v < size; v++) {
                    final double x = sum[v*3], y = sum[v*3+1], z = sum[v*3+2];
                    final double length = Math.sqrt(x*x + y*y + z*z);
                    if (length > 0 && Double.isFinite(length)) {
                        normals[v*3]   = (float) (x / length);
                        normals[v*3+1] = (float) (y / length);
                        normals[v*3+2] = (float) (z / length);
                    } else if (used[v]) {
                        //only used by degenerated triangles, any direction is as good
                        normals[v*3] = 1;
                    }
                }
                setNormals(NDArrays.of(getPositions().getSampleSystem(), normals));
            }
        }

        /**
         * Set each vertex normal by computing the normal of the triangle
         * where it is used.
         */
        @Override
        public void computeSmoothNormals() {

            final Array positions = getAttribute(ATT_POSITION);
            final Array normals = NDArrays.of(positions.getSampleSystem(), DataType.FLOAT, positions.getLength());

            //compute smooth normals
            final Cursor posCursor = positions.cursor();

            new MeshPrimitiveVisitor(this) {
                @Override
                protected void visit(Vertex vertex) {
                }

                @Override
                protected void visit(Triangle candidate) {
                    final DataPoints points = candidate.getExteriorRing().getDataPoints();
                    long idx0 = ((Vertex)points.getPoint(0)).getIndex();
                    long idx1 = ((Vertex)points.getPoint(1)).getIndex();
                    long idx2 = ((Vertex)points.getPoint(2)).getIndex();
                    if (idx0 == idx1 || idx0 == idx2 || idx1 == idx2) {
                        //flat triangle ignore it
                        return;
                    }
                    posCursor.moveTo(idx0);
                    final Vector pos0 = new Vector3D.Double(posCursor.getSamples());
                    posCursor.moveTo(idx1);
                    final Vector pos1 = new Vector3D.Double(posCursor.getSamples());
                    posCursor.moveTo(idx2);
                    final Vector pos2 = new Vector3D.Double(posCursor.getSamples());

                    if (fastEquals(pos0, pos1) || fastEquals(pos0, pos2) || fastEquals(pos1, pos2)) {
                        //flat triangle ignore it
                        return;
                    }

                    final Vector normal = Maths.calculateNormal(pos0, pos1, pos2);
                    if (normal.isFinite()) {
                        //we do this check to ignore bad or degenerated triangles
                        normals.set(idx0, normals.get(idx0).add(normal));
                        normals.set(idx1, normals.get(idx1).add(normal));
                        normals.set(idx2, normals.get(idx2).add(normal));
                    }
                }

                @Override
                protected void visit(LineString candidate) {
                    final DataPoints points = candidate.getDataPoints();
                    long idx0 = ((Vertex)points.getPoint(0)).getIndex();
                    long idx1 = ((Vertex)points.getPoint(1)).getIndex();
                    final Vector normal = Vector.of(0f,0f,1f);

                    normals.set(idx0, normals.get(idx0).add(normal));
                    normals.set(idx1, normals.get(idx1).add(normal));
                }

                @Override
                protected void visit(Point candidate) {
                    long idx0 = ((Vertex)candidate).getIndex();
                    final Vector normal = Vector.of(0f,0f,1f);
                    normals.set(idx0, normal);
                }

            }.visit();

            //normalize
            for (long i = 0, n = normals.getLength(); i < n; i++) {
                final Vector nor0 = normals.get(i).normalize();
                if (nor0.isFinite()) {
                    //we do this check to ignore bad or degenerated triangles
                    normals.set(i, nor0);
                }
            }

            setNormals(normals);
        }

        @Override
        public void computeTangents() {
            final Array positions = getAttribute(ATT_POSITION);
            final Array normals   = getNormals();
            final Array texCoords = getTexCoords(0);
            if (normals == null || texCoords == null) {
                throw new IllegalStateException("The tangents are computed from the normals and the first texture coordinates.");
            }
            final long size = positions.getLength();
            final Array tangents   = NDArrays.of(SampleSystem.ofSize(3), DataType.DOUBLE, size);
            final Array bitangents = NDArrays.of(SampleSystem.ofSize(3), DataType.DOUBLE, size);
            new MeshPrimitiveVisitor(this) {
                @Override
                protected void visit(Vertex vertex) {
                }

                @Override
                protected void visit(Triangle candidate) {
                    final DataPoints points = candidate.getExteriorRing().getDataPoints();
                    final long[] indices = new long[3];
                    for (int k = 0; k < 3; k++) {
                        indices[k] = ((Vertex) points.getPoint(k)).getIndex();
                    }
                    // Edges of the triangle and their differences of texture coordinates.
                    final Vector<?> origin = positions.get(indices[0]).copy(DataType.DOUBLE);
                    final Vector<?> e1 = positions.get(indices[1]).copy(DataType.DOUBLE).subtract(origin);
                    final Vector<?> e2 = positions.get(indices[2]).copy(DataType.DOUBLE).subtract(origin);
                    final Vector<?> uv0 = texCoords.get(indices[0]);
                    final Vector<?> uv1 = texCoords.get(indices[1]);
                    final Vector<?> uv2 = texCoords.get(indices[2]);
                    final double du1 = uv1.get(0) - uv0.get(0), dv1 = uv1.get(1) - uv0.get(1);
                    final double du2 = uv2.get(0) - uv0.get(0), dv2 = uv2.get(1) - uv0.get(1);
                    final double det = du1 * dv2 - du2 * dv1;
                    if (det == 0 || !Double.isFinite(det)) {
                        return;
                    }
                    final Vector<?> tangent   = e1.combine(dv2 / det, e2, -dv1 / det);
                    final Vector<?> bitangent = e2.combine(du1 / det, e1, -du2 / det);
                    for (final long index : indices) {
                        tangents.set(index, tangents.get(index).add(tangent));
                        bitangents.set(index, bitangents.get(index).add(bitangent));
                    }
                }

                @Override
                protected void visit(LineString candidate) {
                }

                @Override
                protected void visit(Point candidate) {
                }
            }.visit();

            final Array result = NDArrays.of(SampleSystem.ofSize(4), DataType.FLOAT, size);
            for (long i = 0; i < size; i++) {
                final Vector<?> normal = normals.get(i).copy(DataType.DOUBLE).normalize();
                if (!normal.isFinite()) {
                    result.set(i, Vector.of(1f, 0f, 0f, 1f));       // No normal, any tangent is as good.
                    continue;
                }
                // Gram-Schmidt: remove the part of the tangent along the normal.
                Vector<?> tangent = tangents.get(i).perpendicular(normal);
                if (!(tangent.length() > 0)) {
                    tangent = anyPerpendicular(normal);
                }
                tangent = tangent.normalize();
                final double handedness = (normal.cross(tangent).dot(bitangents.get(i)) < 0) ? -1 : 1;
                result.set(i, tangent.extend(handedness));
            }
            setTangents(result);
        }

        /**
         * Returns a vector perpendicular to the given unit normal: the coordinate axis the most perpendicular
         * to the normal, without its component along the normal.
         */
        private static Vector<?> anyPerpendicular(final Vector<?> normal) {
            int axis = 0;
            for (int i = 1; i < 3; i++) {
                if (Math.abs(normal.get(i)) < Math.abs(normal.get(axis))) axis = i;
            }
            final double[] unit = new double[3];
            unit[axis] = 1;
            return Vector.of(unit).perpendicular(normal);
        }

        private static boolean fastEquals(Vector t1, Vector t2) {
            return t1.get(0) == t2.get(0) && t1.get(1) == t2.get(1) && t1.get(2) == t2.get(2);
        }

        /**
         * Removes any duplicated vertice.
         * Compare operation is based on vertice position.
         *
         * Only the first duplicated vertex attributes are preserved.
         */
        @Override
        public void removeDuplicatesByPosition() {

            final List<String> attNames = dataPoints.getAttributeNames();
            final Map<String,List<Vector<?>>> atts = new HashMap<>();
            final List<Entry<List<Vector<?>>,Array>> mapping = new ArrayList<>();
            for (String attName : attNames) {
                final List<Vector<?>> lst = new ArrayList<>();
                atts.put(attName, lst);
                mapping.add(new AbstractMap.SimpleImmutableEntry<>(lst, dataPoints.getAttribute(attName)));
            }
            final List<Vector<?>> aNewAttribute = mapping.get(0).getKey();

            final Map<Vector, Integer> reindex = new HashMap<>();
            final Cursor cursorIdx = index.cursor();
            final Cursor cursorPos = getPositions().cursor();
            final List<Vector1D.Int> newIndex = new ArrayList<>();

            while (cursorIdx.next()) {
                int idx = (int) cursorIdx.getSamples().get(0);
                cursorPos.moveTo(idx);
                final Vector position = cursorPos.getSamples();

                int newIdx = aNewAttribute.size();
                Integer previous = reindex.putIfAbsent(position, newIdx);
                if (previous == null) {
                    //copy attributes
                    for (Entry<List<Vector<?>>,Array> entry : mapping) {
                        entry.getKey().add(entry.getValue().get(idx));
                    }
                    newIndex.add(Vector.of(newIdx));
                } else {
                    newIndex.add(Vector.of(previous));
                }
            }

            setIndex(NDArrays.of(newIndex, 1, index.getDataType()));

            //all attributes change length, they must be replaced together
            final Map<String,Array> rebuilt = new HashMap<>();
            for (String attName : attNames) {
                final Array model = dataPoints.getAttribute(attName);
                rebuilt.put(attName, NDArrays.of(atts.get(attName), model.getSampleSystem(), model.getDataType()));
            }
            dataPoints.setAttributes(rebuilt);
            positions = dataPoints.getAttribute(DataPointsType.ATT_POSITION);
        }

        @Override
        public int hashCode() {
            int hash = 7;
            hash = 23 * hash + Objects.hashCode(this.dataPoints);
            hash = 23 * hash + Objects.hashCode(this.index);
            hash = 23 * hash + Objects.hashCode(this.type);
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (obj == null) {
                return false;
            }
            if (getClass() != obj.getClass()) {
                return false;
            }
            final Abs other = (Abs) obj;
            if (!Objects.equals(this.dataPoints, other.dataPoints)) {
                return false;
            }
            if (!Objects.equals(this.index, other.index)) {
                return false;
            }
            if (this.type != other.type) {
                return false;
            }
            return true;
        }

        @Override
        public synchronized Map<String, Object> userProperties() {
            if (userProperties == null) {
                userProperties = new HashMap<>();
            }
            return userProperties;
        }
    }

    public static final class Sequence implements DataPoints {

        private final Abs primitive;
        public final int[] index;

        public Sequence(MeshPrimitive primitive, int[] index) {
            this.primitive = (Abs) primitive;
            this.index = index;
        }

        @Override
        public CoordinateReferenceSystem getCoordinateReferenceSystem() {
            return primitive.getCoordinateReferenceSystem();
        }

        @Override
        public void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
            throw new UnsupportedOperationException("Not supported.");
        }

        @Override
        public int size() {
            return index.length;
        }

        @Override
        public Point getPoint(int index) {
            return primitive.dataPoints.getPoint(this.index[index]);
        }

        @Override
        public Vector getPosition(int index) {
            return primitive.getPositions().get(this.index[index]);
        }

        @Override
        public Vector getAttribute(int index, String name) {
            return primitive.getAttribute(name).get(this.index[index]);
        }

        @Override
        public DataPointsType getType() {
            return primitive.getDataPointsType();
        }

        @Override
        public void setPosition(int index, Vector value) {
            primitive.getPositions().set(this.index[index], value);
        }

        @Override
        public void setAttribute(int index, String name, Vector value) {
            primitive.getAttribute(name).set(this.index[index], value);
        }

        @Override
        public NDRange getAttributeRange(String name) {
            return NDArrays.computeRange(NDArrays.subset(primitive.getAttribute(name),index));
        }
    }

    public static final class Points extends Abs implements GeometryCollection<Point>{
        public Points() {
            super(Type.POINTS);
        }

        public Points(ArrayDataPoints dp) {
            super(Type.POINTS, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        @Override
        public GeometryType getGeometryType() {
            return GeometryType.COLLECTION;
        }

        @Override
        public GeometryType getElementType() {
            return GeometryType.POINT;
        }

        @Override
        public int getNumGeometries() {
            long nb = (index == null) ? getPositions().getLength() : this.index.getLength();
            return Math.toIntExact(nb);
        }

        @Override
        public Point getGeometryN(int n) {
            final int[] indices = (index == null) ? new int[]{n} : index.toArrayInt(n, 1);
            return new Sequence(this, indices).getPoint(0);
        }

    }

    public static final class Lines extends Abs implements GeometryCollection<LineString> {
        public Lines() {
            super(Type.LINES);
        }

        public Lines(ArrayDataPoints dp) {
            super(Type.LINES, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        @Override
        public GeometryType getElementType() {
            return GeometryType.LINESTRING;
        }

        @Override
        public int getNumGeometries() {
            long nb = (index == null) ? getPositions().getLength() : this.index.getLength();
            return Math.toIntExact(nb / 2);
        }

        @Override
        public LineString getGeometryN(int n) {
            final int[] indices = (index == null) ? new int[]{n*2, n*2+1} : index.toArrayInt(n*2, 2);
            return GeometryFactory.DEFAULT.createLineString(new Sequence(this, indices));
        }

    }

    public static final class LineLoop extends Abs implements LineString {
        public LineLoop() {
            super(Type.LINE_LOOP);
        }
        public LineLoop(ArrayDataPoints dp) {
            super(Type.LINE_LOOP, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        /**
         * Returns the points of this line, in index order, the first point repeated at the end.
         */
        @Override
        public ArrayDataPoints getDataPoints() {
            return indexedDataPoints(true);
        }
    }

    public static final class LineStrip extends Abs implements LineString {
        public LineStrip() {
            super(Type.LINE_STRIP);
        }

        public LineStrip(ArrayDataPoints dp) {
            super(Type.LINE_STRIP, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        /**
         * Returns the points of this line, in index order.
         */
        @Override
        public ArrayDataPoints getDataPoints() {
            return indexedDataPoints(false);
        }
    }

    public static final class Triangles extends Abs implements TIN {
        public Triangles() {
            super(Type.TRIANGLES);
        }

        public Triangles(ArrayDataPoints dp) {
            super(Type.TRIANGLES, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        @Override
        public int getNumPatches() {
            long nb = (index == null) ? getPositions().getLength() : this.index.getLength();
            return Math.toIntExact(nb / 3);
        }

        @Override
        public Triangle getPatchN(int n) {
            int[] indices;
            if (index == null) {
                int o = n*3;
                indices = new int[]{o, o+1, o+2, o};
            } else {
                indices = index.toArrayInt(n*3, 3);
                indices = Arrays.copyOf(indices, 4);
                indices[3] = indices[0];
            }
            return GeometryFactory.DEFAULT.createTriangle(GeometryFactory.DEFAULT.createLinearRing(new Sequence(this, indices)));
        }
    }

    public static final class TriangleFan extends Abs implements TIN {
        public TriangleFan() {
            super(Type.TRIANGLE_FAN);
        }

        public TriangleFan(ArrayDataPoints dp) {
            super(Type.TRIANGLE_FAN, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        @Override
        public int getNumPatches() {
            long nb = (index == null) ? getPositions().getLength() : this.index.getLength();
            return Math.toIntExact(nb - 2);
        }

        @Override
        public Triangle getPatchN(int n) {
            final int[] indices = new int[4];
            if (index == null) {
                indices[0] = 0;
                indices[1] = 1 + n;
                indices[2] = 2 + n;
            } else {
                indices[0] = (int) index.get(0    ).get(0);
                indices[1] = (int) index.get(1 + n).get(0);
                indices[2] = (int) index.get(2 + n).get(0);
            }
                indices[3] = indices[0];
            return GeometryFactory.DEFAULT.createTriangle(GeometryFactory.DEFAULT.createLinearRing(new Sequence(this, indices)));
        }
    }

    public static final class TriangleStrip extends Abs implements TIN {
        public TriangleStrip() {
            super(Type.TRIANGLE_STRIP);
        }

        public TriangleStrip(ArrayDataPoints dp) {
            super(Type.TRIANGLE_STRIP, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        @Override
        public int getNumPatches() {
            long nb = (index == null) ? getPositions().getLength() : this.index.getLength();
            return Math.toIntExact(nb - 2);
        }

        @Override
        public Triangle getPatchN(int n) {
            final int[] indices = new int[4];
            if (index == null) {
                indices[0] = n    ;
                indices[1] = n + 1;
                indices[2] = n + 2;
            } else {
                indices[0] = (int) index.get(n    ).get(0);
                indices[1] = (int) index.get(n + 1).get(0);
                indices[2] = (int) index.get(n + 2).get(0);
            }

            //in triangle strip we must take care to reverse index
            //at every new point, otherwise we would have reverse winding
            //for each triangle
            if (n % 2 != 0) {
                int t = indices[0];
                indices[0] = indices[1];
                indices[1] = t;
            }
            indices[3] = indices[0];

            return GeometryFactory.DEFAULT.createTriangle(GeometryFactory.DEFAULT.createLinearRing(new Sequence(this, indices)));
        }
    }

    /**
     * Quadrilaterals made of four consecutive vertices of the index, or of the positions without index.
     *
     * <ul>
     *   <li>The vertices of a quadrilateral are in the order of its ring, not in the zigzag order of a triangle strip.</li>
     *   <li>The four vertices should be coplanar. Algorithms working on triangles split a quadrilateral
     *       (v₀, v₁, v₂, v₃) in the triangles (v₀, v₁, v₂) and (v₀, v₂, v₃).</li>
     * </ul>
     *
     * @see "ANARI 1.0 specification, quad geometry"
     */
    public static final class Quads extends Abs implements PolyhedralSurface<Polygon> {
        public Quads() {
            super(Type.QUADS);
        }

        public Quads(ArrayDataPoints dp) {
            super(Type.QUADS, dp);
        }

        /**
         * @return a Mesh is TESSELLATED
         */
        @Override
        public Representation getRepresentation() {
            return Representation.TESSELLATED;
        }

        @Override
        public int getNumPatches() {
            final long nb = (index == null) ? getPositions().getLength() : this.index.getLength();
            return Math.toIntExact(nb / 4);
        }

        /**
         * Returns the quadrilateral at the given index as a polygon without hole.
         */
        @Override
        public Polygon getPatchN(int n) {
            final int[] indices = new int[5];
            if (index == null) {
                for (int k = 0; k < 4; k++) indices[k] = n*4 + k;
            } else {
                System.arraycopy(index.toArrayInt(n*4, 4), 0, indices, 0, 4);
            }
            indices[4] = indices[0];
            return GeometryFactory.DEFAULT.createPolygon(GeometryFactory.DEFAULT.createLinearRing(new Sequence(this, indices)), List.of());
        }

        /**
         * Returns one level of Catmull-Clark subdivision of this mesh: each quadrilateral becomes four.
         * All attributes are kept, interpolated with the weights of the Catmull-Clark rules as defined by
         * {@link DataPointsType#getAttributeInterpolation(String)}. This mesh is not modified.
         *
         * <ul>
         *   <li>Vertices of same position are connected, whatever their index. Positions are therefore
         *       smooth across duplicated vertices, including in a mesh without index.</li>
         *   <li>Vertices of same position but different values of another attribute, such as a seam of
         *       texture coordinates, are a boundary for that attribute only.</li>
         *   <li>Boundary edges follow the boundary B-spline curve. A vertex of a single quadrilateral,
         *       or of an edge shared by more than two quadrilaterals, keeps its values.</li>
         *   <li>The result has the vertices of this mesh with their index unchanged, then one vertex per edge
         *       in order of first use, then one vertex per quadrilateral. Unused vertices are kept.</li>
         * </ul>
         *
         * @return the subdivided mesh, with four times as many quadrilaterals.
         *
         * @see "Catmull E., Clark J., Recursively generated B-spline surfaces on arbitrary topological meshes, Computer-Aided Design 10(6), 1978"
         */
        public Quads subdivide() {
            return new CatmullClark(this).subdivide();
        }
    }
}
