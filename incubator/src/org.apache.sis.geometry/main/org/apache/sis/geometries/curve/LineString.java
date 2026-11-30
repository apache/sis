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
package org.apache.sis.geometries.curve;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.measure.Quantity;
import static org.opengis.annotation.Specification.ISO_19107;
import org.opengis.annotation.UML;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.Curve;
import org.apache.sis.geometries.CurveInterpolation;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.Representation;
import org.apache.sis.geometries.internal.shared.Centroids;
import org.apache.sis.geometries.internal.shared.CurveLinearizer;
import org.apache.sis.geometries.internal.shared.Curves;
import org.apache.sis.geometries.internal.shared.DefaultLineString;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.operation.triangulate.delaunay.OrientedEdge;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;


/**
 * A curve using a linear interpolation between its data points,
 * each consecutive pair of points defining a line segment.
 *
 * <p>Constraints:</p>
 * <ul>
 *   <li>At least two data points, the first one being the {@linkplain #getStartPoint() start point}
 *       and the last one the {@linkplain #getEndPoint() end point}.</li>
 *   <li>The position at the construction parameter <var>λ</var> between two consecutive data points
 *       <var>P<sub>i</sub></var> and <var>P<sub>i+1</sub></var> is
 *       (1 − <var>λ</var>)⋅<var>P<sub>i</sub></var> + <var>λ</var>⋅<var>P<sub>i+1</sub></var>
 *       for <var>λ</var> ∈ [0 … 1].</li>
 * </ul>
 *
 * <p>Note: ISO 19107 names this class a {@code Line}, even if it has more than 2 points.</p>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see OGC Simple Feature Access 1.2.1 - 6.1.7
 * @see ISO 19107:2019 - 7.1.2
 */
@UML(identifier="Line", specification=ISO_19107)
public sealed interface LineString extends Curve
        permits LinearRing,
                DefaultLineString,
                MeshPrimitive.LineLoop,
                MeshPrimitive.LineStrip,
                OrientedEdge
{

    /**
     * Well-known text keyword of this geometry type.
     */
    static final String TYPE = "LINESTRING";

    /**
     * Returns {@link GeometryType#LINESTRING}.
     *
     * @see ISO 19107:2019 - 6.4.4.23
     */
    @Override
    default GeometryType getGeometryType() {
        return GeometryType.LINESTRING;
    }

    /**
     * @return a LineString is DISCRETE
     */
    @Override
    default Representation getRepresentation() {
        return Representation.DISCRETE;
    }

    /**
     * Returns {@link CurveInterpolation#LINEAR}.
     *
     * @see ISO 19107:2019 - 7.1.2.2
     */
    @UML(identifier="interpolation", specification=ISO_19107)
    @Override
    default CurveInterpolation getInterpolation() {
        return CurveInterpolation.LINEAR;
    }

    /**
     * Returns this line string, with points added on its segments if needed for meeting the spacing.
     * The attributes of the added points are interpolated between the ends of their segment.
     * The offset is ignored, since the returned line is this line string.
     *
     * @return {@code this} if no point needs to be added, otherwise a new line string.
     *
     * @see ISO 19107:2019 - 6.4.18.17
     */
    @Override
    default LineString asLine(Quantity<?> spacing, Quantity<?> offset) {
        final DataPoints points = getDataPoints();
        final DataPoints densified = CurveLinearizer.densify(this, points, spacing);
        return (densified == points) ? this : GeometryFactory.DEFAULT.createLineString(densified);
    }

    /**
     * Returns the point at the given distance along the segments of this line string.
     * The distance is in the unit of the coordinate system axes, or in percent of the length.
     *
     * @return the point at the given distance, or {@code null} if this line string is empty.
     * @throws IllegalArgumentException if the distance is outside this line string.
     */
    @Override
    default Point subCurve(Quantity<?> dist) {
        return Curves.alongPolyline(getDataPoints(), dist, Geometries.getLinearUnit(this));
    }

    /**
     * Returns the mean of the segment middles weighted by the segment lengths,
     * or the mean of the points if this line string has no length.
     *
     * @return the centroid, or {@code null} if this line string is empty.
     */
    @Override
    default Point getCentroid() {
        return Centroids.polyline(getDataPoints());
    }

    /**
     * The number of Points in this LineString.
     *
     * @see OGC Simple Feature Access 1.2.1 - 6.1.7.2
     * @return number of Points in this LineString.
     */
    default int getNumPoints() {
        return getDataPoints().size();
    }

    /**
     * Returns the specified Point N in this LineString.
     *
     * @see OGC Simple Feature Access 1.2.1 - 6.1.7.2
     * @return the specified Point N in this LineString.
     */
    default Point getPointN(int n) {
        return getDataPoints().getPoint(n);
    }

    /**
     * @return null, a LineString has no control points
     *
     * @see ISO 19107:2019 - 6.4.18.2
     */
    @Override
    default Array getControlPoints() {
        return null;
    }

    @Override
    default CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return getDataPoints().getCoordinateReferenceSystem();
    }

    @Override
    default void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
        getDataPoints().setCoordinateReferenceSystem(cs);
    }

    @Override
    default DataPointsType getDataPointsType() {
        return getDataPoints().getType();
    }

    /**
     * A Line is a LineString with exactly 2 Points.
     *
     * @return true if lineString is a line.
     */
    default boolean isLine() {
        return getDataPoints().size() == 2;
    }

    /**
     * Returns a smooth curve approximating this line string, made of straight segments and quadratic Bézier curves.
     * A section of this line string is replaced by a straight segment if all its positions are within the line
     * tolerance of that segment. Otherwise it is replaced by a quadratic curve passing through the position
     * the farthest from the segment, if all positions are within the curve tolerance of that curve.
     * Otherwise the section is split and both parts are processed in the same way.
     *
     * <ul>
     *   <li>The positions of a section are compared to the points of the segment or curve at the same fraction
     *       of the section length, measured along this line string.</li>
     *   <li>Consecutive straight segments are merged in a single line string.</li>
     *   <li>Only the positions are kept, not the other attributes.</li>
     * </ul>
     *
     * @param  lineTolerance   largest distance between a position and a straight segment replacing it.
     * @param  curveTolerance  largest distance between a position and a quadratic curve replacing it.
     * @return a compound curve of line strings and quadratic Bézier curves.
     *
     * @see <a href="https://github.com/jankovicsandras/imagetracerjava">ImageTracer, by András Jankovics</a>
     */
    default CompoundCurve smooth(final double lineTolerance, final double curveTolerance) {
        final DataPoints points = getDataPoints();
        final Vector<?>[] positions = new Vector<?>[points.size()];
        final double[] distances = new double[positions.length];
        for (int i = 0; i < positions.length; i++) {
            positions[i] = points.getPosition(i).copy(DataType.DOUBLE);
            if (i != 0) {
                distances[i] = distances[i - 1] + positions[i].distance(positions[i - 1]);
            }
        }
        final List<Vector<?>[]> pieces = new ArrayList<>();
        fit(positions, distances, 0, positions.length - 1, lineTolerance * lineTolerance, curveTolerance * curveTolerance, pieces);
        /*
         * A piece of 2 positions is a straight segment, merged with the previous one if any.
         * A piece of 3 positions is a quadratic Bézier curve.
         */
        final CoordinateReferenceSystem crs = getCoordinateReferenceSystem();
        final SampleSystem system = SampleSystem.of(crs);
        final GeometryFactory factory = GeometryFactory.DEFAULT;
        final List<Curve> parts = new ArrayList<>();
        final List<Vector<?>> line = new ArrayList<>();
        for (final Vector<?>[] piece : pieces) {
            if (piece.length == 2) {
                if (line.isEmpty()) line.add(piece[0]);
                line.add(piece[1]);
                continue;
            }
            if (!line.isEmpty()) {
                parts.add(factory.createLineString(factory.createDataPoints(NDArrays.of(line, system, DataType.DOUBLE))));
                line.clear();
            }
            parts.add(factory.createBezier(factory.createDataPoints(NDArrays.of(List.of(piece[0], piece[2]), system, DataType.DOUBLE)),
                    NDArrays.of(Arrays.asList(piece), system, DataType.DOUBLE), new double[] {0, 1}, 2, null, null, null, null));
        }
        if (!line.isEmpty()) {
            parts.add(factory.createLineString(factory.createDataPoints(NDArrays.of(line, system, DataType.DOUBLE))));
        }
        return factory.createCompoundCurve(crs, parts.toArray(Curve[]::new));
    }

    /**
     * Fits a straight segment or a quadratic curve on the positions from {@code start} to {@code end} inclusive,
     * or splits them in two sections fitted recursively. The fitted pieces are added to the given list as
     * 2 positions for a segment, or 3 control points for a quadratic curve.
     *
     * @param  positions       all positions of the line string.
     * @param  distances       distance of each position from the start, along the line string.
     * @param  lineTolerance2  square of the line tolerance.
     * @param  curveTolerance2 square of the curve tolerance.
     * @param  pieces          where to add the fitted pieces.
     */
    private static void fit(final Vector<?>[] positions, final double[] distances, final int start, final int end,
                            final double lineTolerance2, final double curveTolerance2, final List<Vector<?>[]> pieces)
    {
        final Vector<?> a = positions[start];
        final Vector<?> b = positions[end];
        final double length = distances[end] - distances[start];
        // Straight segment, and the position the farthest from it.
        int farthest = -1;
        double error = 0;
        for (int i = start + 1; i < end; i++) {
            final double d2 = positions[i].distanceSquare(a.lerp(b, (distances[i] - distances[start]) / length));
            if (d2 > error) {
                error = d2;
                farthest = i;
            }
        }
        if (error <= lineTolerance2) {
            pieces.add(new Vector<?>[] {a, b});
            return;
        }
        // Quadratic curve passing through the farthest position, at its fraction t of the section.
        final double t = (distances[farthest] - distances[start]) / length;
        final Vector<?> control = positions[farthest].combine(1, a, -(1 - t) * (1 - t)).combine(1, b, -t * t).scale(1 / (2 * (1 - t) * t));
        int worst = farthest;
        error = 0;
        for (int i = start + 1; i < end; i++) {
            final double s = (distances[i] - distances[start]) / length;
            final Vector<?> q = a.copy(DataType.DOUBLE).scale((1 - s) * (1 - s)).combine(1, control, 2 * (1 - s) * s).combine(1, b, s * s);
            final double d2 = positions[i].distanceSquare(q);
            if (d2 > error) {
                error = d2;
                worst = i;
            }
        }
        if (error <= curveTolerance2) {
            pieces.add(new Vector<?>[] {a, control, b});
            return;
        }
        final int split = (farthest + worst) / 2;
        fit(positions, distances, start, split, lineTolerance2, curveTolerance2, pieces);
        fit(positions, distances, split, end,   lineTolerance2, curveTolerance2, pieces);
    }

    @Override
    default Envelope getEnvelope() {
        DataPoints points = getDataPoints();
        if (points.isEmpty()) {
            return null;
        }
        return points.getEnvelope();
    }

}
