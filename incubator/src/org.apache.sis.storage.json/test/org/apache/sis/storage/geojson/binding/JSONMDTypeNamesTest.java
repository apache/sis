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
package org.apache.sis.storage.geojson.binding;

import org.opengis.metadata.citation.Individual;
import org.opengis.metadata.constraint.Constraints;
import org.opengis.metadata.identification.DataIdentification;
import org.opengis.metadata.identification.Identification;
import org.opengis.metadata.identification.Keywords;
import org.opengis.metadata.quality.CompletenessCommission;
import org.opengis.metadata.quality.ConformanceResult;
import org.opengis.metadata.quality.EvaluationMethodType;
import org.opengis.metadata.quality.FullInspection;
import org.opengis.metadata.spatial.GridSpatialRepresentation;
import org.apache.sis.metadata.iso.citation.DefaultOrganisation;
import org.apache.sis.metadata.iso.constraint.DefaultConstraints;
import org.apache.sis.metadata.iso.constraint.DefaultLegalConstraints;
import org.apache.sis.metadata.iso.identification.DefaultKeywords;
import org.apache.sis.metadata.iso.quality.AbstractElement;
import org.apache.sis.metadata.iso.quality.DefaultCompletenessCommission;
import org.apache.sis.metadata.iso.quality.DefaultEvaluationMethod;
import org.apache.sis.metadata.iso.quality.DefaultFullInspection;
import org.apache.sis.metadata.iso.quality.DefaultNonQuantitativeAttributeAccuracy;
import org.apache.sis.metadata.iso.quality.DefaultQuantitativeResult;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link JSONMDTypeNames}.
 *
 * @author Johann Sorel (Geomatys)
 */
public final class JSONMDTypeNamesTest {

    /**
     * Verifies the names of objects in families having a {@code type} member.
     */
    @Test
    public void testNameOf() {
        assertEquals("CI_Organisation",     JSONMDTypeNames.nameOf(new DefaultOrganisation()));
        assertEquals("MD_LegalConstraints", JSONMDTypeNames.nameOf(new DefaultLegalConstraints()));
        assertEquals("MD_Constraints",      JSONMDTypeNames.nameOf(new DefaultConstraints()));
        assertEquals("Commission",          JSONMDTypeNames.nameOf(new DefaultCompletenessCommission()));
        assertEquals("QuantitativeResult",  JSONMDTypeNames.nameOf(new DefaultQuantitativeResult()));
        assertEquals("FullInspection",      JSONMDTypeNames.nameOf(new DefaultFullInspection()));
        assertNull(JSONMDTypeNames.nameOf(new AbstractElement()));
    }

    /**
     * Verifies that deprecated ISO 19157:2013 elements have the name of their replacement.
     */
    @Test
    @SuppressWarnings("deprecation")
    public void testLegacyElement() {
        assertEquals("NonQuantitativeAttributeCorrectness", JSONMDTypeNames.nameOf(new DefaultNonQuantitativeAttributeAccuracy()));
    }

    /**
     * Verifies that an evaluation method without specific type is named according its evaluation method type.
     */
    @Test
    public void testEvaluationMethod() {
        final DefaultEvaluationMethod method = new DefaultEvaluationMethod();
        assertEquals("FullInspection", JSONMDTypeNames.nameOf(method));
        method.setEvaluationMethodType(EvaluationMethodType.INDIRECT);
        assertEquals("IndirectEvaluation", JSONMDTypeNames.nameOf(method));
    }

    /**
     * Verifies the types of names, including the UML names of types outside the families.
     */
    @Test
    public void testForName() {
        assertSame(Individual.class,                JSONMDTypeNames.forName("CI_Individual"));
        assertSame(Constraints.class,               JSONMDTypeNames.forName("MD_Constraints"));
        assertSame(CompletenessCommission.class,    JSONMDTypeNames.forName("Commission"));
        assertSame(ConformanceResult.class,         JSONMDTypeNames.forName("ConformanceResult"));
        assertSame(FullInspection.class,            JSONMDTypeNames.forName("FullInspection"));
        assertSame(GridSpatialRepresentation.class, JSONMDTypeNames.forName("MD_GridSpatialRepresentation"));
        assertNull(JSONMDTypeNames.forName("NoSuchType"));
        assertEquals("MD_GridSpatialRepresentation", JSONMDTypeNames.standardName(GridSpatialRepresentation.class));
    }

    /**
     * Verifies the families having a {@code type} member and the default types.
     */
    @Test
    public void testFamilies() {
        assertTrue (JSONMDTypeNames.hasTypeMember(Individual.class));
        assertTrue (JSONMDTypeNames.hasTypeMember(DefaultCompletenessCommission.class));
        assertFalse(JSONMDTypeNames.hasTypeMember(Keywords.class));
        assertFalse(JSONMDTypeNames.hasTypeMember(DefaultKeywords.class));
        assertSame(DataIdentification.class, JSONMDTypeNames.defaultType(Identification.class));
        assertSame(Keywords.class,           JSONMDTypeNames.defaultType(Keywords.class));
    }
}
