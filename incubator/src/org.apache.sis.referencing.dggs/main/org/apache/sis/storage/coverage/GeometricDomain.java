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
import java.util.Optional;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometry.Envelopes;
import org.apache.sis.metadata.iso.extent.DefaultGeographicBoundingBox;
import org.apache.sis.referencing.CommonCRS;
import org.apache.sis.storage.DataStoreException;
import org.opengis.geometry.Envelope;
import org.opengis.metadata.extent.GeographicBoundingBox;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.TransformException;

/**
 *
 * @author Johann Sorel (Geomatys)
 */
public final class GeometricDomain extends DomainExt {

    private final CoordinateReferenceSystem crs;
    private final GeometryType geomType;
    private final Envelope envelope;
    private final Temporal[] temporalExtent;

    public GeometricDomain(CoordinateReferenceSystem crs, GeometryType geomType, Envelope envelope, Temporal[] temporalExtent) {
        this.crs = crs;
        this.geomType = geomType;
        this.envelope = envelope;
        this.temporalExtent = temporalExtent;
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

    @Override
    public double[] getResolution(boolean allowEstimate) throws DataStoreException {
        throw new UnsupportedOperationException("Not supported yet.");
    }

}
