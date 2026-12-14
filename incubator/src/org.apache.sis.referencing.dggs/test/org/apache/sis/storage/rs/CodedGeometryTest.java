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
package org.apache.sis.storage.rs;

import java.time.Duration;
import java.time.temporal.TemporalAmount;
import java.util.List;
import org.opengis.metadata.identification.Resolution;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.coverage.grid.GridExtent;
import org.apache.sis.coverage.grid.GridGeometry;
import org.apache.sis.coverage.grid.GridOrientation;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.measure.Units;
import org.apache.sis.referencing.CommonCRS;
import org.apache.sis.referencing.dggs.DiscreteGlobalGridReferenceSystem;
import org.apache.sis.referencing.dggs.Zone;
import org.apache.sis.referencing.dggs.s2.S2Dggrs;
import org.apache.sis.storage.dggs.DiscreteGlobalGridGeometry;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link CodedGeometry}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class CodedGeometryTest {

    private final DiscreteGlobalGridReferenceSystem dggrs = new S2Dggrs();

    /**
     * Creates a new test case.
     */
    public CodedGeometryTest() {
    }

    /**
     * Returns a one-dimensional grid of {@code count} cells from {@code min} to {@code max}.
     */
    private static GridGeometry grid(final CoordinateReferenceSystem crs, final double min, final double max, final long count) {
        final GeneralEnvelope env = new GeneralEnvelope(crs);
        env.setRange(0, min, max);
        return new GridGeometry(new GridExtent(null, 0, count - 1, true), env, GridOrientation.HOMOTHETY);
    }

    /**
     * Returns a DGGRS geometry with the zones of level 0.
     */
    private DiscreteGlobalGridGeometry level0() throws Exception {
        final List<Object> zones = dggrs.getGridSystem().getHierarchy().getGrids().get(0).getZones().map(Zone::getIdentifier).toList();
        return DiscreteGlobalGridGeometry.unstructured(dggrs, zones, null);
    }

    /**
     * Tests a geometry wrapping a regular grid: the resolutions are the grid ones.
     */
    @Test
    public void testRegularGrid() {
        final CodedGeometry geometry = new CodedGeometry(grid(CommonCRS.Vertical.MEAN_SEA_LEVEL.crs(), 0, 300, 3));
        final Resolution[] resolution = geometry.getSpatialResolution();
        assertEquals(1, resolution.length);
        assertEquals(100, resolution[0].getVertical().to(Units.METRE).getValue().doubleValue());
        assertEquals(0, geometry.getTemporalResolution().length);
    }

    /**
     * Tests a DGGRS geometry: the resolution is the angular size of a zone.
     */
    @Test
    public void testDiscreteGlobalGrid() throws Exception {
        final DiscreteGlobalGridGeometry geometry = level0();
        final Resolution[] resolution = geometry.getSpatialResolution();
        assertEquals(1, resolution.length);
        assertEquals(90, resolution[0].getAngularDistance().to(Units.DEGREE).getValue().doubleValue(), 1E-9);
        assertEquals(0, geometry.getTemporalResolution().length);
    }

    /**
     * Tests a compound of a DGGRS, a vertical grid and a temporal grid:
     * the resolutions of all components are concatenated.
     */
    @Test
    public void testCompound() throws Exception {
        final CodedGeometry geometry = CodedGeometry.compound(level0(),
                new CodedGeometry(grid(CommonCRS.Vertical.MEAN_SEA_LEVEL.crs(), 0, 300, 3)),
                new CodedGeometry(grid(CommonCRS.Temporal.MODIFIED_JULIAN.crs(), 0, 2, 4)));
        final Resolution[] resolution = geometry.getSpatialResolution();
        assertEquals(2, resolution.length);
        assertEquals(90,  resolution[0].getAngularDistance().to(Units.DEGREE).getValue().doubleValue(), 1E-9);
        assertEquals(100, resolution[1].getVertical().to(Units.METRE).getValue().doubleValue());
        assertArrayEquals(new TemporalAmount[] {Duration.ofHours(12)}, geometry.getTemporalResolution());
    }

    /**
     * Tests a geometry without reference system.
     */
    @Test
    public void testUndefined() {
        final CodedGeometry geometry = new CodedGeometry(null, null, null, null);
        assertEquals(0, geometry.getSpatialResolution().length);
        assertEquals(0, geometry.getTemporalResolution().length);
    }
}
