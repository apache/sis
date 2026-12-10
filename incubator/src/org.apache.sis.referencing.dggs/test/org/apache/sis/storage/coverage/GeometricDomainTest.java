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

import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.referencing.CommonCRS;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link GeometricDomain}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class GeometricDomainTest {

    /**
     * Creates a new test case.
     */
    public GeometricDomainTest() {
    }

    /**
     * Creates the envelope used by all tests.
     */
    private static GeneralEnvelope envelope() {
        final GeneralEnvelope envelope = new GeneralEnvelope(CommonCRS.WGS84.normalizedGeographic());
        envelope.setRange(0, 0, 10);
        envelope.setRange(1, 0, 5);
        return envelope;
    }

    /**
     * Tests that a null temporal extent is reported as an empty array.
     */
    @Test
    public void testNullTemporalExtent() {
        final GeometricDomain domain = new GeometricDomain(CommonCRS.WGS84.normalizedGeographic(), GeometryType.TIN, envelope(), null);
        assertEquals(0, domain.getTemporalExtent().length);
    }

    /**
     * Tests that an unknown resolution is reported as null.
     */
    @Test
    public void testUnknownResolution() throws Exception {
        final GeometricDomain domain = new GeometricDomain(CommonCRS.WGS84.normalizedGeographic(), GeometryType.TIN, envelope(), null);
        assertNull(domain.getResolution(true));
        assertNull(domain.getResolution(false));
    }

    /**
     * Tests that an estimated resolution is returned only when estimates are allowed.
     */
    @Test
    public void testEstimatedResolution() throws Exception {
        final GeometricDomain domain = new GeometricDomain(CommonCRS.WGS84.normalizedGeographic(), GeometryType.TIN, envelope(), null,
                new double[] {2, 3}, true);
        assertArrayEquals(new double[] {2, 3}, domain.getResolution(true));
        assertNull(domain.getResolution(false));
    }

    /**
     * Tests that an exact resolution is returned in all cases, as a copy.
     */
    @Test
    public void testExactResolution() throws Exception {
        final GeometricDomain domain = new GeometricDomain(CommonCRS.WGS84.normalizedGeographic(), GeometryType.TIN, envelope(), null,
                new double[] {2, 3}, false);
        final double[] resolution = domain.getResolution(false);
        assertArrayEquals(new double[] {2, 3}, resolution);
        resolution[0] = 7;
        assertArrayEquals(new double[] {2, 3}, domain.getResolution(true));
    }
}
