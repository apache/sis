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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.opengis.metadata.citation.Individual;
import org.opengis.metadata.citation.Organisation;
import org.opengis.metadata.citation.Party;
import org.opengis.metadata.constraint.Constraints;
import org.opengis.metadata.constraint.LegalConstraints;
import org.opengis.metadata.constraint.SecurityConstraints;
import org.opengis.metadata.extent.BoundingPolygon;
import org.opengis.metadata.extent.GeographicBoundingBox;
import org.opengis.metadata.extent.GeographicDescription;
import org.opengis.metadata.extent.GeographicExtent;
import org.opengis.metadata.identification.DataIdentification;
import org.opengis.metadata.identification.Identification;
import org.opengis.metadata.quality.AbsoluteExternalPositionalAccuracy;
import org.opengis.metadata.quality.AccuracyOfATimeMeasurement;
import org.opengis.metadata.quality.AggregationDerivation;
import org.opengis.metadata.quality.CompletenessCommission;
import org.opengis.metadata.quality.CompletenessOmission;
import org.opengis.metadata.quality.ConceptualConsistency;
import org.opengis.metadata.quality.Confidence;
import org.opengis.metadata.quality.ConformanceResult;
import org.opengis.metadata.quality.CoverageResult;
import org.opengis.metadata.quality.DescriptiveResult;
import org.opengis.metadata.quality.DomainConsistency;
import org.opengis.metadata.quality.Element;
import org.opengis.metadata.quality.EvaluationMethod;
import org.opengis.metadata.quality.EvaluationMethodType;
import org.opengis.metadata.quality.FormatConsistency;
import org.opengis.metadata.quality.FullInspection;
import org.opengis.metadata.quality.GriddedDataPositionalAccuracy;
import org.opengis.metadata.quality.Homogeneity;
import org.opengis.metadata.quality.IndirectEvaluation;
import org.opengis.metadata.quality.NonQuantitativeAttributeCorrectness;
import org.opengis.metadata.quality.QuantitativeAttributeAccuracy;
import org.opengis.metadata.quality.QuantitativeResult;
import org.opengis.metadata.quality.RelativeInternalPositionalAccuracy;
import org.opengis.metadata.quality.Representativity;
import org.opengis.metadata.quality.Result;
import org.opengis.metadata.quality.SampleBasedInspection;
import org.opengis.metadata.quality.TemporalConsistency;
import org.opengis.metadata.quality.TemporalValidity;
import org.opengis.metadata.quality.ThematicClassificationCorrectness;
import org.opengis.metadata.quality.TopologicalConsistency;
import org.apache.sis.util.iso.Types;


/**
 * Values of the {@code type} member which identifies the concrete type of polymorphic metadata objects.
 *
 * <p>The {@code type} member is always written for the objects of the following families:
 * {@code CI_Party}, {@code MD_Constraints}, {@code EX_GeographicExtent}, and the ISO 19157 quality elements,
 * results and evaluation methods. The ISO 19115 names keep their prefix ({@code CI_Organisation}) while the
 * ISO 19157-1:2023 names have none ({@code ConformanceResult}). Some ISO 19157-1:2023 names differ from the
 * ISO 19157:2013 names used by GeoAPI and SIS (e.g. {@code Commission} is {@code CompletenessCommission}).
 *
 * <p>For other objects, the {@code type} member is written only when the object type is a subtype
 * of the property type (e.g. a {@code MD_GridSpatialRepresentation} as {@code spatialRepresentationInfo}),
 * with the UML name of the object type.
 *
 * <p>Constraints:
 * <ul>
 *   <li>a family member without known name (e.g. a quality element type not listed here) cannot be encoded,</li>
 *   <li>an evaluation method which is not of a specific type is named according its evaluation method type,</li>
 *   <li>an identification without {@code type} member is read as a {@code MD_DataIdentification}.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 * @see "OGC 24-017r1 requirement 38"
 * @see "ISO-19115-4:2026 section 5.1.3 a)"
 * @see <a href="https://schemas.isotc211.org/json/19157/-1/dqc/1.0.0/dqc.json">dqc.json#QualityElementUnion</a>
 */
final class JSONMDTypeNames {

    /**
     * Name of the JSON member holding the type name.
     */
    static final String PROPERTY_TYPE = "type";

    /**
     * Base types of the families of objects having a {@code type} member.
     */
    private static final List<Class<?>> FAMILIES = List.of(
            Party.class, Constraints.class, GeographicExtent.class, Element.class, Result.class, EvaluationMethod.class);

    /**
     * Type names in search order: a type shall be listed before its parent types.
     */
    private static final Map<Class<?>, String> NAMES = new LinkedHashMap<>();
    static {
        add(Individual.class,                          "CI_Individual");
        add(Organisation.class,                        "CI_Organisation");
        add(LegalConstraints.class,                    "MD_LegalConstraints");
        add(SecurityConstraints.class,                 "MD_SecurityConstraints");
        add(Constraints.class,                         "MD_Constraints");
        add(GeographicBoundingBox.class,               "EX_GeographicBoundingBox");
        add(GeographicDescription.class,               "EX_GeographicDescription");
        add(BoundingPolygon.class,                     "EX_BoundingPolygon");
        add(AbsoluteExternalPositionalAccuracy.class,  "AbsolutePositionalAccuracy");
        add(AccuracyOfATimeMeasurement.class,          "AccuracyOfATimeMeasurement");
        add(CompletenessCommission.class,              "Commission");
        add(ConceptualConsistency.class,               "ConceptualConsistency");
        add(Confidence.class,                          "Confidence");
        add(DomainConsistency.class,                   "DomainConsistency");
        add(FormatConsistency.class,                   "FormatConsistency");
        add(GriddedDataPositionalAccuracy.class,       "GriddedDataPositionalAccuracy");
        add(Homogeneity.class,                         "Homogeneity");
        add(NonQuantitativeAttributeCorrectness.class, "NonQuantitativeAttributeCorrectness");
        add(CompletenessOmission.class,                "Omission");
        add(QuantitativeAttributeAccuracy.class,       "QuantitativeAttributeAccuracy");
        add(RelativeInternalPositionalAccuracy.class,  "RelativePositionalAccuracy");
        add(Representativity.class,                    "Representativity");
        add(TemporalConsistency.class,                 "TemporalConsistency");
        add(TemporalValidity.class,                    "TemporalValidity");
        add(ThematicClassificationCorrectness.class,   "ThematicClassificationCorrectness");
        add(TopologicalConsistency.class,              "TopologicalConsistency");
        add(ConformanceResult.class,                   "ConformanceResult");
        add(CoverageResult.class,                      "CoverageResult");
        add(DescriptiveResult.class,                   "DescriptiveResult");
        add(QuantitativeResult.class,                  "QuantitativeResult");
        add(AggregationDerivation.class,               "AggregationDerivation");
        add(FullInspection.class,                      "FullInspection");
        add(IndirectEvaluation.class,                  "IndirectEvaluation");
        add(SampleBasedInspection.class,               "SampleBasedInspection");
    }

    private static void add(final Class<?> type, final String name) {
        NAMES.put(type, name);
    }

    private JSONMDTypeNames() {
    }

    /**
     * Returns whether objects of the given type have a {@code type} member.
     */
    static boolean hasTypeMember(final Class<?> type) {
        for (final Class<?> family : FAMILIES) {
            if (family.isAssignableFrom(type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the type name of the given metadata object, or {@code null} if the object type has no name.
     */
    static String nameOf(final Object metadata) {
        for (final Map.Entry<Class<?>, String> entry : NAMES.entrySet()) {
            if (entry.getKey().isInstance(metadata)) {
                return entry.getValue();
            }
        }
        if (metadata instanceof EvaluationMethod method) {
            return NAMES.get(method.getEvaluationMethodType() == EvaluationMethodType.INDIRECT
                             ? IndirectEvaluation.class : FullInspection.class);
        }
        return null;
    }

    /**
     * Returns the UML name of a type which is not in a family having a {@code type} member.
     */
    static String standardName(final Class<?> type) {
        return Types.getStandardName(type);
    }

    /**
     * Returns the type of the given name, or {@code null} if the name is unknown.
     */
    static Class<?> forName(final String name) {
        for (final Map.Entry<Class<?>, String> entry : NAMES.entrySet()) {
            if (entry.getValue().equals(name)) {
                return entry.getKey();
            }
        }
        return Types.forStandardName(name);
    }

    /**
     * Returns the type to instantiate when the {@code type} member is absent.
     */
    static Class<?> defaultType(final Class<?> declaredType) {
        return (declaredType == Identification.class) ? DataIdentification.class : declaredType;
    }
}
