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
import org.opengis.geometry.Envelope;
import org.opengis.metadata.extent.GeographicBoundingBox;
import org.opengis.referencing.ReferenceSystem;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.coverage.grid.IncompleteGridGeometryException;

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
     * @throws IncompleteGridGeometryException if this domain is a grid geometry with no <abbr>CRS</abbr>.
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
     * @throws IncompleteGridGeometryException if this domain is a grid geometry with no envelope.
     */
    public abstract Envelope getEnvelope();

    /**
     * Returns the approximate latitude and longitude coordinates of the domain.
     * The prime meridian is Greenwich, but the geodetic reference frame is not necessarily <abbr>WGS</abbr> 1984.
     * This is typically computed from the {@linkplain #getEnvelope() envelope} if the coordinate reference system
     * contains an horizontal component such as a geographic or projected <abbr>CRS</abbr>.
     *
     * @return the geographic bounding box in real world coordinates.
     */
    public abstract Optional<GeographicBoundingBox> getGeographicExtent();

    /**
     * Returns the start time and end time of coordinates of the domain.
     * If the domain has no temporal dimension, then this method returns an empty array.
     * If only the start time or end time is defined, then the array has a length of 1.
     * Otherwise, this method returns an array of length 2 with the start time (inclusive)
     * in the first element and the end time (exclusive) in the last element.
     *
     * @return time range as an array of length 0 (if none), 1 or 2.
     */
    public abstract Temporal[] getTemporalExtent();
}
