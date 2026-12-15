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
package org.apache.sis.storage.dggs;

import java.util.List;
import java.util.Optional;
import javax.measure.IncommensurableException;
import javax.measure.Quantity;
import org.opengis.geometry.Envelope;
import org.opengis.metadata.extent.GeographicExtent;
import org.opengis.metadata.identification.Resolution;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.TransformException;
import org.opengis.util.FactoryException;
import org.apache.sis.coverage.grid.GridExtent;
import org.apache.sis.coverage.grid.IncompleteGridGeometryException;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.operation.GeometryProcessor;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.measure.NumberRange;
import org.apache.sis.metadata.iso.identification.DefaultResolution;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.CommonCRS;
import org.apache.sis.referencing.dggs.DiscreteGlobalGrid;
import org.apache.sis.referencing.dggs.DiscreteGlobalGridHierarchy;
import org.apache.sis.referencing.dggs.DiscreteGlobalGridReferenceSystem;
import org.apache.sis.referencing.dggs.Zone;
import org.apache.sis.referencing.operation.transform.TransformFactoryException;
import org.apache.sis.storage.rs.CodeTransform;
import org.apache.sis.storage.rs.CodedGeometry;
import org.apache.sis.storage.rs.internal.shared.CodeTransforms;
import org.apache.sis.geometry.wrapper.s2.S2;
import org.apache.sis.util.Utilities;


/**
 * DGGRS coverage geometry.
 *
 * @author Johann Sorel (Geomatys)
 */
public class DiscreteGlobalGridGeometry extends CodedGeometry {

    //computed
    private Integer depth;
    private boolean bboxComputed = false;
    private GeographicExtent geoExtent;

    public static DiscreteGlobalGridGeometry unstructured(DiscreteGlobalGridReferenceSystem dggrs, List<Object> zoneIds, GeographicExtent bbox) {
        if (zoneIds != null) {
            final DiscreteGlobalGridTransform.Unstructured trs = DiscreteGlobalGridTransform.unstructured(dggrs, zoneIds.toArray());
            return new DiscreteGlobalGridGeometry(dggrs, trs.getExtent(), trs, bbox);

        } else {
            return new DiscreteGlobalGridGeometry(dggrs, null, null, bbox);
        }
    }

    public static DiscreteGlobalGridGeometry unstructured(DiscreteGlobalGridReferenceSystem dggrs, GridExtent extent, CodeTransform trs, GeographicExtent bbox) {
        return new DiscreteGlobalGridGeometry(dggrs, extent, trs, bbox);
    }

    public static DiscreteGlobalGridGeometry subZone(DiscreteGlobalGridReferenceSystem dggrs, Object baseZoneId, int relativeDepth) {
        final DiscreteGlobalGridTransform.SubZoneTransform trs = DiscreteGlobalGridTransform.subZone(dggrs, baseZoneId, relativeDepth);
        return new DiscreteGlobalGridGeometry(dggrs, trs.getExtent(), trs, null);
    }

    public static DiscreteGlobalGridGeometry subZones(DiscreteGlobalGridReferenceSystem dggrs, Object[] baseZoneIds, int relativeDepth) {
        DiscreteGlobalGridTransform.SubZoneTransforms trs = DiscreteGlobalGridTransform.subZones(dggrs, baseZoneIds, relativeDepth);
        return new DiscreteGlobalGridGeometry(dggrs, trs.getExtent(), trs, null);
    }

    /**
     * @param dggrs not null
     * @param zoneIds all ids are expected to be at the same depth level
     * @param bbox can be null
     */
    protected DiscreteGlobalGridGeometry(DiscreteGlobalGridReferenceSystem dggrs, List<Object> zoneIds, GeographicExtent bbox) {
        this(dggrs,
             new GridExtent(null, 0, zoneIds.size(), false),
             CodeTransforms.toTransform(dggrs, zoneIds),
             bbox);
    }

    protected DiscreteGlobalGridGeometry(DiscreteGlobalGridReferenceSystem dggrs, GridExtent extent, CodeTransform trs, GeographicExtent geoExtent) {
        super(dggrs, extent, trs, geoExtent);
        this.geoExtent = geoExtent;
        bboxComputed = geoExtent != null;
    }

    /**
     * Returns the DiscreteGlobalGridReferenceSystem.
     *
     * @return DiscreteGlobalGridReferenceSystem, never null
     */
    @Override
    public DiscreteGlobalGridReferenceSystem getReferenceSystem() {
        return (DiscreteGlobalGridReferenceSystem) super.getReferenceSystem();
    }

    /**
     * @return can be null
     */
    public final Object[] getBaseZoneIds() {
        final CodeTransform gridToRS = getGridToRS();
        if (gridToRS instanceof DiscreteGlobalGridTransform t) {
            return t.getBaseZoneIds();
        }
        return null;
    }

    /**
     * @return can be null
     */
    public final Integer getRelativeDepth() {
        final CodeTransform gridToRS = getGridToRS();
        if (gridToRS instanceof DiscreteGlobalGridTransform t) {
            return t.getRelativeDepth();
        }
        return null;
    }

    /**
     * Returns the zones covering this geometry: the base zones if any, otherwise all zones.
     *
     * @return zone identifiers, or {@code null} if this geometry has no zone list.
     */
    private List<Object> coveringZoneIds() {
        final Object[] bases = getBaseZoneIds();
        return (bases == null || bases.length == 0) ? getZoneIds() : List.of(bases);
    }

    /**
     * Returns the union of the zone envelopes.
     *
     * @return envelope of the zones, or {@code null} if this geometry has no zone.
     */
    @Override
    public Envelope getEnvelope() {
        final List<Object> candidates = coveringZoneIds();
        if (candidates == null) return null;
        final DiscreteGlobalGridHierarchy hierarchy = getReferenceSystem().getGridSystem().getHierarchy();
        GeneralEnvelope all = null;
        for (Object zid : candidates) {
            final Zone zone = hierarchy.getZone(zid);
            final Envelope env = zone.getEnvelope();
            if (env != null) {
                if (all == null) {
                    all = new GeneralEnvelope(env);
                } else {
                    all.add(env);
                }
            }
        }
        return all;
    }

    /**
     * Returns the union of the zone envelopes in the given CRS.
     *
     * @return envelope of the zones, or {@code null} if this geometry has no zone.
     */
    @Override
    public Envelope getEnvelope(CoordinateReferenceSystem crs) throws TransformException {
        if (crs == null) return getEnvelope();
        final List<Object> candidates = coveringZoneIds();
        if (candidates == null) return null;

        final CoordinateReferenceSystem baseCrs = getReferenceSystem().getGridSystem().getCoordinateReferenceSystem();
        MathTransform trs = null;
        if (!Utilities.equalsIgnoreMetadata(baseCrs, crs)) {
            try {
                trs = CRS.findOperation(baseCrs, crs, null).getMathTransform();
            } catch (FactoryException ex) {
                throw new TransformFactoryException(ex);
            }
        } else {
            return getEnvelope();
        }

        final DiscreteGlobalGridHierarchy hierarchy = getReferenceSystem().getGridSystem().getHierarchy();
        GeneralEnvelope all = null;
        for (Object zid : candidates) {
            final Zone zo = hierarchy.getZone(zid);
            final Geometry geometry = DiscreteGlobalGridSystems.toSISPolygon(zo.getGeographicExtent());
            final Geometry trsGeom = new GeometryProcessor().transform(geometry, crs, trs);
            final Envelope env = trsGeom.getEnvelope();
            if (env != null) {
                if (all == null) {
                    all = new GeneralEnvelope(env);
                } else {
                    all.add(env);
                }
            }
        }
        return all;
    }

    @Override
    public double[] getResolution(boolean allowEstimate) {
        double[] resolution2D = getResolutionProjected(allowEstimate);
        return new double[]{resolution2D[0]};
    }

    /**
     * Returns an estimation of the horizontal resolution, as the angular size of a zone.
     * Zone envelopes are in CRS:84, so the resolution is an angular distance.
     *
     * @return resolution as an array of length 0 (if none) or 1.
     */
    @Override
    public Resolution[] getSpatialResolution() {
        if (getZoneIds() == null) {
            return new Resolution[0];
        }
        return DefaultResolution.ofValues(getResolutionProjected(true), CommonCRS.WGS84.normalizedGeographic().getCoordinateSystem());
    }

    @Override
    public double[] getResolutionProjected(boolean allowEstimate) {
        final DiscreteGlobalGridReferenceSystem.Coder coder = getReferenceSystem().createCoder();
        final double[] res = new double[]{Double.NaN,Double.NaN};
        try {
            for (Object zone : getZoneIds()) {
                final Zone zo = coder.decode(zone);
                final Envelope env = zo.getEnvelope();
                if (env != null) {
                    double r0 = env.getSpan(0);
                    double r1 = env.getSpan(1);
                    if (Double.isNaN(res[0])) {
                        res[0] = r0;
                        res[1] = r1;
                    } else {
                        if (res[0] > r0) res[0] = r0;
                        if (res[1] > r1) res[1] = r1;
                    }
                    break;
                }
            }
        } catch (TransformException ex) {
            //do nothing
        }
        return res;
    }

    @Override
    public synchronized Optional<GeographicExtent> getGeographicExtent() {
        if (bboxComputed) return Optional.ofNullable(geoExtent);
        bboxComputed = true;
        final DiscreteGlobalGridReferenceSystem.Coder coder = getReferenceSystem().createCoder();
        final List<Object> candidates = coveringZoneIds();
        if (candidates == null) return null;
        GeneralEnvelope all = null;
        try {
            for (Object zone : candidates) {
                final Zone zo = coder.decode(zone);
                final Envelope env = zo.getEnvelope();
                if (env != null) {
                    if (all == null) {
                        all = new GeneralEnvelope(env);
                    } else {
                        all.add(env);
                    }
                }
            }
        } catch (TransformException ex) {
            return null;
        }
        if (all != null) {
            //zone envelopes are in CRS:84
            if (all.getCoordinateReferenceSystem() == null) {
                all.setCoordinateReferenceSystem(CommonCRS.WGS84.normalizedGeographic());
            }
            geoExtent = S2.toGeographicExtent(S2.toS2Polygon(all));
        }
        return Optional.ofNullable(geoExtent);
    }

    /**
     * List of zones selected in the geometry.
     *
     * @return List of zone identifiers
     */
    public final List<Object> getZoneIds() {
        final CodeTransform gridToRS = getGridToRS();
        if (gridToRS instanceof DiscreteGlobalGridTransform t) {
            try {
                return t.getZoneIds();
            } catch (TransformException ex) {
                throw new RuntimeException(ex.getMessage(), ex);
            }
        } else if (gridToRS instanceof CodeTransforms.Listed t) {
            return (List<Object>) t.getList();
        }
        return null;
    }

    /**
     * @return refinement level of zones in the coverage geometry.
     * @throws IncompleteGridGeometryException if this geometry has no zone.
     * @throws IllegalArgumentException if the zones are not all at the same level.
     */
    public synchronized int getRefinementLevel() {
        if (depth != null) return depth;

        //find refinement level in the cells
        //check all zone are at same depth
        final DiscreteGlobalGridReferenceSystem dggrs = getReferenceSystem();
        final List<Object> zones = getZoneIds();
        if (zones == null || zones.isEmpty()) {
            throw new IncompleteGridGeometryException("Geometry has no zone, the refinement level is undefined.");
        }
        final DiscreteGlobalGridReferenceSystem.Coder coder = dggrs.createCoder();
        Integer d = null;
        try {
            for (Object zone : zones) {
                final int level = coder.decode(zone).getLocationType().getRefinementLevel();
                if (d == null) d = level;
                else if (d != level) throw new IllegalArgumentException("Geometry is composed of zones of different depth. Geometry is incorrect");
            }
        } catch (TransformException ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
        depth = d;
        return depth;
    }

    /**
     * Convert the geometry to a different DGGRS.
     *
     * @param targetDggrs target DGGRS, may be the same or null
     * @param availableDepths optional zone depth range to restrict zones
     * @param relativeTileDepth optional tiling indicator, in which case the parent tile zones will be computed,
     *                          if defined, availableDepths must also be defined
     * @return new geometry
     */
    public DiscreteGlobalGridGeometry transformTo(DiscreteGlobalGridReferenceSystem targetDggrs, NumberRange<Integer> availableDepths, Integer relativeTileDepth) throws TransformException, IncommensurableException {
        final DiscreteGlobalGridReferenceSystem dggrs = getReferenceSystem();


        if (targetDggrs != null && !targetDggrs.equals(dggrs)) {
            //changing DGGRS, we will return what matches best

            //get the resolution of this geometry
            final DiscreteGlobalGridHierarchy dggh = dggrs.getGridSystem().getHierarchy();
            final int refinementLevel = getRefinementLevel();
            final DiscreteGlobalGrid grid = dggh.getGrids().get(refinementLevel);
            final Quantity<?> precision = grid.getPrecision();

            //find the best grid that match in the target DGGRS
            DiscreteGlobalGridHierarchy targetDggh = targetDggrs.getGridSystem().getHierarchy();

            DiscreteGlobalGrid bestGrid = targetDggh.getGrid(precision);
            int bestLevel = bestGrid.getRefinementLevel();

            //check if it's in the range we have and adjust it if needed
            if (availableDepths != null && !availableDepths.contains(bestLevel)) {
                final int min = (int) availableDepths.getMinDouble(true);
                final int max = (int) availableDepths.getMaxDouble(true);
                if (bestLevel <= min) {
                    bestLevel = min;
                } else if (bestLevel >= max) {
                    bestLevel = max;
                }
                bestGrid = targetDggh.getGrids().get(bestLevel);
            }

            if (relativeTileDepth == null) {
                final List<Object> zids = bestGrid.getZones(getGeographicExtent().get()).map(Zone::getIdentifier).toList();
                return DiscreteGlobalGridGeometry.unstructured(targetDggrs, zids, null);
            } else {
                //get the grid at parent level
                bestGrid = targetDggh.getGrids().get(bestLevel - relativeTileDepth);

                //rebuild the query in target dggrs at existing levels
                Object[] baseZoneIds = bestGrid.getZones(getGeographicExtent().get()).map(Zone::getIdentifier).toArray();
                return DiscreteGlobalGridGeometry.subZones(targetDggrs, baseZoneIds, relativeTileDepth);
            }
        }

        if (availableDepths != null) {
            final DiscreteGlobalGridHierarchy dggh = dggrs.getGridSystem().getHierarchy();
            int bestLevel = getRefinementLevel();

            //check if it's in the range we have and adjust it if needed
            if (!availableDepths.contains(bestLevel)) {
                final int min = (int) availableDepths.getMinDouble(true);
                final int max = (int) availableDepths.getMaxDouble(true);
                if (bestLevel <= min) {
                    bestLevel = min;
                } else if (bestLevel >= max) {
                    bestLevel = max;
                }
                DiscreteGlobalGrid bestGrid = dggh.getGrids().get(bestLevel);

                if (relativeTileDepth == null) {
                    final List<Object> zids = bestGrid.getZones(getGeographicExtent().get()).map(Zone::getIdentifier).toList();
                    return DiscreteGlobalGridGeometry.unstructured(targetDggrs, zids, null);
                } else {
                    //get the grid at parent level
                    bestGrid = dggh.getGrids().get(bestLevel - relativeTileDepth);

                    //rebuild the query in target dggrs at existing levels
                    Object[] baseZoneIds = bestGrid.getZones(getGeographicExtent().get()).map(Zone::getIdentifier).toArray();
                    return DiscreteGlobalGridGeometry.subZones(targetDggrs, baseZoneIds, relativeTileDepth);
                }
            }
        }

        //unchanged
        return this;
    }

    @Override
    public int hashCode() {
        return 61 * super.hashCode();
    }

}
