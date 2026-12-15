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

import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import java.util.Optional;
import org.opengis.geometry.Envelope;
import org.opengis.metadata.extent.GeographicBoundingBox;
import org.opengis.metadata.identification.Resolution;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.TransformException;
import org.apache.sis.coverage.Domain;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometry.Envelopes;
import org.apache.sis.metadata.iso.extent.DefaultGeographicBoundingBox;
import org.apache.sis.metadata.iso.identification.DefaultResolution;
import org.apache.sis.referencing.CommonCRS;
import org.apache.sis.referencing.internal.shared.TemporalAccessor;


/**
 * Domain of a coverage whose locations are geometries.
 *
 * @author Johann Sorel (Geomatys)
 */
public final class GeometricDomain extends Domain {

    private final CoordinateReferenceSystem crs;
    private final GeometryType geomType;
    private final Envelope envelope;
    private final Temporal[] temporalExtent;

    /**
     * Resolution in units of the CRS axes, or {@code null} if unknown.
     */
    private final double[] resolution;

    /**
     * Whether {@link #resolution} is an estimation, for example an average.
     */
    private final boolean estimated;

    /**
     * Creates a domain of unknown resolution.
     *
     * @param crs             coordinate reference system of the geometries.
     * @param geomType        type of the geometries.
     * @param envelope        envelope of all geometries.
     * @param temporalExtent  temporal extent, or {@code null} if none.
     */
    public GeometricDomain(CoordinateReferenceSystem crs, GeometryType geomType, Envelope envelope, Temporal[] temporalExtent) {
        this(crs, geomType, envelope, temporalExtent, null, false);
    }

    /**
     * Creates a domain with the given resolution.
     *
     * @param crs             coordinate reference system of the geometries.
     * @param geomType        type of the geometries.
     * @param envelope        envelope of all geometries.
     * @param temporalExtent  temporal extent, or {@code null} if none.
     * @param resolution      resolution in units of the CRS axes, or {@code null} if unknown.
     * @param estimated       whether the resolution is an estimation, for example an average.
     */
    public GeometricDomain(CoordinateReferenceSystem crs, GeometryType geomType, Envelope envelope, Temporal[] temporalExtent,
                           double[] resolution, boolean estimated)
    {
        if (crs != null && resolution != null && resolution.length != crs.getCoordinateSystem().getDimension()) {
            throw new IllegalArgumentException("Resolution length " + resolution.length
                    + " does not match the CRS dimension " + crs.getCoordinateSystem().getDimension());
        }
        this.crs = crs;
        this.geomType = geomType;
        this.envelope = envelope;
        this.temporalExtent = (temporalExtent == null) ? new Temporal[0] : temporalExtent.clone();
        this.resolution = (resolution == null) ? null : resolution.clone();
        this.estimated = estimated;
    }

    public GeometryType getGeometryType() {
        return geomType;
    }

    @Override
    public CoordinateReferenceSystem getReferenceSystem() {
        return crs;
    }

    @Override
    public Envelope getEnvelope() {
        return envelope;
    }

    @Override
    public Optional<GeographicBoundingBox> getGeographicExtent() {
        if (envelope != null) {
            final Envelope wgs84;
            try {
                wgs84 = Envelopes.transform(envelope, CommonCRS.WGS84.normalizedGeographic());
                return Optional.of(new DefaultGeographicBoundingBox(wgs84.getMinimum(0), wgs84.getMaximum(0), wgs84.getMinimum(1), wgs84.getMaximum(1)));
            } catch (TransformException ex) {
                System.getLogger(GeometricDomain.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
            }
        }
        return Optional.empty();
    }

    @Override
    public Temporal[] getTemporalExtent() {
        return temporalExtent.clone();
    }

    /**
     * Returns the resolution in units of the CRS axes.
     *
     * @param  allowEstimate  whether an estimated resolution can be returned.
     * @return the resolution, or {@code null} if unknown or if it is an estimation and estimations are not allowed.
     */
    public double[] getResolution(final boolean allowEstimate) {
        if (resolution == null || (estimated && !allowEstimate)) {
            return null;
        }
        return resolution.clone();
    }

    /**
     * Returns an estimation of the spatial (horizontal and vertical) resolution.
     * The resolution can be specified as a distance (for example in kilometers) or as an angle.
     * In the case of three-dimensional grid geometries, the horizontal and vertical resolutions
     * are specified separately using two {@code Resolution} instances.
     *
     * @return resolution as an array of length 0 (if none), 1 (if only horizontal or only vertical) or 2 (if both).
     */
    @Override
    public Resolution[] getSpatialResolution() {
        return DefaultResolution.ofValues(resolution, (crs != null) ? crs.getCoordinateSystem() : null);
    }

    /**
     * Returns an estimation of the temporal period.
     * By default, the period of a grid geometry is a quantity convertible to a fixed number of seconds
     * ({@link java.time.Duration}), but calendar-based periods ({@link java.time.Period}) are also allowed.
     * The array length is usually 0 (no time) or 1, but may also be 2 if the <abbr>CRS</abbr> contains two
     * {@link org.opengis.referencing.crs.TemporalCRS} components (as seen sometime with meteorological data).
     *
     * @return estimation of the temporal period for each temporal axis.
     */
    @Override
    public TemporalAmount[] getTemporalResolution() {
        return TemporalAccessor.getTemporalResolution(resolution, crs);
    }
}
