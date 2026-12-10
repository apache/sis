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

import java.nio.charset.Charset;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javax.measure.Quantity;
import javax.measure.Unit;
import org.opengis.metadata.Identifier;
import org.opengis.metadata.citation.Citation;
import org.opengis.metadata.citation.CitationDate;
import org.opengis.metadata.citation.Telephone;
import org.opengis.referencing.ReferenceSystem;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.metadata.KeyNamePolicy;
import org.apache.sis.metadata.MetadataStandard;
import org.apache.sis.metadata.TypeValuePolicy;
import org.apache.sis.metadata.ValueExistencePolicy;
import org.apache.sis.metadata.iso.citation.Citations;
import org.apache.sis.xml.IdentifierSpace;


/**
 * Writes SIS metadata as ISO/TR 19115-4 JSON objects.
 *
 * <p>The properties are found by reflection with {@link MetadataStandard#ISO_19115}.
 * Each metadata object is written as a JSON object with the UML identifiers of the non-empty properties as member names.
 * Values which are metadata objects are written as nested objects, collections as arrays,
 * and other values as JSON strings, numbers or booleans.
 * The exceptions of the ISO 19115-4 encoding are listed in {@link JSONMDProperties} and {@link JSONMDTypeNames}.
 *
 * <p>Constraints:
 * <ul>
 *   <li>texts are written in a single locale,</li>
 *   <li>dates ({@code CI_Date}) and telephones ({@code CI_Telephone}) are written as objects keyed by their type code,</li>
 *   <li>identifiers which SIS derives from other properties (ISBN, ISSN) or from XML attributes
 *       ({@code gml:id}, {@code gco:uuid}, {@code xlink:href}) are not written,</li>
 *   <li>a reference system is written with its name as identifier, plus its URN if it is a coordinate reference system,</li>
 *   <li>values which cannot be encoded are skipped and logged as warnings in the {@value #LOGGER_NAME} logger.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 * @see JSONMDReader
 * @see "OGC 24-017r1 section 7.3"
 * @see "ISO-19115-4:2026 section 5.1"
 */
public final class JSONMDWriter {

    /**
     * Name of the logger receiving the encoding and decoding warnings.
     */
    public static final String LOGGER_NAME = "org.apache.sis.storage.geojson";

    /**
     * Name of the JSON member holding the identifier of a reference system.
     */
    static final String PROPERTY_REFERENCE_SYSTEM_IDENTIFIER = "referenceSystemIdentifier";

    /**
     * Name of the JSON member holding the URN of a coordinate reference system.
     */
    static final String PROPERTY_CRS = "crs";

    /**
     * Name of the JSON member holding the type of a reference system.
     */
    static final String PROPERTY_REFERENCE_SYSTEM_TYPE = "referenceSystemType";

    /**
     * Authorities of the identifiers which SIS derives from other properties or XML attributes.
     */
    private static final List<Citation> DERIVED_AUTHORITIES = List.of(
            Citations.ISBN, Citations.ISSN,
            IdentifierSpace.ID, IdentifierSpace.UUID, IdentifierSpace.HREF, IdentifierSpace.XLINK);

    private final MetadataStandard standard = MetadataStandard.ISO_19115;

    private final JSONMDEncoder encoder;

    /**
     * Creates a writer with texts in the given locale.
     *
     * @param locale locale of the JSON representation, use {@code Locale.ROOT} for the default text.
     */
    public JSONMDWriter(final Locale locale) {
        encoder = new JSONMDEncoder(locale);
    }

    /**
     * Returns the JSON object of the given metadata, or {@code null} with a warning if it cannot be encoded.
     *
     * @param metadata an instance of a {@link MetadataStandard#ISO_19115} interface.
     */
    public ObjectNode write(final Object metadata) {
        return write(metadata, null);
    }

    /**
     * Returns the JSON object of the given metadata, or {@code null} with a warning if it cannot be encoded.
     *
     * @param metadata      an instance of a {@link MetadataStandard#ISO_19115} interface.
     * @param declaredType  the type of the property having the metadata as value, or {@code null} if none.
     */
    private ObjectNode write(final Object metadata, final Class<?> declaredType) {
        final Class<?> type = standard.getInterface(metadata.getClass());
        final ObjectNode json = encoder.objectNode();
        final String name;
        if (JSONMDTypeNames.hasTypeMember(type)) {
            name = JSONMDTypeNames.nameOf(metadata);
            if (name == null) {
                encoder.warning("Metadata type is not supported: " + type.getName());
                return null;
            }
        } else if (declaredType != null && type != declaredType && type != JSONMDTypeNames.defaultType(declaredType)) {
            name = JSONMDTypeNames.standardName(type);
        } else {
            name = null;
        }
        if (name != null) {
            json.put(JSONMDTypeNames.PROPERTY_TYPE, name);
        }
        final Map<String, Class<?>> elementTypes = standard.asTypeMap(type, KeyNamePolicy.UML_IDENTIFIER, TypeValuePolicy.ELEMENT_TYPE);
        final Map<String, Object> values = standard.asValueMap(metadata, type, KeyNamePolicy.UML_IDENTIFIER, ValueExistencePolicy.NON_EMPTY);
        for (final Map.Entry<String, Object> entry : values.entrySet()) {
            final String key = entry.getKey();
            final Object value = entry.getValue();
            if (JSONMDProperties.isDerived(type, key)) {
                continue;
            }
            if (JSONMDProperties.LOCALES.equals(key) && value instanceof Map<?,?> locales) {
                writeLocales(locales, json);
                continue;
            }
            final JsonNode node;
            if (value instanceof Collection<?> elements) {
                node = collection(type, key, elements, elementTypes.get(key));
            } else {
                node = single(type, key, value, elementTypes.get(key));
            }
            if (node != null) {
                json.set(JSONMDProperties.jsonName(type, key), node);
            }
        }
        return json;
    }

    /**
     * Returns the JSON value of a collection property, or {@code null} if no element can be encoded.
     */
    private JsonNode collection(final Class<?> type, final String key, final Collection<?> values, final Class<?> elementType) {
        if (elementType == CitationDate.class) {
            return encoder.dates(values);
        } else if (elementType == Telephone.class) {
            return encoder.phones(values);
        }
        final ArrayNode array = encoder.arrayNode();
        for (final Object value : values) {
            if (value != null && !isDerived(value)) {
                final JsonNode node = value(value, elementType);
                if (node != null) {
                    array.add(node);
                }
            }
        }
        if (array.isEmpty()) {
            return null;
        }
        if (JSONMDProperties.isSingle(type, key)) {
            if (array.size() > 1) {
                encoder.warning("Property \"" + key + "\" has a single value in JSON, other values are ignored.");
            }
            return array.get(0);
        }
        return array;
    }

    /**
     * Returns the JSON value of a singleton property, or {@code null} if the value cannot be encoded.
     */
    private JsonNode single(final Class<?> type, final String key, final Object value, final Class<?> elementType) {
        if (value instanceof Quantity<?> quantity) {
            return encoder.measure(quantity.getValue(), quantity.getUnit());
        }
        final Unit<?> unit = JSONMDProperties.unit(type, key);
        if (unit != null && value instanceof Number number) {
            return encoder.measure(number, unit);
        }
        final JsonNode node = value(value, elementType);
        if (node != null && JSONMDProperties.isArray(type, key)) {
            return encoder.arrayNode().add(node);
        }
        return node;
    }

    /**
     * Returns the JSON value of a property element, or {@code null} if the value cannot be encoded.
     *
     * @see "OGC 24-017r1 requirement 13"
     */
    private JsonNode value(final Object value, final Class<?> elementType) {
        if (standard.isMetadata(value.getClass())) {
            return write(value, elementType);
        }
        if (value instanceof ReferenceSystem system && elementType == ReferenceSystem.class) {
            return referenceSystem(system);
        }
        return encoder.value(value);
    }

    /**
     * Returns the {@code MD_ReferenceSystem} object of a reference system.
     *
     * @see <a href="https://schemas.isotc211.org/json/19115/-4/mdj/1.0.0/mdj.json">mdj.json#MD_ReferenceSystem</a>
     */
    private JsonNode referenceSystem(final ReferenceSystem system) {
        final ObjectNode json = encoder.objectNode();
        if (system.getName() != null) {
            final JsonNode name = write(system.getName(), Identifier.class);
            if (name != null) {
                json.set(PROPERTY_REFERENCE_SYSTEM_IDENTIFIER, name);
            }
        }
        if (system instanceof CoordinateReferenceSystem crs) {
            final JsonNode urn = encoder.crs(crs);
            if (urn != null) {
                json.set(PROPERTY_CRS, urn);
            }
        }
        system.getReferenceSystemType().ifPresent((code) -> json.set(PROPERTY_REFERENCE_SYSTEM_TYPE, encoder.value(code)));
        return json.isEmpty() ? null : json;
    }

    /**
     * Writes the first locale in {@code defaultLocale} and the other locales in {@code otherLocale}.
     */
    private void writeLocales(final Map<?,?> locales, final ObjectNode json) {
        final Iterator<? extends Map.Entry<?,?>> it = locales.entrySet().iterator();
        if (it.hasNext()) {
            json.set(JSONMDProperties.DEFAULT_LOCALE, locale(it.next()));
            if (it.hasNext()) {
                final ArrayNode others = encoder.arrayNode();
                do {
                    others.add(locale(it.next()));
                } while (it.hasNext());
                json.set(JSONMDProperties.OTHER_LOCALE, others);
            }
        }
    }

    private JsonNode locale(final Map.Entry<?,?> entry) {
        return encoder.locale((Locale) entry.getKey(), (Charset) entry.getValue());
    }

    /**
     * Returns whether the given value is an identifier which SIS derives from other properties or XML attributes.
     */
    private static boolean isDerived(final Object value) {
        if (value instanceof Identifier id) {
            final Citation authority = id.getAuthority();
            for (final Citation derived : DERIVED_AUTHORITIES) {
                if (authority == derived) {
                    return true;
                }
            }
        }
        return false;
    }
}
