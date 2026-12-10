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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.TransformException;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.surface.PreparedTIN;
import org.apache.sis.geometries.surface.TIN;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.Maths;
import org.apache.sis.maths.Vector;
import org.apache.sis.util.collection.BackingStoreException;


/**
 * A coverage whose domain is a triangulated irregular network (TIN).
 * Sample values are attributes of the triangle corners, interpolated inside each triangle.
 *
 * <ul>
 *   <li>Each sample dimension reads the attribute of the same name, which must have one component.</li>
 *   <li>The first two coordinates of the CRS are the horizontal ones. Only those are used for
 *       finding the triangle that contains a position.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see "ISO-19123-1:2023 section 9.3.3"
 */
public abstract class TINCoverage extends GeometricCoverage {
    /**
     * Index over the triangles, created when first needed.
     */
    private PreparedTIN index;

    /**
     * The domain, computed when first needed.
     */
    private GeometricDomain domain;

    /**
     * Creates a new TIN coverage.
     */
    protected TINCoverage() {
    }

    /**
     * Returns the TINs which are the domain of this coverage.
     *
     * @return the TINs, never null.
     */
    public abstract GeometryCollection<? extends TIN> getGeometry();

    /**
     * Returns the coordinate reference system of the {@linkplain #getDomain() domain}.
     */
    @Override
    @SuppressWarnings("deprecation")
    public CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return getDomain().getReferenceSystem();
    }

    /**
     * Returns the domain of this coverage.
     * The default implementation takes the CRS of the TINs, computes their envelope and estimates the resolution
     * as the square root of the mean horizontal triangle area.
     *
     * <ul>
     *   <li>The resolution is an estimation, available only through {@code getResolution(true)}.</li>
     *   <li>The resolution of non-horizontal axes is NaN.</li>
     * </ul>
     *
     * @return the domain of this coverage.
     */
    @Override
    public synchronized GeometricDomain getDomain() {
        if (domain == null) {
            domain = new GeometricDomain(getGeometry().getCoordinateReferenceSystem(), GeometryType.TIN,
                                         computeEnvelope(), null, estimateResolution(), true);
        }
        return domain;
    }

    /**
     * Returns the union of the envelopes of all TINs, or {@code null} if there is no TIN.
     */
    private Envelope computeEnvelope() {
        GeneralEnvelope envelope = null;
        for (final TIN tin : getGeometry()) {
            final Envelope e = tin.getEnvelope();
            if (envelope == null) {
                envelope = new GeneralEnvelope(e);
            } else {
                envelope.add(e);
            }
        }
        return envelope;
    }

    /**
     * Returns the square root of the mean horizontal triangle area for the two horizontal axes
     * and NaN for the other axes, or {@code null} if there is no triangle with a finite area.
     */
    private double[] estimateResolution() {
        double sum = 0;
        long count = 0;
        int dimension = 2;
        for (final TIN tin : getGeometry()) {
            for (int i = 0, n = tin.getNumPatches(); i < n; i++) {
                final DataPoints corners = tin.getPatchN(i).getExteriorRing().getDataPoints();
                final Vector<?> a = corners.getPosition(0);
                final double area = Math.abs(Maths.calculateArea(List.of(a, corners.getPosition(1), corners.getPosition(2), a)));
                if (Double.isFinite(area)) {
                    sum += area;
                    count++;
                    dimension = a.getDimension();
                }
            }
        }
        if (count == 0) {
            return null;
        }
        final double[] resolution = new double[Math.max(2, dimension)];
        Arrays.fill(resolution, Double.NaN);
        resolution[0] = resolution[1] = Math.sqrt(sum / count);
        return resolution;
    }

    /**
     * Returns the envelope of the {@linkplain #getDomain() domain}.
     */
    @Override
    public Optional<Envelope> getEnvelope() {
        return Optional.ofNullable(getDomain().getEnvelope());
    }

    /**
     * Returns the triangles whose bounding box intersects the given area.
     * The default implementation uses a {@link PreparedTIN} index created on first use.
     * Subclasses can override this method with a faster lookup.
     *
     * @param  area  the area of interest, or {@code null} for all triangles.
     * @return the triangles in the area. The stream should be closed after use.
     * @throws TransformException if the area cannot be transformed to the CRS of this coverage.
     */
    public Stream<Triangle> getPatches(final Envelope area) throws TransformException {
        final PreparedTIN tin = index();
        return (tin == null) ? Stream.empty() : tin.getPatches(area);
    }

    /**
     * Returns the index over all triangles, or {@code null} if there is no TIN.
     */
    private synchronized PreparedTIN index() {
        if (index == null) {
            final List<TIN> tins = new ArrayList<>();
            for (final TIN tin : getGeometry()) {
                tins.add(tin);
            }
            if (!tins.isEmpty()) {
                index = PreparedTIN.create(tins);
            }
        }
        return index;
    }

    /**
     * Returns all triangles. The sample values are the attributes of the triangle corners.
     *
     * @return all triangles of this coverage.
     *
     * @see "ISO-19123-1:2023 section D.4.7"
     */
    @Override
    public Stream<Geometry> values() {
        try {
            return getPatches(null).map(Geometry.class::cast);
        } catch (TransformException e) {
            throw new BackingStoreException(e);
        }
    }

    /**
     * Creates a new evaluator of sample values at arbitrary positions.
     *
     * @return a new evaluator, not thread-safe.
     */
    @Override
    public TINEvaluator evaluator() {
        return new TINEvaluator(this);
    }
}
