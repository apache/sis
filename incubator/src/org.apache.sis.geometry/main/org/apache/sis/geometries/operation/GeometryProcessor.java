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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import javax.measure.Quantity;
import static org.opengis.annotation.Specification.ISO_19107;
import org.opengis.annotation.UML;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.util.FactoryException;
import org.apache.sis.geometries.BBox;
import org.apache.sis.geometries.Curve;
import org.apache.sis.geometries.DE9IM;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.HyperPlane;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.OBBox;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.Prism;
import org.apache.sis.geometries.Representation;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.curve.LinearRing;
import org.apache.sis.geometries.curve.OffsetCurve;
import org.apache.sis.geometries.curve.Ray;
import org.apache.sis.geometries.cs.Bearing;
import org.apache.sis.geometries.internal.shared.ArrayDataPoints;
import org.apache.sis.geometries.internal.shared.Vertex;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.mesh.MeshPrimitiveVisitor;
import org.apache.sis.geometries.solid.Polyhedron;
import org.apache.sis.geometries.surface.BSplineSurface;
import org.apache.sis.geometries.surface.Capsule;
import org.apache.sis.geometries.surface.CurvePolygon;
import org.apache.sis.geometries.surface.Cylinder;
import org.apache.sis.geometries.surface.Ellipsoid;
import org.apache.sis.geometries.surface.Polygon;
import org.apache.sis.geometries.surface.PolyhedralSurface;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.Cursor;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Maths;
import org.apache.sis.maths.Vector;
import org.apache.sis.measure.Quantities;
import org.apache.sis.measure.Units;
import org.apache.sis.referencing.CRS;
import org.apache.sis.util.ArgumentChecks;


/**
 * Geometry operation computation processor.
 *
 * NOTE/TODO :
 * There is the case of 2D versus 3D operations in ISO-19107.
 * ISO separate operations in 2d and 3d, and when dealing with 3D geometries with a 2D operation
 * then the geometry must be projected.
 * Currently the code stays in the dimension the geometry is in.
 * We will wait and see how this goes and maybe separate the two dimension or provide 2d wrapper if needed.
 *
 * @see OGC Simple Feature Access 1.2.1 - 6.1.2.4 Methods that support spatial analysis
 * @see OGC Simple Feature Access 1.2.1 - 6.1.2.3 Methods for testing spatial relations between geometric objects
 * @see ISO_19107 Query2D section 6.4.8
 * @see ISO_19107 Query3D section 6.4.9
 * @author Johann Sorel (Geomatys)
 */
public final class GeometryProcessor {

    public GeometryProcessor(){}

    @UML(identifier="buffer", specification=ISO_19107) // section 6.4.4.24 and 6.4.8.3
    //@UML(identifier="3Dbuffer", specification=ISO_19107) // section 6.4.9
    public Geometry buffer(Geometry geom, Quantity<?> radius) throws OperationException {
        if (geom.isEmpty()) {
            // There is no position to grow a buffer around, whatever the radius.
            return geom;
        }

        //TODO : fallback on JTS until implemented, this loss the attributes !
        return fromJTS(jts(geom).buffer(radius.getValue().doubleValue()), geom);
    }

    /**
     * Returns a line string parallel to the given line string, at the given perpendicular distance.
     * Each segment is translated along its normal and consecutive segments are joined
     * at the intersection of their supporting lines.
     * The result has the same number of points, closed line strings stay closed.
     * Only the first two coordinates of each position are modified.
     *
     * @param geom a line string or a collection of line strings.
     * @param distance offset distance in CRS units, positive for the left side and negative
     *        for the right side relative to the line string direction, as in {@link OffsetCurve}.
     * @return offset geometry of the same type.
     * @throws OperationException if the offset curve cannot be computed.
     *
     * @see GeometryFactory#createOffsetCurve(Curve, Quantity, Bearing)
     */
    public Geometry offsetCurve(Geometry geom, double distance) throws OperationException {
        if (distance == 0 || geom.isEmpty()) {
            return geom;
        }
        if (geom instanceof LineString cdt) {
            return GeometryFactory.DEFAULT.createOffsetCurve(cdt, Quantities.create(distance, Units.UNITY), null).asLine(null, null);
        } else if (geom instanceof GeometryCollection<?> cdt) {
            final int nb = cdt.getNumGeometries();
            final Geometry[] children = new Geometry[nb];
            for (int i = 0; i < nb; i++) {
                final Geometry child = cdt.getGeometryN(i);
                if (!(child instanceof LineString)) {
                    throw new OperationException("Only collections of line strings can be offset, found " + child.getGeometryType());
                }
                children[i] = offsetCurve(child, distance);
            }
            return GeometryFactory.DEFAULT.createGeometryCollection(cdt.getElementType(), cdt.getCoordinateReferenceSystem(), children);
        }
        throw new UnsupportedOperationException();
    }

    /**
     * Returns a geometric object that represents the convex hull of this geometric object.
     * Convex hulls, being dependent on straight lines, can be accurately represented in linear interpolations
     * for any geometry restricted to linear interpolations.
     */
    //@UML(identifier="3DconvexHull", specification=ISO_19107) // section 6.4.9
    public Geometry convexHull(Geometry geom) throws OperationException {
        if (geom.isEmpty() || geom instanceof Point) {
            // The convex hull of the empty set is empty, and a point is its own hull.
            return geom;
        }
        if (geom.getDimension() == 2 && isMadeOfVertices(geom)) {
            return convexHull2D(geom.getDataPoints());
        }
        //TODO : fallback on JTS until implemented, this loss the attributes !
        return fromJTS(jts(geom).convexHull(), geom);
    }

    /**
     * Returns whether the given geometry is entirely defined by its vertices, which are its data points.
     * The convex hull of such a geometry is the convex hull of its data points.
     */
    private static boolean isMadeOfVertices(final Geometry geometry) {
        return switch (geometry) {
            case Point                 cdt -> true;
            case LineString            cdt -> true;
            case Polygon               cdt -> true;
            case PolyhedralSurface<?>  cdt -> true;
            case MeshPrimitive         cdt -> true;
            case GeometryCollection<?> cdt -> cdt.stream().allMatch(GeometryProcessor::isMadeOfVertices);
            default -> false;
        };
    }

    /**
     * Returns the convex hull of the given points in 2 dimensions, with Andrew's monotone chain algorithm.
     * The hull is made of the given points with their attributes: a polygon whose ring is counterclockwise,
     * or a line string or a point if all points are aligned or the same.
     *
     * @see "A. M. Andrew, Another efficient algorithm for convex hulls in two dimensions, 1979"
     */
    private static Geometry convexHull2D(final DataPoints points) {
        final Vector<?>[] positions = new Vector<?>[points.size()];
        for (int i = 0; i < positions.length; i++) {
            positions[i] = points.getPosition(i);
        }
        final int[] sorted = IntStream.range(0, positions.length)
                .filter((i) -> positions[i].isFinite()).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> positions[i].get(0)).thenComparingDouble((i) -> positions[i].get(1)))
                .mapToInt(Integer::intValue).toArray();
        // Identical positions are kept once, otherwise they would make edges without length.
        final int[] order = new int[sorted.length];
        int count = 0;
        for (final int i : sorted) {
            if (count == 0 || !positions[i].equals(positions[order[count - 1]])) {
                order[count++] = i;
            }
        }
        if (count == 0) {
            return GeometryFactory.DEFAULT.createEmpty(points.getCoordinateReferenceSystem());
        }
        // Lower chain from left to right, then upper chain from right to left, keeping only left turns.
        final int[] hull = new int[2 * count];
        int size = 0;
        for (int i = 0; i < count; i++) {
            while (size >= 2 && Maths.lineSide(positions[hull[size - 2]], positions[hull[size - 1]], positions[order[i]]) <= 0) {
                size--;
            }
            hull[size++] = order[i];
        }
        for (int i = count - 2, lower = size + 1; i >= 0; i--) {
            while (size >= lower && Maths.lineSide(positions[hull[size - 2]], positions[hull[size - 1]], positions[order[i]]) <= 0) {
                size--;
            }
            hull[size++] = order[i];
        }
        size = Math.max(size - 1, 1);       // The last point is the first one.
        final GeometryFactory factory = GeometryFactory.DEFAULT;
        switch (size) {
            case 1:  return points.getInterpolatedPoint(new int[] {hull[0]}, new double[] {1});
            case 2:  return factory.createLineString(points.subset(Arrays.copyOf(hull, 2)));
            default: {
                final int[] ring = Arrays.copyOf(hull, size + 1);
                ring[size] = ring[0];
                return factory.createPolygon(factory.createLinearRing(points.subset(ring)), List.of());
            }
        }
    }

    /**
     * Returns a geometric object that represents the Point set difference of this geometric object with anotherGeometry.
     */
    @UML(identifier="difference", specification=ISO_19107) // section 6.4.4.30 and 6.4.8.5
    //@UML(identifier="3Ddifference", specification=ISO_19107) // section 6.4.9
    public Geometry difference(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            // ∅ − A = ∅ and A − ∅ = A, which are both the first operand.
            return geom1;
        }

        //TODO : fallback on JTS until implemented, this loss the attributes !
        return fromJTS(jts(geom1).difference(jts(geom2)), geom1);
    }

    /**
     * Returns the shortest distance between any two Points in the two geometric objects as calculated in the
     * spatial reference system of this geometric object.
     * Because the geometries are closed, it is possible to find a point on each geometric object involved, such that
     * the distance between these 2 points is the returned distance between their geometric objects.
     *
     * <p>TODO / Limitation: the magnitude is the plain Pythagorean distance computed in the units
     * of the coordinate system axes, and the returned quantity is labelled with the unit of the
     * first axis. On a geographic coordinate reference system the result is therefore an amount
     * of degrees, reported as such. Computing a true geodesic distance on the reference surface,
     * as required by ISO 19107 REQ. 11, remains to be done.</p>
     *
     * <p>Difference with ISO-19107, the Length type has been changed to Quantity to
     * handle temporal geometries and crs-less geometries.</p>
     *
     * <p>A geometry enclosing a volume, such as a sphere, a capsule or a box, is seen as the solid it encloses,
     * and a hyperplane as the half-space opposite to its normal: the distance is zero when the other geometry
     * is inside.</p>
     */
    @UML(identifier="distance", specification=ISO_19107) // section 6.4.4.26 and 6.4.8.2
    //@UML(identifier="3Ddistance", specification=ISO_19107) // section 6.4.9
    public Quantity<?> distance(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            /*
             * No position of an empty geometry can come close to another geometry.
             * The returned quantity is dimensionless, the empty set having no measurement unit to report.
             */
            return Quantities.create(Double.POSITIVE_INFINITY, Units.UNITY);
        }
        if (geom1 instanceof Point pt1) {
            if (geom2 instanceof Point pt2) {
                return Quantities.create(Distance.distance(pt1, pt2), Geometries.getLinearUnit(pt1));
            }
        }
        if (geom1 instanceof Triangle t1 && geom2 instanceof Triangle t2 && t1.getDimension() == 3) {
            ProcessorUtils.ensureSameCRS(t1, t2);
            final DataPoints c1 = t1.getExteriorRing().getDataPoints();
            final DataPoints c2 = t2.getExteriorRing().getDataPoints();
            final double distance = Distance.nearestTriangleTriangle(
                    c1.getPosition(0), c1.getPosition(1), c1.getPosition(2),
                    c2.getPosition(0), c2.getPosition(1), c2.getPosition(2)).distance();
            return Quantities.create(distance, Geometries.getLinearUnit(t1));
        }
        if (geom1 instanceof Point pt && geom2 instanceof Triangle triangle) {
            ProcessorUtils.ensureSameCRS(pt, triangle);
            return Quantities.create(triangle.nearest(pt.getPosition()).getPosition().distance(pt.getPosition()),
                                     Geometries.getLinearUnit(pt));
        }
        if (geom2 instanceof Point pt && geom1 instanceof Triangle triangle) {
            return distance(pt, triangle);
        }
        if (Nearest.isSolid(geom1) && Nearest.isSolid(geom2)) {
            final double distance = Distance.nearestSolids(geom1, geom2).map(Distance.NearestPoints::distance).orElse(0.0);
            return Quantities.create(distance, Geometries.getLinearUnit(geom1));
        }

        //TODO : fallback on JTS until implemented
        return Quantities.create(jts(geom1).distance(jts(geom2)), Geometries.getLinearUnit(geom1));
    }

    /**
     * Returns the signed distance between two geometries, as in collision detection:
     * the distance between them when they are apart, zero or minus the depth of their overlap otherwise.
     * The depth of the overlap is the length of the shortest translation separating the two geometries.
     *
     * <ul>
     *   <li>A geometry enclosing a volume, such as a sphere, a capsule or a box, is seen as the solid it encloses,
     *       and a hyperplane as the half-space opposite to its normal.</li>
     *   <li>Equal to the {@linkplain #distance(Geometry, Geometry) distance} when the geometries are apart.</li>
     *   <li>Infinite if either geometry is empty.</li>
     *   <li>The quantity is expressed in the unit of the axes of the coordinate reference system,
     *       with the same limitation as {@link #distance(Geometry, Geometry)}.</li>
     * </ul>
     *
     * @param  geom1  the first geometry.
     * @param  geom2  the second geometry, in the reference system of the first one.
     * @return the signed distance between the two geometries.
     * @throws OperationException if the signed distance cannot be computed.
     * @throws UnsupportedOperationException if the computation is not yet implemented for the types of the geometries.
     */
    public Quantity<?> signedDistance(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            // Same as distance(…): an empty geometry is infinitely far from any geometry.
            return Quantities.create(Double.POSITIVE_INFINITY, Units.UNITY);
        }
        return Quantities.create(Distance.signedDistance(geom1, geom2), Geometries.getLinearUnit(geom1));
    }

    /**
     * Returns the contact between two geometries, as in collision detection: the contact point,
     * the normal going from the first geometry to the second, and the depth of their overlap.
     * Moving the second geometry by the depth along the normal separates the two geometries.
     *
     * <ul>
     *   <li>A geometry enclosing a volume, such as a sphere, a capsule or a box, is seen as the solid it encloses,
     *       and a hyperplane as the half-space opposite to its normal.</li>
     *   <li>Empty if the geometries are apart or if either geometry is empty.</li>
     * </ul>
     *
     * @param  geom1  the first geometry.
     * @param  geom2  the second geometry, in the reference system of the first one.
     * @return the contact, or an empty value if the geometries are apart.
     * @throws OperationException if the contact cannot be computed.
     * @throws UnsupportedOperationException if the computation is not yet implemented for the types of the geometries.
     */
    public Optional<Collision.Contact> collide(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            // The empty set has no position in common with any geometry.
            return Optional.empty();
        }
        return Collision.contact(geom1, geom2);
    }

    /**
     * Returns a geometric object that represents the Point set intersection of this geometric object with anotherGeometry.
     */
    @UML(identifier="intersection", specification=ISO_19107) // section 6.4.4.30 and 6.4.8.4
    //@UML(identifier="3Dintersection", specification=ISO_19107) // section 6.4.9
    public Geometry intersection(Geometry geom1, Geometry geom2) throws OperationException {
        // ∅ ∩ A = ∅ and A ∩ ∅ = ∅, the result being the operand which is already empty.
        if (geom1.isEmpty()) {
            return geom1;
        }
        if (geom2.isEmpty()) {
            return geom2;
        }

        if (geom1 instanceof MeshPrimitive.Triangles g1) {
            if (geom2 instanceof MeshPrimitive.Points g2) {
                return Intersection.intersection(g1, g2);
            } else if (geom2 instanceof MeshPrimitive.Lines g2) {
                return Intersection.intersection(g1, g2);
            }
        }

        if (geom1 instanceof Ray ray) {
            return Intersection.rayIntersection(ray, geom2);
        }
        if (geom2 instanceof Ray ray) {
            return Intersection.rayIntersection(ray, geom1);
        }
        if (geom1 instanceof Triangle triangle && isPlane(geom2)) {
            return Intersection.trianglePlaneIntersection(triangle, geom2);
        }
        if (geom2 instanceof Triangle triangle && isPlane(geom1)) {
            return Intersection.trianglePlaneIntersection(triangle, geom1);
        }

        //TODO : fallback on JTS until implemented, this loss the attributes !
        return fromJTS(jts(geom1).intersection(jts(geom2)), geom1);
    }

    /**
     * Returns a geometric object that represents the Point set symmetric difference of this geometric
     * object with anotherGeometry.
     */
    @UML(identifier="symDifference", specification=ISO_19107) // section 6.4.4.30 and 6.4.8.6
    //@UML(identifier="3DsymDifference", specification=ISO_19107) // section 6.4.9
    public Geometry symDifference(Geometry geom1, Geometry geom2) throws OperationException {
        // (∅ − A) ∪ (A − ∅) = A, the result being the operand which is not empty.
        if (geom1.isEmpty()) {
            return geom2;
        }
        if (geom2.isEmpty()) {
            return geom1;
        }

        //TODO : fallback on JTS until implemented, this loss the attributes !
        return fromJTS(jts(geom1).symDifference(jts(geom2)), geom1);
    }

    /**
     * Returns a geometric object that represents the Point set union of this geometric object with anotherGeometry.
     */
    @UML(identifier="union", specification=ISO_19107) // section 6.4.4.30 and 6.4.8.7
    //@UML(identifier="3Dunion", specification=ISO_19107) // section 6.4.9
    public Geometry union(Geometry geom1, Geometry geom2) throws OperationException {
        // ∅ ∪ A = A and A ∪ ∅ = A, the result being the operand which is not empty.
        if (geom1.isEmpty()) {
            return geom2;
        }
        if (geom2.isEmpty()) {
            return geom1;
        }

        //TODO : fallback on JTS until implemented, this loss the attributes !
        return fromJTS(jts(geom1).union(jts(geom2)), geom1);
    }

    /**
     * Returns TRUE if this geometric object “spatially contains” anotherGeometry.
     */
    @UML(identifier="contains", specification=ISO_19107) // section 6.4.8.8, 6.4.4.2
    public boolean contains(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty()) {
            // The empty set is a superset of itself only.
            return geom2.isEmpty();
        }
        if (geom2.isEmpty()) {
            // The empty set is a subset of every geometry.
            return true;
        }
        if (geom1 instanceof Polygon polygon) {
            if (geom2 instanceof Point pt) {
                return Contains.contains(polygon, pt);
            }
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).contains(jts(geom2));
    }

    /**
     * Returns TRUE if this geometric object “spatially crosses” anotherGeometry.
     */
    @UML(identifier="crosses", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3Dcrosses", specification=ISO_19107) // section 6.4.9
    public boolean crosses(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            return false;
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).crosses(jts(geom2));
    }

    /**
     * Returns TRUE if this geometric object “spatially disjoint” anotherGeometry.
     */
    @UML(identifier="disjoint", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3Ddisjoint", specification=ISO_19107) // section 6.4.9
    public boolean disjoint(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            // The empty set has no position in common with any geometry.
            return true;
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).disjoint(jts(geom2));
    }

    /**
     * Returns TRUE if this geometric object “spatially equal” anotherGeometry.
     */
    @UML(identifier="equals", specification=ISO_19107) // section 6.4.8.8, 6.4.4.30
    //@UML(identifier="3Dequals", specification=ISO_19107) // section 6.4.9
    public boolean equal(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            // The empty set being unique, any two empty geometries are equal and nothing else is.
            return geom1.isEmpty() == geom2.isEmpty();
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).equals(jts(geom2));
    }

    /**
     * Returns TRUE if this geometric object “spatially intersects” anotherGeometry.
     */
    @UML(identifier="intersects", specification=ISO_19107) // section 6.4.8.8, 6.4.4.30
    //@UML(identifier="3Dintersects", specification=ISO_19107) // section 6.4.9
    public boolean intersects(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            // Negation of `disjoint(Geometry, Geometry)`.
            return false;
        }

        if (geom1 instanceof Ray ray) {
            return !Intersection.rayIntersection(ray, geom2).isEmpty();
        }
        if (geom2 instanceof Ray ray) {
            return !Intersection.rayIntersection(ray, geom1).isEmpty();
        }
        if (geom1 instanceof Triangle triangle && isPlane(geom2)) {
            return !Intersection.trianglePlaneIntersection(triangle, geom2).isEmpty();
        }
        if (geom2 instanceof Triangle triangle && isPlane(geom1)) {
            return !Intersection.trianglePlaneIntersection(triangle, geom1).isEmpty();
        }
        if (geom1 instanceof Triangle triangle && geom2 instanceof BBox box) {
            return Intersection.triangleBoxIntersects(triangle, box);
        }
        if (geom2 instanceof Triangle triangle && geom1 instanceof BBox box) {
            return Intersection.triangleBoxIntersects(triangle, box);
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).intersects(jts(geom2));
    }

    /**
     * Returns whether the given geometry is a {@link HyperPlane} or a {@link Plane}.
     */
    private static boolean isPlane(final Geometry geometry) {
        return (geometry instanceof HyperPlane) || (geometry instanceof Plane);
    }

    /**
     * Returns a derived geometry collection value that matches the specified m coordinate value.
     * See Subclause 6.1.2.6 “Measures on Geometry” for more details.
     */
    public Geometry locateAlong(Geometry geom1, String attributeName, Number value) throws OperationException {
        throw new UnsupportedOperationException();
    }

    /**
     * Returns a derived geometry collection value that matches the specified range of m coordinate values inclusively.
     * See Subclause 6.1.2.6 “Measures on Geometry” for more details.
     */
    public Geometry locateBetween(Geometry geom1, String attributeName, Number start, Number end) throws OperationException {
        throw new UnsupportedOperationException();
    }

    /**
     * Returns TRUE if this geometric object “spatially overlaps” anotherGeometry.
     */
    @UML(identifier="overlaps", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3Doverlaps", specification=ISO_19107) // section 6.4.9
    public boolean overlaps(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            return false;
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).overlaps(jts(geom2));
    }

    /**
     * Returns TRUE if this geometric object is spatially related to anotherGeometry by testing for intersections between
     * the interior, boundary and exterior of the two geometric objects as specified by the values in the
     * intersectionPatternMatrix.
     * This returns FALSE if all the tested intersections are empty except exterior (this) intersect exterior (another).
     *
     * @param  geom1   the geometry on which the operation is invoked.
     * @param  geom2   the geometry to test against.
     * @param  matrix  the intersection pattern, of order 4 or 9.
     * @return whether the two geometries match the given pattern.
     * @throws OperationException if the test cannot be performed.
     */
    @UML(identifier="relate", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3Drelate", specification=ISO_19107) // section 6.4.9
    public boolean relate(Geometry geom1, Geometry geom2, DE9IM matrix) throws OperationException {
        ArgumentChecks.ensureNonNull("matrix", matrix);
        final int[] dimensions = new int[9];
        if (geom1.isEmpty() || geom2.isEmpty()) {
            /*
             * The interior and the boundary of the empty set meet nothing, while its exterior is the
             * whole space. The row and the column of an empty operand are therefore empty, except the
             * cells where its exterior meets the interior or the boundary of the other operand.
             */
            Arrays.fill(dimensions, -1);
            dimensions[8] = 2;                      // Both exteriors cover the whole plane.
            if (geom1.isEmpty() != geom2.isEmpty()) {
                /*
                 * The dimensions of the other operand are those of its interior and of its boundary.
                 */
                final Geometry other = geom1.isEmpty() ? geom2 : geom1;
                final int interior = other.getTopologicDimension();
                final int boundary = other.getBoundary().getTopologicDimension();
                if (geom1.isEmpty()) {
                    dimensions[6] = interior;       // Exterior of geom1 ∩ interior of geom2.
                    dimensions[7] = boundary;       // Exterior of geom1 ∩ boundary of geom2.
                } else {
                    dimensions[2] = interior;       // Interior of geom1 ∩ exterior of geom2.
                    dimensions[5] = boundary;       // Boundary of geom1 ∩ exterior of geom2.
                }
            }
        } else {
            //TODO : fallback on JTS until implemented
            final org.locationtech.jts.geom.IntersectionMatrix computed = jts(geom1).relate(jts(geom2));
            for (int i=0; i<dimensions.length; i++) {
                dimensions[i] = computed.get(i / 3, i % 3);
            }
        }
        return matrix.matches(dimensions);
    }

    /**
     * Returns TRUE if this geometric object “spatially touches” anotherGeometry.
     */
    @UML(identifier="touches", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3Dtouches", specification=ISO_19107) // section 6.4.9
    public boolean touches(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            return false;
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).touches(jts(geom2));
    }

    /**
     * Returns TRUE if this geometric object “spatially within” anotherGeometry.
     */
    @UML(identifier="within", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3Dwithin", specification=ISO_19107) // section 6.4.9
    public boolean within(Geometry geom1, Geometry geom2) throws OperationException {
        if (geom1.isEmpty()) {
            // The empty set is a subset of every geometry.
            return true;
        }
        if (geom2.isEmpty()) {
            // Converse of `contains(Geometry, Geometry)`: only the empty set is within the empty set.
            return false;
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).within(jts(geom2));
    }

    /**
     * <p>Difference with ISO-19107, the Length type has been changed to Quantity to
     * handle temporal geometries and crs-less geometries.</p>
     */
    @UML(identifier="withinDistance", specification=ISO_19107) // section 6.4.8.8
    //@UML(identifier="3DwithinDistance", specification=ISO_19107) // section 6.4.9
    public boolean withinDistance(Geometry geom1, Geometry geom2, Quantity<?> distance) throws OperationException {
        if (geom1.isEmpty() || geom2.isEmpty()) {
            return false;
        }

        //TODO : fallback on JTS until implemented
        return jts(geom1).isWithinDistance(jts(geom2), distance.getValue().doubleValue());
    }

    // ////////////////////////////////////////////////////////////////////////
    // additional operations
    // ////////////////////////////////////////////////////////////////////////

    /**
     * Returns a simplified version of the geometry using the Douglas-Peucker algorithm.
     * Each line string keeps a subset of its points such that no removed point is farther
     * than the given tolerance from the simplified line string.
     * Geometries without removable points are returned unchanged.
     *
     * @param geom geometry to simplify.
     * @param tolerance maximal distance in CRS units between a removed point and the simplified geometry.
     *        If not strictly positive, the geometry is returned unchanged.
     * @return simplified geometry of the same type.
     *
     * @see DouglasPeucker
     */
    public Geometry simplify(Geometry geom, double tolerance) {
        return DouglasPeucker.simplify(geom, tolerance);
    }

    /**
     * Returns a simplified version of the geometry without the points too close to the previous point kept.
     * This is faster than {@link #simplify(Geometry, double)} but keeps more points.
     *
     * @param geom geometry to simplify.
     * @param tolerance minimal distance in CRS units between two consecutive points of the simplified geometry.
     *        If not strictly positive, the geometry is returned unchanged.
     * @return simplified geometry of the same type.
     *
     * @see RadialDistance
     */
    public Geometry simplifyRadial(Geometry geom, double tolerance) {
        return RadialDistance.simplify(geom, tolerance);
    }

    /**
     * Add a Z axis on the geometry and configure it's ordinates.
     *
     * @param geom geometry to transform, if it already has a 3D crs and given crs is null, geometry crs will be preserved.
     * @param crs3d the result crs in 3d, if null an ellipsoid height is assumed
     * @param zeditor called with a cursor on each position to configure its Z value with {@code cursor.set(2, z)},
     *        if null, value 0.0 will be used
     */
    public Geometry to3D(Geometry geom, CoordinateReferenceSystem crs3d, Consumer<Cursor> zeditor) {
        if (geom instanceof Point base) {
            return To3D.to3D(base, crs3d, zeditor);
        } else if (geom instanceof LineString base) {
            return To3D.to3D(base, crs3d, zeditor);
        } else if (geom instanceof MeshPrimitive base) {
            return To3D.to3D(base, crs3d, zeditor);
        }
        throw new UnsupportedOperationException();
    }

    /**
     * Create a new attribute or update an existing one.
     *
     * @param geom geometry to modify
     * @param attributeName new attribute name
     * @param attributeSystem new attribute system
     * @param attributeType new attribute type
     * @param valueGenerator function to generate attribute value
     * @return new or modified geometry
     */
    public Geometry compute(Geometry geom, String attributeName, SampleSystem attributeSystem, DataType attributeType, Function<Point,Vector> valueGenerator) {
        if (geom instanceof MeshPrimitive mp) {
            return ComputeAttribute.compute(mp, attributeName, attributeSystem, attributeType, valueGenerator);
        } else if (geom instanceof GeometryCollection<?> c) {
            return ComputeAttribute.compute(c, attributeName, attributeSystem, attributeType, valueGenerator);
        }
        throw new UnsupportedOperationException();
    }

    /**
     * Returns an exact representation of the geometry at the {@linkplain Representation#PARAMETRIC parametric}
     * level or below.
     *
     * <p>Constraints:</p>
     * <ul>
     *   <li>Empty geometries and geometries which are not {@linkplain Representation#ANALYTIC analytic}
     *       are returned unchanged.</li>
     *   <li>Spheres and ellipsoids become rational NURBS surfaces of 9 × 5 control points.</li>
     *   <li>A cylinder becomes its lateral NURBS surface, with the NURBS disks closing its ends if it is
     *       {@linkplain Cylinder#isClosed() closed}.</li>
     *   <li>A capsule becomes a NURBS surface made of an arc of each capping sphere and of the cone
     *       tangent to both.</li>
     *   <li>A box becomes a polygon in 2 dimensions, or a polyhedron in 3 dimensions.</li>
     *   <li>A prism is replaced by its {@linkplain Prism#toExtrusion() extrusion}.</li>
     *   <li>The elements of a collection are converted one by one.</li>
     * </ul>
     *
     * @param  geom  the geometry to convert.
     * @return the geometry at the parametric level or below.
     * @throws UnsupportedOperationException if no exact parametric form is known for the geometry.
     *
     * @see Geometry#parametrize()
     */
    public Geometry parametrize(Geometry geom) throws OperationException {
        if (geom.isEmpty() || geom.getRepresentation() != Representation.ANALYTIC) {
            return geom;
        }
        return switch (geom) {
            case Sphere                cdt -> Parametrize.sphere(cdt);
            case Ellipsoid             cdt -> Parametrize.ellipsoid(cdt);
            case Cylinder              cdt -> Parametrize.cylinder(cdt);
            case Capsule               cdt -> Parametrize.capsule(cdt);
            case BBox                  cdt -> Parametrize.box(cdt);
            case OBBox                 cdt -> Parametrize.box(cdt);
            case Prism                 cdt -> cdt.toExtrusion();
            case GeometryCollection<?> cdt -> convertElements(cdt, this::parametrize);
            default -> throw new UnsupportedOperationException(
                    "No exact parametric form is known for " + geom.getGeometryType() + " geometries.");
        };
    }

    /**
     * Returns an approximation of the geometry at the {@linkplain Representation#DISCRETE discrete} level or below.
     *
     * <p>Constraints:</p>
     * <ul>
     *   <li>Curves are replaced by their {@linkplain Curve#asLine(Quantity, Quantity) linear approximation}.</li>
     *   <li>Curve polygons are replaced by polygons whose rings are linear approximations of the curves.</li>
     *   <li>B-spline surfaces are replaced by TINs whose vertices are sampled on the surface.</li>
     *   <li>A prism is replaced by the {@linkplain Prism#toExtrusion() extrusion} of its discretized base.</li>
     *   <li>The elements of a collection are converted one by one.</li>
     *   <li>Other {@linkplain Representation#ANALYTIC analytic} geometries are
     *       {@linkplain #parametrize(Geometry) parametrized} first.</li>
     *   <li>Other geometries already at the discrete level or below are returned unchanged.</li>
     * </ul>
     *
     * @param  geom     the geometry to convert.
     * @param  spacing  maximal distance along the geometry between two adjacent vertices, or zero or {@code null}.
     * @param  offset   maximal distance between the geometry and the result, or zero or {@code null}.
     * @return the geometry at the discrete level or below.
     * @throws UnsupportedOperationException if the discretization of the geometry type is not supported.
     *
     * @see Geometry#discretize(Quantity, Quantity)
     */
    public Geometry discretize(Geometry geom, Quantity<?> spacing, Quantity<?> offset) throws OperationException {
        if (geom.isEmpty()) {
            return geom;
        }
        /*
         * Case order matters: the first matching case is selected.
         * Mesh primitives are checked before curves and collections
         * because the points and lines primitives are also of those types.
         */
        return switch (geom) {
            case MeshPrimitive         cdt -> cdt;
            case Curve                 cdt -> cdt.asLine(spacing, offset);
            case CurvePolygon          cdt -> discretize(cdt, spacing, offset);
            case BSplineSurface        cdt -> new BSplineSampler(cdt).sample(spacing, offset);
            case Prism                 cdt -> discretize(cdt, spacing, offset);
            case GeometryCollection<?> cdt -> convertElements(cdt, (element) -> discretize(element, spacing, offset));
            default -> switch (geom.getRepresentation()) {
                case EMPTY, DISCRETE, TESSELLATED -> geom;
                // The parametric form is never analytic, otherwise `parametrize` throws an exception.
                case ANALYTIC -> discretize(parametrize(geom), spacing, offset);
                default -> throw new UnsupportedOperationException(
                        "Discretization of " + geom.getGeometryType() + " geometries is not supported yet.");
            };
        };
    }

    /**
     * Returns a polygon whose rings are the linear approximations of the rings of the given curve polygon.
     */
    private static Polygon discretize(CurvePolygon geom, Quantity<?> spacing, Quantity<?> offset) {
        final LinearRing exterior = discretizeRing(geom.getExteriorRing(), spacing, offset);
        final List<LinearRing> interiors = new ArrayList<>();
        for (final Curve ring : geom.getInteriorRings()) {
            interiors.add(discretizeRing(ring, spacing, offset));
        }
        return GeometryFactory.DEFAULT.createPolygon(exterior, interiors);
    }

    /**
     * Returns the linear approximation of the given closed curve as a linear ring.
     */
    private static LinearRing discretizeRing(Curve ring, Quantity<?> spacing, Quantity<?> offset) {
        final LineString line = ring.asLine(spacing, offset);
        if (line instanceof LinearRing cdt) {
            return cdt;
        }
        return GeometryFactory.DEFAULT.createLinearRing(line.getDataPoints());
    }

    /**
     * Returns the extrusion of the given prism after the discretization of its base.
     */
    private Geometry discretize(Prism geom, Quantity<?> spacing, Quantity<?> offset) {
        final Geometry base = geom.getBase();
        final Geometry discreteBase = discretize(base, spacing, offset);
        final Prism prism = (discreteBase == base) ? geom
                : GeometryFactory.DEFAULT.createPrism(discreteBase, geom.getExtrusionRange(), geom.getExtrusionCrs());
        return prism.toExtrusion();
    }

    /**
     * Converts the given geometry to mesh primitives, for use in GPU geometric models.
     *
     * <p>Constraints:</p>
     * <ul>
     *   <li>Mesh primitives and empty geometries are returned unchanged.</li>
     *   <li>Curves are converted to line strips with {@link Curve#asLine(Quantity, Quantity)},
     *       which receives the given spacing and offset.</li>
     *   <li>Geometries above the {@linkplain Representation#DISCRETE discrete} level which are not curves
     *       are {@linkplain #discretize(Geometry, Quantity, Quantity) discretized} first.</li>
     *   <li>All attributes are copied.</li>
     * </ul>
     *
     * @param  geom     the geometry to convert.
     * @param  spacing  maximal distance along the geometry between two adjacent vertices, or zero or {@code null}.
     * @param  offset   maximal distance between the geometry and the result, or zero or {@code null}.
     * @return a mesh primitive or a collection of mesh primitives.
     * @throws UnsupportedOperationException if the tessellation of the geometry type is not supported.
     *
     * @see Geometry#tessellate(Quantity, Quantity)
     */
    public Geometry tessellate(Geometry geom, Quantity<?> spacing, Quantity<?> offset) throws OperationException {
        if (geom.isEmpty()) {
            return geom;
        }
        /*
         * Case order matters: the first matching case is selected.
         * Mesh primitives are checked before curves and collections
         * because the points and lines primitives are also of those types.
         */
        return switch (geom) {
            case MeshPrimitive         cdt -> cdt;
            case Point                 cdt -> Tessellate.tessellate(cdt);
            case Curve                 cdt -> Tessellate.tessellate(cdt.asLine(spacing, offset));
            case Polygon               cdt -> Tessellate.tessellate(cdt);
            case PolyhedralSurface<?>  cdt -> Tessellate.tessellate(cdt);
            case Polyhedron            cdt -> Tessellate.tessellate(cdt);
            case GeometryCollection<?> cdt -> tessellate(cdt, spacing, offset);
            default -> switch (geom.getRepresentation()) {
                case ANALYTIC, PARAMETRIC -> tessellate(discretize(geom, spacing, offset), spacing, offset);
                default -> throw new UnsupportedOperationException(
                        "Tessellation of " + geom.getGeometryType() + " geometries is not supported yet.");
            };
        };
    }

    /**
     * Converts the given collection to mesh primitives.
     * Collections of points or line strings are merged in a single primitive when possible.
     */
    @SuppressWarnings("unchecked")
    private static Geometry tessellate(GeometryCollection<?> geom, Quantity<?> spacing, Quantity<?> offset) {
        return switch (geom.getElementType()) {
            case LINESTRING -> Tessellate.tessellateLines((GeometryCollection<LineString>) geom, spacing, offset);
            case POINT      -> Tessellate.tessellatePoints((GeometryCollection<Point>) geom);
            default         -> Tessellate.tessellate(geom, spacing, offset);
        };
    }

    /**
     * Applies the given conversion on each element of the given collection.
     * The element type of the collection is kept if all converted elements are still of that type.
     *
     * @param  geom       the collection to convert.
     * @param  converter  the conversion to apply on each element.
     * @return the collection of converted elements, or the given collection if no element changed.
     */
    private static Geometry convertElements(GeometryCollection<?> geom, UnaryOperator<Geometry> converter) {
        final int count = geom.getNumGeometries();
        final Geometry[] elements = new Geometry[count];
        GeometryType elementType = geom.getElementType();
        boolean changed = false;
        for (int i = 0; i < count; i++) {
            final Geometry element = geom.getGeometryN(i);
            final Geometry converted = converter.apply(element);
            changed |= (converted != element);
            if (!elementType.isInstance(converted)) {
                elementType = GeometryType.GEOMETRY;
            }
            elements[i] = converted;
        }
        if (!changed) {
            return geom;
        }
        return GeometryFactory.DEFAULT.createGeometryCollection(elementType, geom.getCoordinateReferenceSystem(), elements);
    }

    /**
     * Returns the given geometry in normal form, where the parts which have no intrinsic order are in a canonical order.
     *
     * @param  geom  the geometry to normalize.
     * @return the geometry in normal form.
     *
     * @see Geometry#normalized()
     */
    public Geometry normalize(Geometry geom) {
        return Normalize.normalize(geom);
    }

    /**
     * Returns a geometric object that represents a transformed version of the geometry.
     *
     * @param geom geometry to transform
     * @param crs target CRS, if null geometry crs is unchanged but transform will still be applied
     * @param transform transform to apply, if null, geometry crs to target crs will be used
     * @return geometry of same type when possible
     */
    @UML(identifier="transform", specification=ISO_19107) // section 6.4.4.28
    public Geometry transform(Geometry geom, CoordinateReferenceSystem crs, MathTransform transform) {
        if (crs == null) {
            crs = geom.getCoordinateReferenceSystem();
        }
        if (transform == null) {
            try {
                transform = CRS.findOperation(geom.getCoordinateReferenceSystem(), crs, null).getMathTransform();
            } catch (FactoryException ex) {
                throw new OperationException(ex.getMessage(), ex);
            }
        }

        /*
         * Case order matters: the first matching case is selected.
         * Mesh primitives are checked before line strings and collections
         * because the points and lines primitives are also of those types.
         */
        return switch (geom) {
            case LinearRing            cdt -> Transform.transform(cdt, crs, transform);
            case Triangle              cdt -> Transform.transform(cdt, crs, transform);
            case Polygon               cdt -> Transform.transform(cdt, crs, transform);
            case MeshPrimitive         cdt -> Transform.transform(cdt, crs, transform);
            case LineString            cdt -> Transform.transform(cdt, crs, transform);
            case Point                 cdt -> Transform.transform(cdt, crs, transform);
            case GeometryCollection<?> cdt -> Transform.transform(cdt, crs, transform);
            default -> throw new UnsupportedOperationException(
                    "Transform of " + geom.getGeometryType() + " geometries is not supported yet.");
        };
    }

    /**
     * Separate the points/lines/triangles in the given primitive.
     * This ensure each point is used only once.
     *
     * @return equivalent primitive, all attributes are copied.
     *  can be a Primitive or MultiPrimitive
     */
    public Geometry separateFaces(MeshPrimitive p) {

        final DataPointsType attributesType = p.getDataPointsType();
        final Map<String,List<Vector<?>>> atts = new HashMap<>();

        for (String name : attributesType.getAttributeNames()) {
            atts.put(name, new ArrayList<>());
        }

        MeshPrimitiveVisitor pv = new MeshPrimitiveVisitor(p) {
            @Override
            protected void visit(Point candidate) {
                for (Entry<String,List<Vector<?>>> entry : atts.entrySet()) {
                    entry.getValue().add(candidate.getAttribute(entry.getKey()));
                }
            }

            @Override
            protected void visit(LineString candidate) {
                final Point p0 = candidate.getPointN(0);
                final Point p1 = candidate.getPointN(1);
                for (Entry<String,List<Vector<?>>> entry : atts.entrySet()) {
                    entry.getValue().add(p0.getAttribute(entry.getKey()));
                    entry.getValue().add(p1.getAttribute(entry.getKey()));
                }
            }

            @Override
            protected void visit(Triangle candidate) {
                final LinearRing ring = candidate.getExteriorRing();
                final Point p0 = ring.getPointN(0);
                final Point p1 = ring.getPointN(1);
                final Point p2 = ring.getPointN(2);
                for (Entry<String,List<Vector<?>>> entry : atts.entrySet()) {
                    entry.getValue().add(p0.getAttribute(entry.getKey()));
                    entry.getValue().add(p1.getAttribute(entry.getKey()));
                    entry.getValue().add(p2.getAttribute(entry.getKey()));
                }
            }

            @Override
            protected void visit(Vertex vertex) {}
        };
        pv.visit();

        //do not create an index, result elements
        final MeshPrimitive.Type type;
        switch (p.getType()) {
            case POINTS : type = MeshPrimitive.Type.POINTS; break;
            case LINES :
            case LINE_LOOP :
            case LINE_STRIP : type = MeshPrimitive.Type.LINES; break;
            case TRIANGLES :
            case TRIANGLE_FAN :
            case TRIANGLE_STRIP :
            case QUADS :                // Visited as triangles.
            default : type = MeshPrimitive.Type.TRIANGLES; break;
        }
        final MeshPrimitive sep = MeshPrimitive.create(type);
        for (Entry<String,List<Vector<?>>> entry : atts.entrySet()) {
            final String name = entry.getKey();
            final Array array = NDArrays.of(entry.getValue(), attributesType.getAttributeSystem(name), attributesType.getAttributeType(name));
            sep.setAttribute(name, array);
        }
        return sep;
    }

    /**
     * TODO fallback on JTS until we implemetend all methods.
     */
    private static org.locationtech.jts.geom.Geometry jts(Geometry geom) {
        return Geometries.asJTS(geom, false, null);
    }

    /**
     * Converts back to a geometry of this package the result of an operation delegated to JTS.
     * The JTS geometries produced by an overlay operation carry no reference system, therefore
     * the system of the geometry on which the operation was invoked is assigned to the result.
     *
     * @param  result  the geometry computed by JTS.
     * @param  source  the geometry which provided the coordinate reference system of the operation.
     * @return the result as a geometry of this package.
     */
    private static Geometry fromJTS(org.locationtech.jts.geom.Geometry result, Geometry source) {
        result = oriented(result);
        result.setUserData(source.getCoordinateReferenceSystem());
        return Geometries.fromJTS(result, true);
    }

    /**
     * Returns the given JTS geometry with the rings of its polygons oriented as {@link Polygon} requires:
     * exterior rings counter-clockwise and interior rings clockwise. JTS overlays build exterior rings clockwise.
     *
     * @param  geometry  the geometry computed by JTS.
     * @return the geometry with oriented rings.
     */
    private static org.locationtech.jts.geom.Geometry oriented(final org.locationtech.jts.geom.Geometry geometry) {
        final org.locationtech.jts.geom.GeometryFactory factory = geometry.getFactory();
        if (geometry instanceof org.locationtech.jts.geom.Polygon polygon) {
            if (polygon.isEmpty()) {
                return polygon;
            }
            final org.locationtech.jts.geom.LinearRing[] holes = new org.locationtech.jts.geom.LinearRing[polygon.getNumInteriorRing()];
            for (int i = 0; i < holes.length; i++) {
                holes[i] = oriented(polygon.getInteriorRingN(i), false);
            }
            return factory.createPolygon(oriented(polygon.getExteriorRing(), true), holes);
        }
        if (geometry instanceof org.locationtech.jts.geom.MultiPolygon multi) {
            final org.locationtech.jts.geom.Polygon[] parts = new org.locationtech.jts.geom.Polygon[multi.getNumGeometries()];
            for (int i = 0; i < parts.length; i++) {
                parts[i] = (org.locationtech.jts.geom.Polygon) oriented(multi.getGeometryN(i));
            }
            return factory.createMultiPolygon(parts);
        }
        if (geometry.getClass() == org.locationtech.jts.geom.GeometryCollection.class) {
            final org.locationtech.jts.geom.Geometry[] parts = new org.locationtech.jts.geom.Geometry[geometry.getNumGeometries()];
            for (int i = 0; i < parts.length; i++) {
                parts[i] = oriented(geometry.getGeometryN(i));
            }
            return factory.createGeometryCollection(parts);
        }
        return geometry;
    }

    /**
     * Returns the given ring, reversed if needed for being counter-clockwise or clockwise.
     */
    private static org.locationtech.jts.geom.LinearRing oriented(final org.locationtech.jts.geom.LinearRing ring, final boolean ccw) {
        return (org.locationtech.jts.algorithm.Orientation.isCCW(ring.getCoordinateSequence()) == ccw) ? ring : ring.reverse();
    }

}
