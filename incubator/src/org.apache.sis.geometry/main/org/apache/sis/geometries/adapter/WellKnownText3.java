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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.opengis.metadata.Identifier;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.crs.SingleCRS;
import org.opengis.util.FactoryException;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Curve;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.HyperPlane;
import org.apache.sis.geometries.Orientable;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.Prism;
import org.apache.sis.geometries.Solid;
import org.apache.sis.geometries.Surface;
import org.apache.sis.geometries.adapter.TextGeometry.Group;
import org.apache.sis.geometries.adapter.TextGeometry.Node;
import org.apache.sis.geometries.adapter.TextGeometry.Property;
import org.apache.sis.geometries.curve.CircularString;
import org.apache.sis.geometries.curve.CompoundCurve;
import org.apache.sis.geometries.curve.Geodesic;
import org.apache.sis.geometries.curve.Line;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.curve.LinearRing;
import org.apache.sis.geometries.curve.NurbCurve;
import org.apache.sis.geometries.curve.Ray;
import org.apache.sis.geometries.curve.Rhumb;
import org.apache.sis.geometries.internal.shared.ArrayDataPoints;
import org.apache.sis.geometries.internal.shared.DefaultLine;
import org.apache.sis.geometries.internal.shared.DefaultNurbCurve;
import org.apache.sis.geometries.internal.shared.DefaultNurbSurface;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.solid.Polyhedron;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.CurvePolygon;
import org.apache.sis.geometries.surface.Cylinder;
import org.apache.sis.geometries.surface.NurbSurface;
import org.apache.sis.geometries.surface.Polygon;
import org.apache.sis.geometries.surface.PolyhedralSurface;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.geometries.surface.TIN;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.io.wkt.WKTFormat;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;
import org.apache.sis.measure.NumberRange;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.IdentifiedObjects;
import org.apache.sis.util.ArgumentChecks;
import static org.apache.sis.geometries.adapter.TextGeometry.POSITION;


/**
 * Encoder and decoder of geometries in Well-Known Text 3, a columnar geometry text format.
 * The text is split into {@link TextGeometry} structures, which are converted to Apache SIS geometries.
 *
 * <ul>
 *   <li>The supported types are the core types, {@code GEODESIC}, {@code RHUMB}, {@code RAY}, {@code SPHERE},
 *       {@code CYLINDER}, {@code CAPSULE}, {@code HYPERPLANE}, unbounded {@code PLANE}, {@code PRISM}
 *       and the mesh primitives.</li>
 *   <li>An empty geometry is read as {@link org.apache.sis.geometries.Empty}, except a collection,
 *       and written as {@code G_GEOMETRY EMPTY}.</li>
 *   <li>Free geometry groups are ignored, and so are the properties other than
 *       {@code crs}, {@code scale}, {@code offset} and {@code normalized}.</li>
 *   <li>A column with {@code scale}, {@code offset} or {@code normalized} is read as {@code double}.
 *       Boolean columns are read as unsigned bytes. {@code u64} columns are not supported.</li>
 *   <li>Members are written with their own schema, never with an inherited one.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see "WellKnownText3.adoc"
 */
public final class WellKnownText3 {
    /**
     * Name of the type-defined vertex group of the radii of spheres, cylinders and capsules.
     */
    private static final String RADIUS = "RADIUS";

    /**
     * Name of the type-defined vertex group of the weights of the control points of rational B-splines.
     */
    private static final String WEIGHT = "WEIGHT";

    /**
     * Creates an encoder and decoder.
     */
    public WellKnownText3() {
    }

    /**
     * Returns the geometry of a text holding exactly one geometry.
     *
     * @param  text  the text to decode.
     * @return the decoded geometry.
     * @throws IllegalArgumentException if the text is malformed, does not hold one geometry,
     *         or holds a type which is not supported.
     */
    public Geometry decode(final String text) {
        final List<Geometry> geometries = decodeAll(text);
        if (geometries.size() != 1) {
            throw new IllegalArgumentException("Expected one geometry, found " + geometries.size() + '.');
        }
        return geometries.get(0);
    }

    /**
     * Returns the geometries of a text holding a sequence of geometries.
     *
     * @param  text  the text to decode.
     * @return the decoded geometries.
     * @throws IllegalArgumentException if the text is malformed or holds a type which is not supported.
     */
    public List<Geometry> decodeAll(final String text) {
        ArgumentChecks.ensureNonNull("text", text);
        final List<Geometry> geometries = new ArrayList<>();
        for (final TextGeometry g : TextGeometry.parse(text)) {
            geometries.add(toGeometry(g));
        }
        return geometries;
    }

    /**
     * Returns the text of a geometry.
     *
     * @param  geometry  the geometry to encode.
     * @return the geometry in Well-Known Text 3.
     * @throws IllegalArgumentException if the geometry, or one of its members, cannot be written.
     */
    public String encode(final Geometry geometry) {
        ArgumentChecks.ensureNonNull("geometry", geometry);
        return toText(geometry).toString();
    }

    // ////////////////////////////////////////////////////////////////////////
    // Decoding ///////////////////////////////////////////////////////////////
    // ////////////////////////////////////////////////////////////////////////

    /**
     * Converts a text structure to a geometry.
     *
     * @see "WellKnownText3.adoc section 12"
     */
    private static Geometry toGeometry(final TextGeometry g) {
        final GeometryFactory f = GeometryFactory.DEFAULT;
        if (g.type.equals("COLLECTION")) {
            return collection(g);
        }
        if (g.qualifier != null) {
            throw new IllegalArgumentException("G_" + g.type + " takes no qualifier.");
        }
        if (g.body == null) {
            final Map<String,Array> attributes = attributes(g, List.of(), 0);
            return attributes.isEmpty() ? f.createEmpty(Geometries.getUndefinedCRS(2))
                                        : f.createEmpty(f.createDataPoints(attributes).getType());
        }
        return switch (g.type) {
            case "POINT"             -> f.createPoint(points(g, g.body, 1));
            case "LINE"              -> new DefaultLine(points(g, g.body, 2));
            case "LINESTRING"        -> f.createLineString(points(g, g.body, 0));
            case "LINEARRING"        -> f.createLinearRing(points(g, g.body, 0));
            case "GEODESIC"          -> f.createGeodesic(points(g, g.body, 0));
            case "RHUMB"             -> f.createRhumb(points(g, g.body, 0));
            case "CIRCULARSTRING"    -> {
                final DataPoints points = points(g, g.body, 0);
                if (points.size() < 3 || points.size() % 2 == 0) {
                    throw new IllegalArgumentException("G_CIRCULARSTRING requires 2k + 1 vertices.");
                }
                yield f.createCircularString(points);
            }
            case "BBOX"              -> {
                final DataPoints corners = points(g, g.body, 2);
                final BBox box = new BBox(corners.getCoordinateReferenceSystem());
                for (int i = 0; i < corners.getDimension(); i++) {
                    box.setRange(i, corners.getPosition(0).get(i), corners.getPosition(1).get(i));
                }
                yield box;
            }
            case "POLYGON"           -> polygon(g, g.body);
            case "TRIANGLE"          -> triangle(g, g.body);
            case "POLYHEDRALSURFACE" -> f.createPolyhedralSurface(crs(g, List.of()), polygons(g, g.body));
            case "TIN"               -> f.createTIN(crs(g, List.of()), list(g.body).stream().map((n) -> triangle(g, n)).toArray(Triangle[]::new));
            case "POLYHEDRON"        -> polyhedron(g);
            case "COMPOUNDCURVE"     -> {
                final List<Curve> curves = members(g, Curve.class);
                yield f.createCompoundCurve(crs(g, curves), curves.toArray(Curve[]::new));
            }
            case "CURVEPOLYGON"      -> {
                final List<Curve> rings = members(g, Curve.class);
                yield f.createCurvePolygon(rings.get(0), new ArrayList<>(rings.subList(1, rings.size())));
            }
            case "SOLID"             -> f.createSolid(members(g, Surface.class));
            case "RAY"              -> f.createRay(points(g, g.body, 1), parameter(g, "DIRECTION"));
            case "HYPERPLANE"        -> f.createHyperPlane(points(g, g.body, 1), parameter(g, "NORMAL"));
            case "PLANE"             -> {
                if (g.group("SIZE") != null) throw new IllegalArgumentException("Bounded planes are not supported.");
                yield f.createPlane(points(g, g.body, 1), parameter(g, "NORMAL"));
            }
            case "SPHERE", "CYLINDER", "CAPSULE" -> roundShape(g);
            case "PRISM"             -> prism(g);
            case "POINTS", "LINES", "LINE_LOOP", "LINE_STRIP", "TRIANGLES", "TRIANGLE_FAN", "TRIANGLE_STRIP", "QUADS" -> mesh(g);
            case "BSPLINECURVE"      -> bsplineCurve(g);
            case "BSPLINESURFACE"    -> bsplineSurface(g);
            default -> throw new IllegalArgumentException("Unsupported geometry type: G_" + g.type + '.');
        };
    }

    /**
     * Converts a sphere, a cylinder or a capsule, whose radii are a type-defined vertex group.
     */
    private static Geometry roundShape(final TextGeometry g) {
        final GeometryFactory f = GeometryFactory.DEFAULT;
        final boolean sphere = g.type.equals("SPHERE");
        final Map<String,Array> attributes = attributes(g, vertexList(g.body), sphere ? 1 : 2);
        final Array radius = attributes.remove(RADIUS);
        if (radius == null) {
            throw new IllegalArgumentException("G_" + g.type + " requires the RADIUS vertex group.");
        }
        final DataPoints points = f.createDataPoints(attributes);
        final double bottom = radius.get(0).get(0);
        if (sphere) {
            return f.createSphere(points, bottom);
        }
        final double top = radius.get(1).get(0);
        if (g.type.equals("CAPSULE")) {
            final Capsule capsule = f.createCapsule(points);
            capsule.setRadiusBottom(bottom);
            capsule.setRadiusTop(top);
            return capsule;
        }
        final Array closed = geometryArray(g, "CLOSED");
        if (closed != null && closed.get(0).get(0) != 0) {
            throw new IllegalArgumentException("Closed cylinders are not supported.");
        }
        final Cylinder cylinder = f.createCylinder(points);
        cylinder.setRadiusBottom(bottom);
        cylinder.setRadiusTop(top);
        return cylinder;
    }

    /**
     * Converts a polygon from its ring list.
     */
    private static Polygon polygon(final TextGeometry g, final Node node) {
        final List<LinearRing> rings = rings(g, node);
        return GeometryFactory.DEFAULT.createPolygon(rings.get(0), new ArrayList<>(rings.subList(1, rings.size())));
    }

    /**
     * Converts a triangle from its ring list, which shall hold exactly one ring.
     */
    private static Triangle triangle(final TextGeometry g, final Node node) {
        final List<LinearRing> rings = rings(g, node);
        if (rings.size() != 1) {
            throw new IllegalArgumentException("A triangle has exactly one ring.");
        }
        return GeometryFactory.DEFAULT.createTriangle(rings.get(0));
    }

    /**
     * Converts the rings of a ring list.
     */
    private static List<LinearRing> rings(final TextGeometry g, final Node node) {
        final List<LinearRing> rings = new ArrayList<>();
        for (final Node ring : list(node)) {
            rings.add(GeometryFactory.DEFAULT.createLinearRing(points(g, ring, 0)));
        }
        return rings;
    }

    /**
     * Converts the polygons of a patch list.
     */
    private static Polygon[] polygons(final TextGeometry g, final Node node) {
        return list(node).stream().map((n) -> polygon(g, n)).toArray(Polygon[]::new);
    }

    /**
     * Converts a polyhedron from its shell list.
     */
    private static Polyhedron polyhedron(final TextGeometry g) {
        final CoordinateReferenceSystem crs = crs(g, List.of());
        final List<GeometryCollection<Polygon>> shells = new ArrayList<>();
        for (final Node shell : list(g.body)) {
            shells.add(GeometryFactory.DEFAULT.createMultiPolygon(crs, polygons(g, shell)));
        }
        return GeometryFactory.DEFAULT.createPolyhedron(shells.get(0), new ArrayList<>(shells.subList(1, shells.size())));
    }

    /**
     * Converts a collection: a vertex list for the element type {@code POINT}, a member list otherwise.
     */
    private static Geometry collection(final TextGeometry g) {
        final GeometryFactory f = GeometryFactory.DEFAULT;
        final GeometryType elementType = elementType(g.qualifier);
        if (g.body == null) {
            return f.createGeometryCollection(elementType, crs(g, List.of()));
        }
        if (elementType == GeometryType.POINT) {
            return f.createMultiPoint(points(g, g.body, 0));
        }
        final List<Geometry> members = members(g, Geometry.class);
        for (final Geometry member : members) {
            if (!elementType.isAssignableFrom(member.getGeometryType())) {
                throw new IllegalArgumentException("G_COLLECTION " + g.qualifier + " cannot contain " + member.getGeometryType() + '.');
            }
        }
        return f.createGeometryCollection(elementType, crs(g, members), members.toArray(Geometry[]::new));
    }

    /**
     * Converts a prism from its base geometry and its extrusion range.
     */
    private static Prism prism(final TextGeometry g) {
        final List<Geometry> base = members(g, Geometry.class);
        if (base.size() != 1) {
            throw new IllegalArgumentException("G_PRISM requires exactly one member.");
        }
        final Vector<?> range = parameter(g, "RANGE");
        final CoordinateReferenceSystem crs = groupCRS(g, "RANGE");
        if (crs != null && !(crs instanceof SingleCRS)) {
            throw new IllegalArgumentException("The CRS of RANGE shall have one axis.");
        }
        return GeometryFactory.DEFAULT.createPrism(base.get(0), NumberRange.create(range.get(0), true, range.get(1), true), (SingleCRS) crs);
    }

    /**
     * Converts a mesh primitive, whose optional index array is a type-defined geometry group.
     */
    private static MeshPrimitive mesh(final TextGeometry g) {
        final DataPoints points = points(g, g.body, 0);
        final MeshPrimitive mesh = MeshPrimitive.create(MeshPrimitive.Type.valueOf(g.type), (ArrayDataPoints) points);
        final Array index = geometryArray(g, "INDEX");
        final long count = (index != null) ? index.getLength() : points.size();
        if ((g.type.equals("LINES") && count % 2 != 0) || (g.type.equals("TRIANGLES") && count % 3 != 0)
                || (g.type.equals("QUADS") && count % 4 != 0))
        {
            throw new IllegalArgumentException("Invalid number of vertices for G_" + g.type + '.');
        }
        if (index != null) {
            for (final double i : index.toArrayDouble()) {
                if (!(i >= 0 && i < points.size())) throw new IllegalArgumentException("Index out of range: " + i);
            }
            mesh.setIndex(index);
        }
        return mesh;
    }

    /**
     * Converts a B-spline curve, rational when it has weights.
     *
     * @see "WellKnownText3.adoc section G_BSPLINECURVE"
     */
    private static NurbCurve bsplineCurve(final TextGeometry g) {
        final Map<String,Array> attributes = attributes(g, vertexList(g.body), 0);
        final double[] weights = weights(attributes);
        final DataPoints points = GeometryFactory.DEFAULT.createDataPoints(attributes);
        final int n = Math.toIntExact(points.size());
        final int degree = integers(g, "DEGREE", 1)[0];
        if (degree < 1 || n < degree + 1) {
            throw new IllegalArgumentException("G_BSPLINECURVE requires a degree d ≥ 1 and at least d + 1 control points.");
        }
        return GeometryFactory.DEFAULT.createNurbCurve(points, (weights != null) ? weights : ones(n), knots(g, "KNOT", n, degree), degree);
    }

    /**
     * Converts a B-spline surface, rational when it has weights.
     * The attributes of the control points other than the weights, such as texture coordinates, are kept.
     *
     * @see "WellKnownText3.adoc section G_BSPLINESURFACE"
     */
    private static NurbSurface bsplineSurface(final TextGeometry g) {
        final Map<String,Array> attributes = attributes(g, vertexList(g.body), 0);
        final double[] weights = weights(attributes);
        final DataPoints points = GeometryFactory.DEFAULT.createDataPoints(attributes);
        final int[] grid = integers(g, "GRID", 2);
        final int[] degree = integers(g, "DEGREE", 2);
        if (grid[0] < 1 || grid[1] < 1 || (long) grid[0] * grid[1] != points.size()) {
            throw new IllegalArgumentException("G_BSPLINESURFACE requires rows × columns control points.");
        }
        if (degree[0] != degree[1]) {
            throw new IllegalArgumentException("B-spline surfaces of different degrees along u and v are not supported.");
        }
        if (degree[0] < 1 || grid[0] < degree[0] + 1 || grid[1] < degree[0] + 1) {
            throw new IllegalArgumentException("G_BSPLINESURFACE requires a degree d ≥ 1 and at least d + 1 rows and columns.");
        }
        return new DefaultNurbSurface(points, grid[0], grid[1], weights,
                knots(g, "KNOTU", grid[1], degree[0]), knots(g, "KNOTV", grid[0], degree[0]), degree[0]);
    }

    /**
     * Removes the weights from the attributes of a B-spline and returns them,
     * or returns {@code null} if there is no weight.
     */
    private static double[] weights(final Map<String,Array> attributes) {
        final Array weights = attributes.remove(WEIGHT);
        if (weights == null) {
            return null;
        }
        if (weights.getDimension() != 1) {
            throw new IllegalArgumentException("The WEIGHT group shall have one component.");
        }
        final double[] values = weights.toArrayDouble();
        for (final double w : values) {
            if (!(w > 0)) throw new IllegalArgumentException("The weights shall be positive: " + w);
        }
        return values;
    }

    /**
     * Returns an array of {@code n} weights of 1.
     */
    private static double[] ones(final int n) {
        final double[] values = new double[n];
        Arrays.fill(values, 1);
        return values;
    }

    /**
     * Returns the integers of the first tuple of a required geometry group of the given number of components.
     */
    private static int[] integers(final TextGeometry g, final String name, final int count) {
        final Array values = geometryArray(g, name);
        if (values == null || values.getLength() != 1 || values.getDimension() != count) {
            throw new IllegalArgumentException("G_" + g.type + " requires the " + name + " group of one tuple of " + count + " integers.");
        }
        final double[] v = values.toArrayDouble();
        final int[] result = new int[count];
        for (int i = 0; i < count; i++) {
            result[i] = (int) v[i];
            if (result[i] != v[i]) throw new IllegalArgumentException("The " + name + " group shall hold integers.");
        }
        return result;
    }

    /**
     * Returns the knots of a B-spline of {@code n} control points, or the clamped uniform knots if the group is absent.
     */
    private static double[] knots(final TextGeometry g, final String name, final int n, final int degree) {
        final Array values = geometryArray(g, name);
        if (values == null) {
            final double[] knots = new double[n + degree + 1];
            for (int j = 1; j < n - degree; j++) {
                knots[degree + j] = j / (double) (n - degree);
            }
            Arrays.fill(knots, n, knots.length, 1);
            return knots;
        }
        if (values.getDimension() != 1 || values.getLength() != n + degree + 1) {
            throw new IllegalArgumentException("The " + name + " group shall hold " + (n + degree + 1) + " knots.");
        }
        final double[] knots = values.toArrayDouble();
        for (int i = 1; i < knots.length; i++) {
            if (!(knots[i] >= knots[i - 1])) throw new IllegalArgumentException("The knots shall not decrease.");
        }
        return knots;
    }

    /**
     * Converts the member geometries of a member list.
     */
    private static <T> List<T> members(final TextGeometry g, final Class<T> type) {
        final List<T> members = new ArrayList<>();
        for (final Node node : list(g.body)) {
            final Geometry member = (node.geometry() != null) ? toGeometry(node.geometry()) : null;
            if (!type.isInstance(member)) {
                throw new IllegalArgumentException("Invalid member in G_" + g.type + '.');
            }
            members.add(type.cast(member));
        }
        return members;
    }

    /**
     * Returns the items of a parenthesized list.
     */
    private static List<Node> list(final Node node) {
        if (node.children() == null) {
            throw new IllegalArgumentException("Expected a parenthesized list.");
        }
        return node.children();
    }

    /**
     * Returns the arrays of a vertex list.
     */
    private static List<Array> vertexList(final Node node) {
        if (node.arrays() == null) {
            throw new IllegalArgumentException("Expected a vertex list.");
        }
        return node.arrays();
    }

    /**
     * Converts a vertex list to data points of the given size, or of any size if {@code count} is 0.
     */
    private static DataPoints points(final TextGeometry g, final Node node, final int count) {
        return GeometryFactory.DEFAULT.createDataPoints(attributes(g, vertexList(node), count));
    }

    /**
     * Converts the arrays of a vertex list to attributes, the position group being renamed.
     * An empty list of arrays gives attributes of no tuple.
     */
    private static Map<String,Array> attributes(final TextGeometry g, final List<Array> arrays, final int count) {
        long n = 0;
        for (final Array array : arrays) {
            n = Math.max(n, array.getLength());
        }
        if (count != 0 && n != count) {
            throw new IllegalArgumentException("G_" + g.type + " requires " + count + " vertices, found " + n + '.');
        }
        final Map<String,Array> attributes = new LinkedHashMap<>();
        for (int i = 0; i < g.vertexGroups.size(); i++) {
            final Group group = g.vertexGroups.get(i);
            final Array stored = arrays.isEmpty() ? group.toArray(new long[0]) : arrays.get(i);
            final String name = attributeName(group.name());
            if (attributes.put(name, values(g, group, stored, Math.toIntExact(n))) != null) {
                throw new IllegalArgumentException("Duplicated attribute: " + name);
            }
        }
        return attributes;
    }

    /**
     * Returns the attribute name of a vertex group: the SIS name for the positions, the group name otherwise.
     */
    private static String attributeName(final String group) {
        return group.equals(POSITION) ? DataPointsType.ATT_POSITION : group;
    }

    /**
     * Returns the values of a geometry group, or {@code null} if the schema does not declare it.
     */
    private static Array geometryArray(final TextGeometry g, final String name) {
        final Array stored = g.geometryArray(name);
        return (stored == null) ? null : values(g, g.group(name), stored, Math.toIntExact(stored.getLength()));
    }

    /**
     * Returns the actual values of a group of {@code n} tuples, in the sample system of the group.
     */
    private static Array values(final TextGeometry g, final Group group, final Array stored, final int n) {
        if (group.type().equals("u64")) {
            throw new IllegalArgumentException("Unsupported column type: u64.");
        }
        final Array values = g.values(group, stored, n);
        values.setSampleSystem(sampleSystem(g, group));
        return values;
    }

    /**
     * Returns the first tuple of a required geometry group.
     */
    private static Vector<?> parameter(final TextGeometry g, final String name) {
        final Array values = geometryArray(g, name);
        if (values == null) {
            throw new IllegalArgumentException("G_" + g.type + " requires the " + name + " group.");
        }
        return values.get(0);
    }

    /**
     * Returns the sample system of a group, with the CRS of its {@code crs} property if any.
     */
    private static SampleSystem sampleSystem(final TextGeometry g, final Group group) {
        final CoordinateReferenceSystem crs = groupCRS(g, group.name());
        if (crs != null) {
            final int dimension = crs.getCoordinateSystem().getDimension();
            if (dimension == group.size()) return SampleSystem.of(crs);
            if (dimension != 1) {
                throw new IllegalArgumentException("The CRS of " + group.name() + " does not have " + group.size() + " axes.");
            }
        }
        return group.name().equals(POSITION) ? SampleSystem.of(Geometries.getUndefinedCRS(group.size()))
                                             : SampleSystem.ofSize(group.size());
    }

    /**
     * Returns the CRS of the positions, or of the first member if the geometry has no position group.
     */
    private static CoordinateReferenceSystem crs(final TextGeometry g, final List<? extends Geometry> members) {
        if (g.hasVertexGroup(POSITION)) {
            return sampleSystem(g, g.group(POSITION)).getCoordinateReferenceSystem();
        }
        return members.isEmpty() ? Geometries.getUndefinedCRS(2) : members.get(0).getCoordinateReferenceSystem();
    }

    /**
     * Returns the CRS given by the {@code crs} property of a group, or {@code null}.
     */
    private static CoordinateReferenceSystem groupCRS(final TextGeometry g, final String group) {
        final Object code = g.property(group, -1, "crs");
        if (code == null) {
            return null;
        }
        try {
            final String text = (String) code;
            return (text.indexOf('[') >= 0) ? CRS.fromWKT(text) : CRS.forCode(text);
        } catch (FactoryException e) {
            throw new IllegalArgumentException("Cannot resolve the CRS " + code + '.', e);
        }
    }

    /**
     * Returns the element type of a collection.
     */
    private static GeometryType elementType(final String qualifier) {
        if (qualifier == null) {
            return GeometryType.GEOMETRY;
        }
        return switch (qualifier) {
            case "MESH", "POINTS", "LINES", "LINE_LOOP", "LINE_STRIP", "TRIANGLES", "TRIANGLE_FAN", "TRIANGLE_STRIP", "QUADS" -> GeometryType.GEOMETRY;
            case "FRUSTUM" -> GeometryType.FRUSTRUM;
            default -> GeometryType.valueOf(qualifier);
        };
    }

    // ////////////////////////////////////////////////////////////////////////
    // Encoding ///////////////////////////////////////////////////////////////
    // ////////////////////////////////////////////////////////////////////////

    /**
     * Converts a geometry to a text structure.
     *
     * @see "WellKnownText3.adoc section 12"
     */
    private static TextGeometry toText(final Geometry geometry) {
        return switch (geometry) {
            case Orientable g when g.getOrientationSign() == Orientable.Sign.NEGATIVE -> toText(g.getReverse());
            case BBox g -> bbox(g);
            case GeometryCollection<?> g when !(g instanceof MeshPrimitive) -> collection(g);
            case Geometry g when g.isEmpty() -> header("GEOMETRY", null, g.getDataPointsType());
            case MeshPrimitive g -> {
                final TextGeometry t = vertexList(g.getType().name(), null, g.getDataPoints());
                yield (g.getIndex() != null) ? parameter(t, "INDEX", g.getIndex()) : t;
            }
            case NurbSurface g    -> bsplineSurface(g);
            case NurbCurve g      -> bsplineCurve(g);
            case Point g          -> vertexList("POINT", null, g.getDataPoints());
            case Line g           -> vertexList("LINE", null, g.getDataPoints());
            case LinearRing g     -> vertexList("LINEARRING", null, g.getDataPoints());
            case LineString g     -> vertexList("LINESTRING", null, g.getDataPoints());
            case CircularString g -> vertexList("CIRCULARSTRING", null, g.getDataPoints());
            case Geodesic g       -> vertexList("GEODESIC", null, g.getDataPoints());
            case Rhumb g          -> vertexList("RHUMB", null, g.getDataPoints());
            case Ray g            -> parameter(vertexList("RAY", null, g.getDataPoints()), "DIRECTION", g.getDirection());
            case HyperPlane g     -> parameter(vertexList("HYPERPLANE", null, g.getDataPoints()), "NORMAL", g.getNormal());
            case Plane g when Double.isNaN(g.getSizeX()) && Double.isNaN(g.getSizeZ())
                                  -> parameter(vertexList("PLANE", null, g.getDataPoints()), "NORMAL", g.getNormal());
            case Sphere g         -> radius(vertexList("SPHERE", null, g.getDataPoints()), g.getRadius(), g.getRadius());
            case Cylinder g       -> radius(vertexList("CYLINDER", null, g.getDataPoints()), g.getRadiusBottom(), g.getRadiusTop());
            case Capsule g        -> radius(vertexList("CAPSULE", null, g.getDataPoints()), g.getRadiusBottom(), g.getRadiusTop());
            case CompoundCurve g  -> members("COMPOUNDCURVE", null, IntStream.range(0, g.getNumCurves()).mapToObj(g::getCurveN).toList());
            case Polygon g        -> rings(g instanceof Triangle ? "TRIANGLE" : "POLYGON", g);
            case CurvePolygon g   -> members("CURVEPOLYGON", null, Stream.concat(Stream.of(g.getExteriorRing()), g.getInteriorRings().stream()).toList());
            case PolyhedralSurface<?> g -> patches(g instanceof TIN ? "TIN" : "POLYHEDRALSURFACE", g);
            case Polyhedron g     -> polyhedron(g);
            case Solid g          -> members("SOLID", null, geometries(g.getBoundary()));
            case Prism g          -> {
                final NumberRange<?> range = g.getExtrusionRange();
                final TextGeometry t = parameter(members("PRISM", null, List.of(g.getBase())), "RANGE",
                                                 NDArrays.of(2, range.getMinDouble(), range.getMaxDouble()));
                addCRS(t, "RANGE", g.getExtrusionCrs());
                yield t;
            }
            default -> throw new IllegalArgumentException("Unsupported geometry: " + geometry.getClass().getSimpleName() + '.');
        };
    }

    /**
     * Converts a B-spline curve to a vertex list with its weights, knots and degree.
     */
    private static TextGeometry bsplineCurve(final NurbCurve curve) {
        final TextGeometry t = vertexList("BSPLINECURVE", null, curve.getDataPoints());
        if (curve instanceof DefaultNurbCurve c) {
            addWeights(t, c.getWeights());
        }
        parameter(t, "KNOT", NDArrays.of(1, curve.getKnots()));
        return parameter(t, "DEGREE", NDArrays.of(1, new int[] {curve.getDegree()}));
    }

    /**
     * Converts a B-spline surface to a vertex list with its weights, grid size, degrees and knots.
     */
    private static TextGeometry bsplineSurface(final NurbSurface surface) {
        final DefaultNurbSurface s = (DefaultNurbSurface) surface;
        final double[][] w = s.getWeights();                   // [u][v]
        final int columns = w.length, rows = w[0].length;
        final double[] weights = new double[rows * columns];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                weights[r * columns + c] = w[c][r];
            }
        }
        final TextGeometry t = vertexList("BSPLINESURFACE", null, s.getDataPoints());
        addWeights(t, weights);
        final List<double[]> knots = s.getKnots();
        parameter(t, "GRID", NDArrays.of(2, new int[] {rows, columns}));
        parameter(t, "DEGREE", NDArrays.of(2, new int[] {s.getDegree(), s.getDegree()}));
        parameter(t, "KNOTU", NDArrays.of(1, knots.get(0)));
        return parameter(t, "KNOTV", NDArrays.of(1, knots.get(1)));
    }

    /**
     * Adds the weight vertex group, unless there is no weight or they are all equal (polynomial spline).
     */
    private static void addWeights(final TextGeometry t, final double[] weights) {
        if (weights != null && Arrays.stream(weights).anyMatch((w) -> w != weights[0])) {
            t.vertexGroups.add(new Group(WEIGHT, false, 1, "f64"));
            t.body.arrays().add(NDArrays.of(1, weights));
        }
    }

    /**
     * Converts a bounding box to a vertex list of two corners.
     */
    private static TextGeometry bbox(final BBox box) {
        final int dimension = box.getDimension();
        final TextGeometry t = new TextGeometry("BBOX", null);
        t.vertexGroups.add(new Group(POSITION, false, dimension, "f64"));
        addCRS(t, POSITION, box.getCoordinateReferenceSystem());
        final double[] corners = new double[2 * dimension];
        for (int i = 0; i < dimension; i++) {
            corners[i] = box.getLower(i);
            corners[i + dimension] = box.getUpper(i);
        }
        t.body = new Node(List.of(NDArrays.of(dimension, corners)), null, null);
        return t;
    }

    /**
     * Converts a collection: a vertex list for the element type {@code POINT}, a member list otherwise.
     */
    private static TextGeometry collection(final GeometryCollection<?> collection) {
        final String qualifier = switch (collection.getElementType()) {
            case GEOMETRY, EMPTY -> null;
            case FRUSTRUM        -> "FRUSTUM";
            case NURBSCURVE      -> "BSPLINECURVE";
            case NURBSSURFACE    -> "BSPLINESURFACE";
            case SPLINECURVE     -> "CURVE";
            default              -> collection.getElementType().name();
        };
        final boolean points = "POINT".equals(qualifier);
        if (collection.isEmpty()) {
            return header("COLLECTION", qualifier, points ? collection.getDataPointsType() : null);
        }
        if (points) {
            return vertexList("COLLECTION", qualifier, collection.getDataPoints());
        }
        return members("COLLECTION", qualifier, geometries(collection));
    }

    /**
     * Converts a polygon to a ring list.
     */
    private static TextGeometry rings(final String type, final Polygon polygon) {
        final TextGeometry t = header(type, null, polygon.getExteriorRing().getDataPoints().getType());
        t.body = ringList(t, polygon);
        return t;
    }

    /**
     * Converts a polyhedral surface to a patch list.
     */
    private static TextGeometry patches(final String type, final PolyhedralSurface<?> surface) {
        final TextGeometry t = header(type, null, surface.getPatchN(0).getExteriorRing().getDataPoints().getType());
        t.body = patchList(t, IntStream.range(0, surface.getNumPatches()).mapToObj(surface::getPatchN).toList());
        return t;
    }

    /**
     * Converts a polyhedron to a shell list.
     */
    private static TextGeometry polyhedron(final Polyhedron polyhedron) {
        final List<GeometryCollection<Polygon>> shells = Stream.concat(Stream.of(polyhedron.getExteriorShell()), polyhedron.getInteriorShells().stream()).toList();
        final TextGeometry t = header("POLYHEDRON", null, shells.get(0).getGeometryN(0).getExteriorRing().getDataPoints().getType());
        t.body = new Node(null, shells.stream().map((shell) -> patchList(t, geometries(shell))).toList(), null);
        return t;
    }

    /**
     * Returns the ring list of a polygon, in the schema of the given text geometry.
     */
    private static Node ringList(final TextGeometry t, final Polygon polygon) {
        return new Node(null, Stream.concat(Stream.of(polygon.getExteriorRing()), polygon.getInteriorRings().stream())
                .map((ring) -> new Node(arrays(t, ring.getDataPoints()), null, null)).toList(), null);
    }

    /**
     * Returns the patch list of the given polygons, in the schema of the given text geometry.
     */
    private static Node patchList(final TextGeometry t, final List<? extends Polygon> patches) {
        return new Node(null, patches.stream().map((patch) -> ringList(t, patch)).toList(), null);
    }

    /**
     * Converts members to a member list, each member with its own schema.
     */
    private static TextGeometry members(final String type, final String qualifier, final List<? extends Geometry> members) {
        final TextGeometry t = new TextGeometry(type, qualifier);
        t.body = new Node(null, members.stream().map((member) -> new Node(null, null, toText(member))).toList(), null);
        return t;
    }

    /**
     * Returns the members of a collection.
     */
    private static <T extends Geometry> List<T> geometries(final GeometryCollection<T> collection) {
        return IntStream.range(0, collection.getNumGeometries()).mapToObj(collection::getGeometryN).toList();
    }

    /**
     * Converts data points to a vertex list.
     */
    private static TextGeometry vertexList(final String type, final String qualifier, final DataPoints points) {
        final TextGeometry t = header(type, qualifier, points.getType());
        t.body = new Node(arrays(t, points), null, null);
        return t;
    }

    /**
     * Creates a text geometry with no body, whose vertex groups are the given attributes.
     */
    private static TextGeometry header(final String type, final String qualifier, final DataPointsType attributes) {
        final TextGeometry t = new TextGeometry(type, qualifier);
        if (attributes != null) {
            final List<String> names = new ArrayList<>(attributes.getAttributeNames());
            if (names.remove(DataPointsType.ATT_POSITION)) {
                names.add(0, DataPointsType.ATT_POSITION);
            }
            for (final String name : names) {
                final String group = name.equals(DataPointsType.ATT_POSITION) ? POSITION : name;
                if (!TextGeometry.NAME.matcher(group).matches()) {
                    throw new IllegalArgumentException("Attribute name cannot be written: " + name);
                }
                final SampleSystem system = attributes.getAttributeSystem(name);
                t.vertexGroups.add(new Group(group, false, system.getSize(), Group.columnType(attributes.getAttributeType(name))));
                addCRS(t, group, system.getCoordinateReferenceSystem());
            }
        }
        return t;
    }

    /**
     * Returns the attribute arrays of data points, in the order of the vertex groups of the given text geometry.
     */
    private static List<Array> arrays(final TextGeometry t, final DataPoints points) {
        final List<String> names = points.getType().getAttributeNames();
        final List<Array> arrays = new ArrayList<>();
        for (final Group group : t.vertexGroups) {
            final String name = attributeName(group.name());
            if (!names.contains(name)) {
                throw new IllegalArgumentException("The parts of the geometry do not have the same attributes.");
            }
            arrays.add(points.getAttributeArray(name));
        }
        return arrays;
    }

    /**
     * Adds a geometry group of one tuple.
     */
    private static TextGeometry parameter(final TextGeometry t, final String name, final Vector<?> value) {
        return parameter(t, name, NDArrays.of(value.getDimension(), value.toArrayDouble()));
    }

    /**
     * Adds a geometry group.
     */
    private static TextGeometry parameter(final TextGeometry t, final String name, final Array values) {
        t.geometryGroups.add(new Group(name, false, values.getDimension(), Group.columnType(values.getDataType())));
        t.geometryArrays.add(values);
        return t;
    }

    /**
     * Adds the radius vertex group, as a constant when both radii are equal.
     */
    private static TextGeometry radius(final TextGeometry t, final double bottom, final double top) {
        t.vertexGroups.add(new Group(RADIUS, false, 1, "f64"));
        t.body.arrays().add(NDArrays.of(1, (bottom == top) ? new double[] {bottom} : new double[] {bottom, top}));
        return t;
    }

    /**
     * Adds the {@code crs} property of a group, unless the CRS is null or undefined.
     */
    private static void addCRS(final TextGeometry t, final String group, final CoordinateReferenceSystem crs) {
        if (crs != null && !Geometries.isUndefined(crs)) {
            t.properties.add(new Property(group, "crs", code(crs)));
        }
    }

    /**
     * Returns the authority code of a CRS, or its WKT if it has none.
     */
    private static String code(final CoordinateReferenceSystem crs) {
        final Identifier id = IdentifiedObjects.getIdentifier(crs, null);
        if (id != null) {
            return IdentifiedObjects.toString(id);
        }
        final WKTFormat format = new WKTFormat();
        format.setIndentation(WKTFormat.SINGLE_LINE);
        return format.format(crs);
    }
}
