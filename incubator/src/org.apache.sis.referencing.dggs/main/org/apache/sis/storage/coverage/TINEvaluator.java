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
package org.apache.sis.storage.coverage;

import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import org.opengis.coverage.CannotEvaluateException;
import org.opengis.coverage.PointOutsideCoverageException;
import org.opengis.geometry.DirectPosition;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.TransformException;
import org.opengis.util.FactoryException;
import org.apache.sis.coverage.BandedCoverage;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.Vector;
import org.apache.sis.referencing.CRS;


/**
 * Computes the sample values of a TIN coverage at arbitrary positions.
 * The values are interpolated inside the triangle that contains the position.
 *
 * <ul>
 *   <li>Wraparound is not supported.</li>
 *   <li>Not thread-safe: use one evaluator per thread.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see "ISO-19123-1:2023 section 9.2"
 */
public final class TINEvaluator implements BandedCoverage.Evaluator {
    /**
     * The coverage to evaluate.
     */
    private final TINCoverage coverage;

    /**
     * The coordinate reference system of the coverage.
     */
    private final CoordinateReferenceSystem crs;

    /**
     * The horizontal component of {@link #crs}, or {@code null} if none.
     */
    private final CoordinateReferenceSystem crs2D;

    /**
     * Name of the attribute read for each sample dimension.
     */
    private final String[] attributes;

    /**
     * Area where to search for triangles, reused for each evaluation.
     */
    private final GeneralEnvelope search;

    /**
     * Whether to return {@code null} instead of throwing an exception for positions outside the coverage.
     */
    private boolean nullIfOutside;

    /**
     * Tolerance in horizontal CRS units, or NaN for a tolerance derived from each position.
     */
    private double epsilon = Double.NaN;

    /**
     * CRS of the last evaluated position, cached with its transform to {@link #crs2D}.
     */
    private CoordinateReferenceSystem lastCRS;

    /**
     * Transform from {@link #lastCRS} to {@link #crs2D}, or {@code null} for identity.
     */
    private MathTransform lastTransform;

    /**
     * Creates an evaluator for the given coverage.
     *
     * @param coverage  the coverage to evaluate.
     */
    TINEvaluator(final TINCoverage coverage) {
        this.coverage = coverage;
        crs = coverage.getDomain().getReferenceSystem();
        crs2D = CRS.getHorizontalComponent(crs);
        final List<SampleDimension> dimensions = coverage.getSampleDimensions();
        attributes = new String[dimensions.size()];
        for (int i = 0; i < attributes.length; i++) {
            attributes[i] = dimensions.get(i).getName().toString();
        }
        search = (crs2D != null) ? new GeneralEnvelope(crs2D) : new GeneralEnvelope(2);
    }

    @Override
    public TINCoverage getCoverage() {
        return coverage;
    }

    @Override
    public boolean isNullIfOutside() {
        return nullIfOutside;
    }

    @Override
    public void setNullIfOutside(final boolean flag) {
        nullIfOutside = flag;
    }

    /**
     * Returns {@code false}: wraparound is not supported.
     */
    @Override
    public boolean isWraparoundEnabled() {
        return false;
    }

    /**
     * Does nothing: wraparound is not supported.
     */
    @Override
    public void setWraparoundEnabled(final boolean allow) {
    }

    /**
     * Returns the tolerance in units of the horizontal CRS axes.
     *
     * @return the tolerance, or NaN for ten ULP of the evaluated position.
     */
    public double getEpsilon() {
        return epsilon;
    }

    /**
     * Sets the tolerance in units of the horizontal CRS axes.
     * Positions this close to a triangle are considered inside it.
     *
     * @param  epsilon  the tolerance, or NaN for ten ULP of the evaluated position.
     */
    public void setEpsilon(final double epsilon) {
        this.epsilon = epsilon;
    }

    /**
     * Returns the sample values at the given position, one value per sample dimension.
     *
     * @param  position  the position, in any CRS. A {@code null} CRS means the CRS of the coverage.
     * @return the sample values, or {@code null} if the position is outside and {@link #isNullIfOutside()} is true.
     * @throws PointOutsideCoverageException if the position is outside and {@link #isNullIfOutside()} is false.
     * @throws CannotEvaluateException if the position cannot be transformed, or an attribute is missing.
     */
    @Override
    public double[] apply(final DirectPosition position) throws CannotEvaluateException {
        final Point point = evaluate(position);
        if (point == null) {
            return null;
        }
        final double[] samples = new double[attributes.length];
        for (int i = 0; i < samples.length; i++) {
            final Vector<?> value = point.getAttribute(attributes[i]);
            if (value == null) {
                throw new CannotEvaluateException("No attribute named \"" + attributes[i] + "\" in the TIN.");
            }
            samples[i] = value.get(0);
        }
        return samples;
    }

    /**
     * Returns the point of the TIN at the given horizontal position, with all attributes interpolated.
     *
     * @param  position  the position, in any CRS. A {@code null} CRS means the CRS of the coverage.
     * @return the interpolated point, or {@code null} if the position is outside and {@link #isNullIfOutside()} is true.
     * @throws PointOutsideCoverageException if the position is outside and {@link #isNullIfOutside()} is false.
     * @throws CannotEvaluateException if the position cannot be transformed.
     */
    public Point evaluate(DirectPosition position) throws CannotEvaluateException {
        final MathTransform transform = transform(position.getCoordinateReferenceSystem());
        if (transform != null) {
            try {
                position = transform.transform(position, null);
            } catch (TransformException e) {
                throw new CannotEvaluateException(e.getMessage(), e);
            }
        }
        final double x = position.getCoordinate(0);
        final double y = position.getCoordinate(1);
        final double tolerance = Double.isFinite(epsilon) ? epsilon : Math.max(Math.ulp(x), Math.ulp(y)) * 10;
        search.setRange(0, x - tolerance, x + tolerance);
        search.setRange(1, y - tolerance, y + tolerance);
        try (Stream<Triangle> triangles = coverage.getPatches(search)) {
            final Iterator<Triangle> it = triangles.iterator();
            while (it.hasNext()) {
                final Triangle triangle = it.next();
                final DataPoints corners = triangle.getExteriorRing().getDataPoints();
                final Vector<?> a = corners.getPosition(0);
                final Vector<?> b = corners.getPosition(1);
                final Vector<?> c = corners.getPosition(2);
                final double[] weights = Triangle.getBarycentricValue2D(
                        a.get(0), a.get(1), b.get(0), b.get(1), c.get(0), c.get(1), x, y, tolerance, true);
                if (weights != null) {
                    return triangle.interpolate(weights);
                }
            }
        } catch (TransformException e) {
            throw new CannotEvaluateException(e.getMessage(), e);
        }
        if (nullIfOutside) {
            return null;
        }
        throw new PointOutsideCoverageException("Position outside the TIN.", position);
    }

    /**
     * Returns the transform from the given CRS to the horizontal CRS of the coverage.
     *
     * @param  source  CRS of the evaluated position, or {@code null}.
     * @return the transform, or {@code null} for identity.
     */
    private MathTransform transform(final CoordinateReferenceSystem source) throws CannotEvaluateException {
        if (source == null) {
            return null;
        }
        if (source != lastCRS) {
            MathTransform transform = null;
            if (crs2D != null && !Geometries.isUndefined(source) && !CRS.equivalent(source, crs) && !CRS.equivalent(source, crs2D)) {
                try {
                    transform = CRS.findOperation(source, crs2D, null).getMathTransform();
                } catch (FactoryException e) {
                    throw new CannotEvaluateException(e.getMessage(), e);
                }
            }
            lastTransform = transform;
            lastCRS = source;
        }
        return lastTransform;
    }
}
