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
package org.apache.sis.coverage;

import java.util.Optional;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import org.opengis.geometry.Envelope;
import org.opengis.metadata.extent.GeographicExtent;
import org.opengis.metadata.extent.GeographicBoundingBox;
import org.opengis.metadata.identification.Resolution;
import org.opengis.referencing.ReferenceSystem;
import org.opengis.referencing.crs.CoordinateReferenceSystem;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.referencing.gazetteer.ReferenceSystemUsingIdentifiers;


/**
 * The reference system and extent of a coverage.
 * This is a description of the inputs expected by a {@link BandedCoverage}.
 * The outputs are described by {@link SampleDimension}.
 *
 * @author  Martin Desruisseaux (IRD, Geomatys)
 * @version 1.8
 *
 * @since SIS 1.8
 */
public abstract class Domain {
    /**
     * Creates a new domain.
     */
    protected Domain() {
    }

    /**
     * Returns the real world reference system.
     * This is often a {@linkplain CoordinateReferenceSystem Coordinate Reference System},
     * but {@linkplain ReferenceSystemUsingIdentifiers Reference System Using Identifiers}
     * is also allowed.
     *
     * @return the reference system.
     * @throws IllegalStateException if this domain has no reference system.
     */
    public abstract ReferenceSystem getReferenceSystem();

    /**
     * Returns the bounding box of real world coordinates for this domain.
     * The envelope encompasses all cell surfaces, from the left border of leftmost
     * cell to the right border of the rightmost cell and similarly along other axes.
     * If the {@linkplain #getReferenceSystem() reference system of this domain} is a
     * {@linkplain CoordinateReferenceSystem Coordinate Reference System} (<abbr>CRS</abbr>),
     * then the envelope is associated to the same <abbr>CRS</abbr>.
     * Otherwise, an arbitrary <abbr>CRS</abbr> is used.
     *
     * @return the envelope in real world coordinates.
     * @throws IllegalStateException if this domain has no envelope.
     */
    public abstract Envelope getEnvelope();

    /**
     * Returns the approximate horizontal extent of the domain.
     * This is often a {@link GeographicBoundingBox} with latitude and longitude coordinates of the domain,
     * but can also be a polygon or a textual description.
     *
     * @return the geographic bounding box in real world coordinates.
     */
    public abstract Optional<? extends GeographicExtent> getGeographicExtent();

    /**
     * Returns the start time and end time of coordinates of the domain.
     * If the domain has no temporal dimension, then this method returns an empty array.
     * If only the start time or end time is defined, then the array has a length of 1.
     * Otherwise, this method returns an array of length 2 with the start time (inclusive)
     * in the first element and the end time (exclusive) in the last element.
     *
     * @return time range as an array of length 0 (if none), 1 (if point in time) or 2 (if time range).
     */
    public abstract Temporal[] getTemporalExtent();

    /**
     * Returns an estimation of the spatial (horizontal and vertical) resolution.
     * The resolution can be specified as a representative fraction (as used for maps printed on papers),
     * as a distance (for example in kilometers) or as an angle. In the case of three-dimensional domains,
     * the horizontal and vertical resolutions are specified separately using two {@code Resolution} instances.
     *
     * @return resolution as an array of length 0 (if none), 1 (if only horizontal or only vertical) or 2 (if both).
     */
    public abstract Resolution[] getSpatialResolution();

    /**
     * Returns an estimation of the temporal period in a resource.
     * The period can be a quantity convertible to a fixed number of seconds ({@link java.time.Duration}),
     * or can be a component of a calendar system such as months ({@link java.time.Period}) which do not
     * have a fixed duration in seconds.
     *
     * <p>This method returns an empty array if this domain has no temporal resolution.
     * If a temporal resolution is available, the array length is usually 1.
     * The array length may also be 2 if the domain has two temporal axes, as used sometime in meteorological data.
     * For example, the first value can be the temporal resolution of forecasts and the second value the temporal
     * resolution of model runs. In general, callers can just check whether the returned array is empty
     * and, if not empty, assume that the first value is the interesting one.</p>
     *
     * @return estimation of the temporal period in a resource for each temporal axis.
     */
    public abstract TemporalAmount[] getTemporalResolution();
}
