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
package org.apache.sis.geometries.operation;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.sis.geometries.Curve;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.Prism;
import org.apache.sis.geometries.Solid;
import org.apache.sis.geometries.Surface;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.curve.LinearRing;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.solid.Polyhedron;
import org.apache.sis.geometries.surface.CurvePolygon;
import org.apache.sis.geometries.surface.Polygon;
import org.apache.sis.geometries.surface.PolyhedralSurface;
import org.apache.sis.geometries.surface.TIN;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.Vector;


/**
 * Puts geometries in normal form, where the parts which have no intrinsic order are in a canonical order.
 * Two geometries made of the same parts and vertices then become structurally equal.
 *
 * <ul>
 *   <li>Each closed ring starts at its smallest vertex, comparing coordinates in axis order.
 *       Its closing vertex repeats the new first vertex.</li>
 *   <li>The holes of a polygon, the patches of a polyhedral surface, the faces and the interior shells
 *       of a polyhedron, the shells of a solid and the members of a collection are sorted by geometry
 *       type, then by the positions of their vertices.</li>
 *   <li>Directions are never changed, and the curves of a compound curve keep their order.</li>
 *   <li>Vertex attributes stay with their vertices.</li>
 *   <li>Mesh primitives and the geometries with nothing to reorder are returned as is.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 */
final class Normalize {
    /**
     * Orders geometries by type, then by the positions of their vertices, then by number of vertices.
     */
    private static final Comparator<Geometry> ORDER =
            Comparator.comparing(Geometry::getGeometryType).thenComparing(Geometry::getDataPoints, Normalize::compare);

    /**
     * Do not allow instantiation of this class.
     */
    private Normalize() {
    }

    /**
     * Returns the given geometry in normal form.
     */
    static Geometry normalize(final Geometry geometry) {
        if (geometry.isEmpty()) {
            return geometry;
        }
        final GeometryFactory f = GeometryFactory.DEFAULT;
        return switch (geometry) {
            case MeshPrimitive g    -> g;
            case LinearRing g       -> ring(g);
            case Polygon g          -> polygon(g);
            case CurvePolygon g     -> f.createCurvePolygon(curveRing(g.getExteriorRing()),
                                       g.getInteriorRings().stream().map(Normalize::curveRing).sorted(ORDER).toList());
            case TIN g              -> f.createTIN(g.getCoordinateReferenceSystem(), patches(g).toArray(Triangle[]::new));
            case PolyhedralSurface<?> g -> f.createPolyhedralSurface(g.getCoordinateReferenceSystem(), patches(g).toArray(Polygon[]::new));
            case Polyhedron g       -> f.createPolyhedron(shell(g.getExteriorShell()),
                                       g.getInteriorShells().stream().map(Normalize::shell).sorted(ORDER).toList());
            case Solid g            -> f.createSolid(members(g.getBoundary()).map(Surface.class::cast).toList());
            case Prism g            -> f.createPrism(normalize(g.getBase()), g.getExtrusionRange(), g.getExtrusionCrs());
            case GeometryCollection<?> g -> f.createGeometryCollection(g.getElementType(), g.getCoordinateReferenceSystem(),
                                       members(g).toArray(Geometry[]::new));
            default                 -> geometry;
        };
    }

    /**
     * Returns a polygon whose rings start at their smallest vertex, with sorted holes.
     */
    private static Polygon polygon(final Polygon polygon) {
        if (polygon.isEmpty()) {
            return polygon;
        }
        final LinearRing exterior = ring(polygon.getExteriorRing());
        if (polygon instanceof Triangle) {
            return GeometryFactory.DEFAULT.createTriangle(exterior);
        }
        return GeometryFactory.DEFAULT.createPolygon(exterior,
                polygon.getInteriorRings().stream().map(Normalize::ring).sorted(ORDER).toList());
    }

    /**
     * Returns a ring starting at its smallest vertex.
     */
    private static LinearRing ring(final LinearRing ring) {
        return GeometryFactory.DEFAULT.createLinearRing(rotate(ring.getDataPoints()));
    }

    /**
     * Returns a ring of a curve polygon starting at its smallest vertex, if it is a line string.
     */
    private static Curve curveRing(final Curve ring) {
        if (ring instanceof LinearRing r) {
            return ring(r);
        }
        if (ring instanceof LineString r && !(ring instanceof MeshPrimitive)) {
            return GeometryFactory.DEFAULT.createLineString(rotate(r.getDataPoints()));
        }
        return ring;
    }

    /**
     * Returns the normalized and sorted patches of a polyhedral surface.
     */
    private static Stream<Polygon> patches(final PolyhedralSurface<?> surface) {
        return IntStream.range(0, surface.getNumPatches()).mapToObj(surface::getPatchN).map(Normalize::polygon).sorted(ORDER);
    }

    /**
     * Returns a shell of a polyhedron with normalized and sorted faces.
     */
    private static GeometryCollection<Polygon> shell(final GeometryCollection<Polygon> shell) {
        return GeometryFactory.DEFAULT.createMultiPolygon(shell.getCoordinateReferenceSystem(),
                IntStream.range(0, shell.getNumGeometries()).mapToObj(shell::getGeometryN)
                        .map(Normalize::polygon).sorted(ORDER).toArray(Polygon[]::new));
    }

    /**
     * Returns the normalized and sorted members of a collection.
     */
    private static Stream<Geometry> members(final GeometryCollection<?> collection) {
        return IntStream.range(0, collection.getNumGeometries()).mapToObj(collection::getGeometryN)
                .map(Normalize::normalize).sorted(ORDER);
    }

    /**
     * Returns the vertices of a closed ring starting at its smallest vertex, the closing vertex repeating it.
     * The vertices of a ring which is not closed are returned unchanged.
     */
    private static DataPoints rotate(final DataPoints points) {
        final int n = points.size() - 1;
        if (n < 2 || !Arrays.equals(points.getPosition(0).toArrayDouble(), points.getPosition(n).toArrayDouble())) {
            return points;
        }
        int start = 0;
        for (int i = 1; i < n; i++) {
            if (compare(points.getPosition(i), points.getPosition(start)) < 0) {
                start = i;
            }
        }
        if (start == 0) {
            return points;
        }
        final int first = start;
        return points.subset(IntStream.rangeClosed(0, n).map((i) -> (first + i) % n).toArray());
    }

    /**
     * Compares the positions of two sequences of vertices in lexicographic order, then their lengths.
     */
    private static int compare(final DataPoints a, final DataPoints b) {
        final int n = Math.min(a.size(), b.size());
        for (int i = 0; i < n; i++) {
            final int c = compare(a.getPosition(i), b.getPosition(i));
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(a.size(), b.size());
    }

    /**
     * Compares two positions in lexicographic order of their coordinates, then their dimensions.
     */
    private static int compare(final Vector<?> a, final Vector<?> b) {
        final int n = Math.min(a.getDimension(), b.getDimension());
        for (int i = 0; i < n; i++) {
            final int c = Double.compare(a.get(i), b.get(i));
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(a.getDimension(), b.getDimension());
    }
}
