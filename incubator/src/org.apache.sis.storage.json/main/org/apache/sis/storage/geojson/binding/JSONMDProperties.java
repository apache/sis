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

import java.util.List;
import javax.measure.Unit;
import org.opengis.metadata.Metadata;
import org.opengis.metadata.identification.RepresentativeFraction;
import org.opengis.metadata.identification.Resolution;
import org.opengis.metadata.identification.Usage;
import org.opengis.metadata.quality.DataQuality;
import org.opengis.metadata.quality.Element;
import org.opengis.metadata.quality.QuantitativeResult;
import org.apache.sis.measure.Units;


/**
 * Properties encoded differently than the default mapping of UML properties to JSON members.
 *
 * <p>By default, a JSON member has the UML identifier of the property as name,
 * and is an array if and only if the property is a collection.
 * This class lists the exceptions of the ISO 19115-4 encoding.
 *
 * @author Johann Sorel (Geomatys)
 * @see "OGC 24-017r1 requirement 14"
 * @see "ISO-19115-4:2026 section 5.1.3"
 */
final class JSONMDProperties {

    /**
     * UML identifier of the map of locales and character sets, split in two JSON members.
     */
    static final String LOCALES = "defaultLocale+otherLocale";

    /**
     * Name of the JSON member holding the first locale.
     */
    static final String DEFAULT_LOCALE = "defaultLocale";

    /**
     * Name of the JSON member holding the other locales.
     */
    static final String OTHER_LOCALE = "otherLocale";

    /**
     * Name of the JSON member of a metaquality element stored with the derived elements, as in ISO 19157:2013.
     */
    static final String RELATED_QUALITY_ELEMENT = "relatedQualityElement";

    /**
     * A property of a metadata type.
     */
    private record Property(Class<?> owner, String identifier) {
        boolean matches(final Class<?> type, final String key) {
            return identifier.equals(key) && owner.isAssignableFrom(type);
        }
    }

    /**
     * A property whose JSON member name is not the UML identifier.
     */
    private record Renamed(Property property, String json) {
    }

    /**
     * A property of measure type with its unit of measurement in SIS.
     */
    private record Measure(Property property, Unit<?> unit) {
    }

    /**
     * Properties having a JSON name different than their UML identifier.
     */
    private static final List<Renamed> RENAMED = List.of(
            new Renamed(new Property(DataQuality.class, "standaloneQualityReport"), "qualityEvaluationReport"));

    /**
     * Collections written as a single JSON value.
     */
    private static final List<Property> SINGLE = List.of(
            new Property(Metadata.class, "identificationInfo"),
            new Property(Usage.class,    "identifiedIssues"));

    /**
     * Single values written as a JSON array.
     */
    private static final List<Property> ARRAY = List.of(
            new Property(Element.class, "evaluationMethod"));

    /**
     * Properties derived from other properties, not written.
     */
    private static final List<Property> DERIVED = List.of(
            new Property(QuantitativeResult.class,     "valueRecordType"),
            new Property(RepresentativeFraction.class, "doubleValue"));

    /**
     * Properties written as a value with its unit of measurement.
     */
    private static final List<Measure> MEASURES = List.of(
            new Measure(new Property(Resolution.class, "distance"),        Units.METRE),
            new Measure(new Property(Resolution.class, "vertical"),        Units.METRE),
            new Measure(new Property(Resolution.class, "angularDistance"), Units.DEGREE));

    private JSONMDProperties() {
    }

    /**
     * Returns the JSON member name of a property.
     *
     * @param type  the metadata interface owning the property.
     * @param key   the UML identifier of the property.
     */
    static String jsonName(final Class<?> type, final String key) {
        for (final Renamed renamed : RENAMED) {
            if (renamed.property.matches(type, key)) {
                return renamed.json;
            }
        }
        return key;
    }

    /**
     * Returns the UML identifier of a JSON member.
     *
     * @param type  the metadata interface owning the property.
     * @param name  the JSON member name.
     */
    static String umlIdentifier(final Class<?> type, final String name) {
        for (final Renamed renamed : RENAMED) {
            if (renamed.json.equals(name) && renamed.property.owner.isAssignableFrom(type)) {
                return renamed.property.identifier;
            }
        }
        if (RELATED_QUALITY_ELEMENT.equals(name) && Element.class.isAssignableFrom(type)) {
            return "derivedElement";
        }
        return name;
    }

    /**
     * Returns whether the given collection property is written as a single JSON value.
     */
    static boolean isSingle(final Class<?> type, final String key) {
        return contains(SINGLE, type, key);
    }

    /**
     * Returns whether the given singleton property is written as a JSON array.
     */
    static boolean isArray(final Class<?> type, final String key) {
        return contains(ARRAY, type, key);
    }

    /**
     * Returns whether the given property is derived from other properties.
     */
    static boolean isDerived(final Class<?> type, final String key) {
        return contains(DERIVED, type, key);
    }

    /**
     * Returns the unit of measurement of a measure property, or {@code null} if the property is not a measure.
     */
    static Unit<?> unit(final Class<?> type, final String key) {
        for (final Measure measure : MEASURES) {
            if (measure.property.matches(type, key)) {
                return measure.unit;
            }
        }
        return null;
    }

    private static boolean contains(final List<Property> properties, final Class<?> type, final String key) {
        for (final Property property : properties) {
            if (property.matches(type, key)) {
                return true;
            }
        }
        return false;
    }
}
