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
package org.apache.sis.geometries.internal.shared;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.measure.Quantity;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.Curve;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.curve.KnotType;
import org.apache.sis.geometries.operation.DeBoorAlgorithm;
import org.apache.sis.geometries.surface.BSplineSurfaceForm;
import org.apache.sis.geometries.surface.NurbSurface;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.NDRange;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vectors;


/**
 * NURBS surface: tensor product of two directions (u, v), each one with its own degree and its own knot vector.
 * The control points form a grid controlPoints[i][j] (i = u direction, j = v direction).
 *
 * @author Johann Sorel (Geomatys)
 */
public non-sealed class DefaultNurbSurface extends AbstractGeometry implements NurbSurface {

    /**
     * Reference system of the control points, or {@code null} if unspecified.
     */
    private final CoordinateReferenceSystem crs;
    final Vector<?>[][] controlPoints;
    final double[][] weights;
    final double[] knotsU;
    final double[] knotsV;
    final int degree;

    /**
     * The control points with their attributes, row-major with the rows along <var>v</var>,
     * or {@code null} if this surface was created from a grid of positions only.
     */
    private final DataPoints points;

    public DefaultNurbSurface(final CoordinateReferenceSystem crs, final Vector<?>[][] controlPoints, final double[][] weights,
            final double[] knotsU, final double[] knotsV, final int degree) {
        this.crs = crs;
        this.controlPoints = controlPoints;
        this.weights = weights;
        this.knotsU = knotsU;
        this.knotsV = knotsV;
        this.degree = degree;
        this.points = null;
    }

    /**
     * Creates a NURBS surface from control points stored row-major, as in a well-known text:
     * the column index runs along <var>u</var> and the row index along <var>v</var>.
     * The data points may carry attributes other than the positions, such as texture coordinates,
     * which are kept and returned by {@link #getDataPoints()}.
     *
     * @param  points   the control points, {@code rows} × {@code columns} of them.
     * @param  rows     number of control points along <var>v</var>.
     * @param  columns  number of control points along <var>u</var>.
     * @param  weights  weight of each control point in the order of the points, or {@code null} for weights of 1.
     * @param  knotsU   knot values along <var>u</var>: {@code columns + degree + 1} of them.
     * @param  knotsV   knot values along <var>v</var>: {@code rows + degree + 1} of them.
     * @param  degree   degree of the basis functions in both directions.
     */
    public DefaultNurbSurface(final DataPoints points, final int rows, final int columns, final double[] weights,
            final double[] knotsU, final double[] knotsV, final int degree) {
        if (points.size() != (long) rows * columns) {
            throw new IllegalArgumentException("Expected " + rows + " × " + columns + " control points, found " + points.size() + '.');
        }
        if (knotsU.length != columns + degree + 1 || knotsV.length != rows + degree + 1) {
            throw new IllegalArgumentException("The number of knots does not match the control points and the degree.");
        }
        if (weights != null && weights.length != rows * columns) {
            throw new IllegalArgumentException("Expected one weight per control point.");
        }
        final Array positions = points.getAttributeArray(DataPointsType.ATT_POSITION);
        this.crs = points.getCoordinateReferenceSystem();
        this.controlPoints = new Vector<?>[columns][rows];
        this.weights = new double[columns][rows];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                final int i = r * columns + c;
                controlPoints[c][r] = positions.get(i);
                this.weights[c][r] = (weights != null) ? weights[i] : 1;
            }
        }
        this.knotsU = knotsU.clone();
        this.knotsV = knotsV.clone();
        this.degree = degree;
        this.points = points;
    }

    /**
     * Returns a copy of the weights of the control points, the first index running along <var>u</var>
     * and the second one along <var>v</var>, as the control points given to the first constructor.
     *
     * @return the weights of the control points.
     */
    public double[][] getWeights() {
        final double[][] copy = new double[weights.length][];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = weights[i].clone();
        }
        return copy;
    }

    /**
     * Evaluates the point S(u,v) of the surface at the given parameters.
     *
     * Principle: the formula S(u,v) = ΣΣ N_i,p(u) N_j,q(v) Pw_ij is computed as two passes of the "classical" De Boor
     * algorithm in homogeneous coordinates: 1) for each row i, evaluate a curve along v -> one homogeneous point Q_i
     * per row (this "flattens" the v direction) 2) then evaluate a curve along u using the Q_i as homogeneous control
     * points and only dehomogenize at the very end — exactly the same principle as for curves, just applied twice.
     *
     * N_i,p(u) and N_j,q(v) vanish outside of their support, so only degreeU+1 rows and, within each of them, degreeV+1
     * columns actually contribute. They are selected first through {@link DeBoorAlgorithm#findKnotSpan}, then De Boor's
     * recursion is run on that small window only, through {@link DeBoorAlgorithm#evaluateWindow} — instead of walking
     * the whole grid. The cost is therefore O(degreeU × degreeV) instead of O(rows × cols), independently of the grid
     * size.
     */
    public Vector<?> evaluate(final double u, final double v) {
        final int rows = controlPoints.length;
        final int spatialDim = controlPoints[0][0].getDimension();

        final int ku = DeBoorAlgorithm.findKnotSpan(u, knotsU, degree, rows - 1);

        final Vector<?>[] windowU = new Vector<?>[degree + 1];
        for (int t = 0; t <= degree; t++) {
            final int i = ku - degree + t;
            windowU[t] = evaluateRowAlongV(controlPoints[i], weights[i], v, knotsV, degree);
        }

        final Vector<?> result = DeBoorAlgorithm.evaluateWindow(u, windowU, knotsU, degree, ku);
        return DefaultNurbCurve.fromHomogeneous(result, spatialDim);
    }

    /**
     * Evaluates, for a single row of the grid, the homogeneous point along v (degreeV+1 window only).
     */
    private static Vector<?> evaluateRowAlongV(final Vector<?>[] rowControlPoints, final double[] rowWeights,
            final double v, final double[] knotsV, final int degreeV) {
        final int cols = rowControlPoints.length;
        final int kv = DeBoorAlgorithm.findKnotSpan(v, knotsV, degreeV, cols - 1);

        final Vector<?>[] windowV = new Vector<?>[degreeV + 1];
        for (int t = 0; t <= degreeV; t++) {
            final int j = kv - degreeV + t;
            windowV[t] = DefaultNurbCurve.toHomogeneous(rowControlPoints[j], rowWeights[j]);
        }
        return DeBoorAlgorithm.evaluateWindow(v, windowV, knotsV, degreeV, kv);
    }

    /**
     * Partial derivatives {Su, Sv} at point (u,v) — the two vectors tangent to the surface.
     *
     * Same principle as for curves (differentiation of the homogeneous surface then the quotient rule), applied in each
     * direction:
     *
     * - For Su: the v direction is flattened first (as in {@link #evaluate}), which yields a homogeneous curve in u; it
     * is then differentiated with the same formula as for curves. - For Sv: symmetrically, u is flattened first, then
     * the differentiation happens in v.
     *
     * Unlike {@link #evaluate} (optimized to a local window), this method rebuilds the complete flattened curve in each
     * direction, because the differentiation formula needs the whole knot vector in order to stay correct at the window
     * boundaries.
     */
    public Vector<?>[] derivative(final double u, final double v) {
        final int rows = controlPoints.length;
        final int cols = controlPoints[0].length;
        final int spatialDim = controlPoints[0][0].getDimension();

        // Flatten v -> a homogeneous curve along u (one value per row)
        final Vector<?>[] alongU = new Vector<?>[rows];
        for (int i = 0; i < rows; i++) {
            final Vector<?>[] rowHom = new Vector<?>[cols];
            for (int j = 0; j < cols; j++) {
                rowHom[j] = DefaultNurbCurve.toHomogeneous(controlPoints[i][j], weights[i][j]);
            }
            alongU[i] = DeBoorAlgorithm.evaluate(v, rowHom, knotsV, degree);
        }
        final Vector<?> Sw = DeBoorAlgorithm.evaluate(u, alongU, knotsU, degree);
        final double w = Sw.get(spatialDim);
        final double[] Suv = new double[spatialDim];
        for (int c = 0; c < spatialDim; c++) {
            Suv[c] = Sw.get(c) / w;
        }

        final Vector<?> su = partialDerivative(u, alongU, knotsU, degree, w, Suv, spatialDim);

        // Flatten u -> a homogeneous curve along v (one value per column)
        final Vector<?>[] alongV = new Vector<?>[cols];
        for (int j = 0; j < cols; j++) {
            final Vector<?>[] colHom = new Vector<?>[rows];
            for (int i = 0; i < rows; i++) {
                colHom[i] = DefaultNurbCurve.toHomogeneous(controlPoints[i][j], weights[i][j]);
            }
            alongV[j] = DeBoorAlgorithm.evaluate(u, colHom, knotsU, degree);
        }
        final Vector<?> sv = partialDerivative(v, alongV, knotsV, degree, w, Suv, spatialDim);

        return new Vector<?>[]{su, sv};
    }

    /**
     * Differentiates the "flattened" homogeneous curve (already in homogeneous coordinates) and applies the quotient
     * rule.
     */
    private static Vector<?> partialDerivative(final double param, final Vector<?>[] flattenedHomogeneous, final double[] knots, final int degree,
            final double w, final double[] surfacePoint, final int spatialDim) {
        if (degree == 0) {
            return Vectors.create(spatialDim, DataType.DOUBLE);
        }

        final Vector<?>[] derivCtrl = DeBoorAlgorithm.derivativeControlPoints(flattenedHomogeneous, knots, degree);
        final double[] derivKnots = Arrays.copyOfRange(knots, 1, knots.length - 1);
        final Vector<?> deriv = DeBoorAlgorithm.evaluate(param, derivCtrl, derivKnots, degree - 1);

        final double wDeriv = deriv.get(spatialDim);
        final double[] result = new double[spatialDim];
        for (int c = 0; c < spatialDim; c++) {
            result[c] = (deriv.get(c) - wDeriv * surfacePoint[c]) / w;
        }
        return Vectors.create(result, DataType.DOUBLE);
    }

    /**
     * Unit normal at point (u,v) — defined for a 3D surface only.
     */
    public Vector<?> normal(final double u, final double v) {
        final Vector<?>[] d = derivative(u, v);
        return d[0].cross(d[1]).normalize();
    }

    public double domainStartU() {
        return knotsU[degree];
    }

    public double domainEndU() {
        return knotsU[controlPoints.length];
    }

    public double domainStartV() {
        return knotsV[degree];
    }

    public double domainEndV() {
        return knotsV[controlPoints[0].length];
    }

    // ------------------------------------------------------------------
    // Subdivision
    // ------------------------------------------------------------------
    /**
     * Splits this surface in two halves along the u direction, at the given u value.
     * Trick: each column of the grid IS a curve in u,
     * so {@link DefaultNurbCurve#subdivide(double)} is reused directly, column by column.
     * The resulting left/right knot vector is the same for every column
     * (it depends only on u and on the original knot vector), so it can be collected once.
     *
     * @param u parameter at which to split the surface
     * @return the two halves, in parameter order
     */
    public DefaultNurbSurface[] subdivideU(final double u) {
        final int rows = controlPoints.length, cols = controlPoints[0].length;
        Vector<?>[][] leftCtrl = null, rightCtrl = null;
        double[][] leftW = null, rightW = null;
        double[] leftKnots = null, rightKnots = null;

        for (int j = 0; j < cols; j++) {
            final Vector<?>[] colCtrl = new Vector<?>[rows];
            final double[] colW = new double[rows];
            for (int i = 0; i < rows; i++) {
                colCtrl[i] = controlPoints[i][j];
                colW[i] = weights[i][j];
            }

            final DataPoints colDp = new ArrayDataPoints(
                NDArrays.of(List.of(colCtrl),
                SampleSystem.of(getCoordinateReferenceSystem()),
                colCtrl[0].getDataType()));
            final DefaultNurbCurve[] halves = new DefaultNurbCurve(colDp, colW, knotsU, degree).subdivide(u);

            if (leftCtrl == null) {
                leftCtrl = new Vector<?>[halves[0].nbCtrlPts][cols];
                leftW = new double[halves[0].nbCtrlPts][cols];
                rightCtrl = new Vector<?>[halves[1].nbCtrlPts][cols];
                rightW = new double[halves[1].nbCtrlPts][cols];
                leftKnots = halves[0].knots;
                rightKnots = halves[1].knots;
            }
            for (int i = 0; i < halves[0].nbCtrlPts; i++) {
                leftCtrl[i][j] = halves[0].controlPoints[i];
                leftW[i][j] = halves[0].weights[i];
            }
            for (int i = 0; i < halves[1].nbCtrlPts; i++) {
                rightCtrl[i][j] = halves[1].controlPoints[i];
                rightW[i][j] = halves[1].weights[i];
            }
        }

        return new DefaultNurbSurface[]{
            new DefaultNurbSurface(crs, leftCtrl, leftW, leftKnots, knotsV, degree),
            new DefaultNurbSurface(crs, rightCtrl, rightW, rightKnots, knotsV, degree)
        };
    }

    /**
     * Same as {@link #subdivideU} but along the v direction (each ROW is a curve in v).
     */
    public DefaultNurbSurface[] subdivideV(final double v) {
        final int rows = controlPoints.length;
        Vector<?>[][] leftCtrl = null, rightCtrl = null;
        double[][] leftW = null, rightW = null;
        double[] leftKnots = null, rightKnots = null;

        for (int i = 0; i < rows; i++) {

            final DataPoints dp = new ArrayDataPoints(
                NDArrays.of(List.of(controlPoints[i]),
                SampleSystem.of(getCoordinateReferenceSystem()),
                controlPoints[i][0].getDataType()));

            final DefaultNurbCurve[] halves = new DefaultNurbCurve(dp, weights[i], knotsV, degree).subdivide(v);

            if (leftCtrl == null) {
                leftCtrl = new Vector<?>[rows][halves[0].nbCtrlPts];
                leftW = new double[rows][halves[0].controlPoints.length];
                rightCtrl = new Vector<?>[rows][halves[1].nbCtrlPts];
                rightW = new double[rows][halves[1].controlPoints.length];
                leftKnots = halves[0].knots;
                rightKnots = halves[1].knots;
            }
            leftCtrl[i] = halves[0].controlPoints;
            leftW[i] = halves[0].weights;
            rightCtrl[i] = halves[1].controlPoints;
            rightW[i] = halves[1].weights;
        }

        return new DefaultNurbSurface[]{
            new DefaultNurbSurface(crs, leftCtrl, leftW, knotsU, leftKnots, degree),
            new DefaultNurbSurface(crs, rightCtrl, rightW, knotsU, rightKnots, degree)
        };
    }


    /**
     * Returns the reference system of the control points, or an undefined one if they have none.
     */
    @Override
    public CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return Geometries.orUndefinedCRS(crs, controlPoints[0][0].getDimension());
    }

    /**
     * Bounding box of the control points, which contains the surface (convex hull property).
     *
     * @return the bounding box of this surface
     */
    public NDRange getEnvelope() {
        final Vector<?> start = controlPoints[0][0].copy(DataType.DOUBLE);
        final NDRange bbox = new NDRange(getCoordinateReferenceSystem(), start, start);
        for (final Vector<?>[] row : controlPoints) {
            for (final Vector<?> p : row) {
                bbox.add(p);
            }
        }
        return bbox;
    }

    @Override
    public Geometry getBoundary() {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    @Override
    public int getDegree() {
        return degree;
    }

    /**
     * Returns a copy of the knot vectors, the one of the <var>u</var> parameter first.
     */
    @Override
    public List<double[]> getKnots() {
        return List.of(knotsU.clone(), knotsV.clone());
    }

    /**
     * Returns {@link KnotType#NON_UNIFORM}, the general case which makes no assumption
     * on the spacing and multiplicity of the knots.
     */
    @Override
    public KnotType getKnotSpec() {
        return KnotType.NON_UNIFORM;
    }

    /**
     * Returns {@link BSplineSurfaceForm#UNSPECIFIED}: this surface is not known to approximate
     * any particular surface.
     */
    @Override
    public BSplineSurfaceForm getSurfaceForm() {
        return BSplineSurfaceForm.UNSPECIFIED;
    }

    @Override
    public Quantity<?> getArea() {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    /**
     * Returns the number of control points along the <var>u</var> direction.
     */
    @Override
    public int getRows() {
        return controlPoints.length;
    }

    /**
     * Returns the number of control points along the <var>v</var> direction.
     */
    @Override
    public int getColumns() {
        return controlPoints[0].length;
    }

    /**
     * Returns a copy of the control points in row-major order, without their weights.
     */
    @Override
    public Array getControlPoints() {
        final var positions = new ArrayList<Vector<?>>(getRows() * getColumns());
        for (final Vector<?>[] row : controlPoints) {
            positions.addAll(Arrays.asList(row));
        }
        return NDArrays.of(positions, SampleSystem.of(getCoordinateReferenceSystem()), controlPoints[0][0].getDataType());
    }

    /**
     * Returns whether this surface has no control point. Overridden because the default
     * implementation uses the {@linkplain #getDataPoints() data points}, which are not supported yet.
     */
    @Override
    public boolean isEmpty() {
        return controlPoints.length == 0 || controlPoints[0].length == 0;
    }

    /**
     * Returns the control points, row-major with the column index running along <var>u</var>
     * and the row index along <var>v</var>. If this surface was created from data points,
     * they are returned with all their attributes; otherwise they carry the positions only.
     */
    @Override
    public DataPoints getDataPoints() {
        if (points != null) {
            return points;
        }
        final int columns = controlPoints.length, rows = controlPoints[0].length;
        final var positions = new ArrayList<Vector<?>>(rows * columns);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                positions.add(controlPoints[c][r]);
            }
        }
        final Array array = NDArrays.of(positions, SampleSystem.of(getCoordinateReferenceSystem()), controlPoints[0][0].getDataType());
        return new ArrayDataPoints(array);
    }

    @Override
    public Curve getHorizontalCurve(double v) {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    @Override
    public Curve getVerticalCurve(double u) {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    /**
     * Returns the position of this surface at the given parameters, computed by {@link #evaluate(double, double)}.
     */
    @Override
    public Vector<?> getSurface(double u, double v) {
        return evaluate(u, v);
    }

}
