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
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.measure.Unit;
import com.fasterxml.jackson.databind.JsonNode;
import org.opengis.metadata.Identifier;
import org.opengis.metadata.citation.CitationDate;
import org.opengis.metadata.citation.Telephone;
import org.opengis.metadata.quality.StandaloneQualityReportInformation;
import org.opengis.referencing.ReferenceSystem;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.temporal.TemporalPrimitive;
import org.apache.sis.metadata.KeyNamePolicy;
import org.apache.sis.metadata.MetadataStandard;
import org.apache.sis.metadata.TypeValuePolicy;
import org.apache.sis.metadata.ValueExistencePolicy;
import org.apache.sis.metadata.iso.quality.DefaultEvaluationReportInformation;
import org.apache.sis.referencing.AbstractReferenceSystem;


/**
 * Reads SIS metadata from ISO/TR 19115-4 JSON objects.
 *
 * <p>This is the reverse of {@link JSONMDWriter}: the members of a JSON object are set as the properties of
 * the {@link MetadataStandard#ISO_19115} implementation having the same UML identifiers.
 * A JSON array or a single value is accepted for all properties.
 *
 * <p>Constraints:
 * <ul>
 *   <li>members starting with {@code $} (e.g. {@code $comment}) are ignored,</li>
 *   <li>unknown members and values which cannot be decoded are ignored and logged as warnings
 *       in the {@value JSONMDWriter#LOGGER_NAME} logger,</li>
 *   <li>when an array is read for a singleton property, only the first element is kept,</li>
 *   <li>a reference system is resolved from its {@code crs} URI, otherwise it holds only its identifier,
 *       and its reference system type is lost.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 * @see JSONMDWriter
 * @see "OGC 24-017r1 section 7.3"
 * @see "ISO-19115-4:2026 section 5.1"
 */
public final class JSONMDReader {

    /**
     * SIS implementations not found by {@link MetadataStandard#getImplementation(Class)}.
     */
    private static final Map<Class<?>, Class<?>> IMPLEMENTATIONS = Map.of(
            StandaloneQualityReportInformation.class, DefaultEvaluationReportInformation.class);

    private final MetadataStandard standard = MetadataStandard.ISO_19115;

    private final JSONMDDecoder decoder = new JSONMDDecoder();

    /**
     * Creates a reader.
     */
    public JSONMDReader() {
    }

    /**
     * Returns the metadata of the given JSON object, or {@code null} with a warning if it cannot be decoded.
     *
     * @param  <T>   the compile-time value of {@code type}.
     * @param  node  the JSON object.
     * @param  type  the {@link MetadataStandard#ISO_19115} interface of the metadata.
     * @return the metadata, an instance of the SIS implementation of {@code type}.
     */
    public <T> T read(final JsonNode node, final Class<T> type) {
        return type.cast(object(node, type));
    }

    /**
     * Returns the metadata of the given JSON object, or {@code null} with a warning if it cannot be decoded.
     */
    private Object object(final JsonNode node, final Class<?> declaredType) {
        if (!node.isObject()) {
            decoder.warning("Expected a JSON object for " + declaredType.getSimpleName() + ", found: " + node);
            return null;
        }
        final Class<?> type = type(node, declaredType);
        if (type == null) {
            return null;
        }
        final Class<?> implementation = implementation(type);
        if (implementation == null) {
            decoder.warning("No implementation of " + type.getSimpleName() + ", the value is ignored.");
            return null;
        }
        final Object metadata;
        try {
            metadata = implementation.getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            decoder.warning("Can not create " + type.getSimpleName() + ": " + e);
            return null;
        }
        final Map<String, Class<?>> elementTypes  = standard.asTypeMap(type, KeyNamePolicy.UML_IDENTIFIER, TypeValuePolicy.ELEMENT_TYPE);
        final Map<String, Class<?>> propertyTypes = standard.asTypeMap(type, KeyNamePolicy.UML_IDENTIFIER, TypeValuePolicy.PROPERTY_TYPE);
        final Map<String, List<Object>> values = new LinkedHashMap<>();
        final Map<Locale, Charset> locales = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonNode> member : node.properties()) {
            final String name = member.getKey();
            final JsonNode value = member.getValue();
            if (name.startsWith("$") || value.isNull()
                    || (name.equals(JSONMDTypeNames.PROPERTY_TYPE) && isTypeMember(type)))
            {
                continue;
            }
            if (name.equals(JSONMDProperties.DEFAULT_LOCALE) || name.equals(JSONMDProperties.OTHER_LOCALE)) {
                if (elementTypes.containsKey(JSONMDProperties.LOCALES)) {
                    for (final JsonNode locale : elements(value, true)) {
                        decoder.addLocale(locale, locales);
                    }
                    continue;
                }
            }
            final String key = JSONMDProperties.umlIdentifier(type, name);
            final Class<?> elementType = elementTypes.get(key);
            if (elementType == null) {
                decoder.warning("Property \"" + name + "\" of " + type.getSimpleName() + " is not supported and is ignored.");
                continue;
            }
            final List<Object> list = values.computeIfAbsent(key, (k) -> new ArrayList<>());
            final Unit<?> unit = JSONMDProperties.unit(type, key);
            if (elementType == CitationDate.class && value.isObject()) {
                list.addAll(decoder.dates(value));
            } else if (elementType == Telephone.class && value.isObject()) {
                list.addAll(decoder.phones(value));
            } else {
                final boolean collection = Collection.class.isAssignableFrom(propertyTypes.get(key));
                for (final JsonNode element : elements(value, collection || elementType != TemporalPrimitive.class)) {
                    final Object decoded = (unit != null) ? decoder.measure(element, unit) : value(element, elementType);
                    if (decoded != null) {
                        list.add(decoded);
                    }
                }
            }
        }
        final Map<String, Object> properties = standard.asValueMap(metadata, type, KeyNamePolicy.UML_IDENTIFIER, ValueExistencePolicy.ALL);
        if (!locales.isEmpty()) {
            set(properties, JSONMDProperties.LOCALES, locales);
        }
        for (final Map.Entry<String, List<Object>> entry : values.entrySet()) {
            final String key = entry.getKey();
            final List<Object> list = entry.getValue();
            if (Collection.class.isAssignableFrom(propertyTypes.get(key))) {
                set(properties, key, list);
            } else if (!list.isEmpty()) {
                if (list.size() > 1) {
                    decoder.warning("Property \"" + key + "\" of " + type.getSimpleName() + " has a single value, other values are ignored.");
                }
                set(properties, key, list.get(0));
            }
        }
        return metadata;
    }

    /**
     * Returns the type of the metadata to create, or {@code null} with a warning if the {@code type} member is unknown.
     */
    private Class<?> type(final JsonNode node, final Class<?> declaredType) {
        final JsonNode name = node.get(JSONMDTypeNames.PROPERTY_TYPE);
        if (name != null && name.isTextual() && isTypeMember(declaredType)) {
            final Class<?> type = JSONMDTypeNames.forName(name.textValue());
            if (type != null && declaredType.isAssignableFrom(type)) {
                return type;
            }
            if (JSONMDTypeNames.hasTypeMember(declaredType)) {
                decoder.warning("Unknown " + declaredType.getSimpleName() + " type \"" + name.textValue() + "\", the value is ignored.");
                return null;
            }
            decoder.warning("Unknown " + declaredType.getSimpleName() + " type \"" + name.textValue() + "\", the type is ignored.");
        }
        return JSONMDTypeNames.defaultType(declaredType);
    }

    /**
     * Returns whether the {@code type} member of an object of the given type is the object type
     * rather than a property (as in {@code MD_Keywords}).
     */
    private boolean isTypeMember(final Class<?> type) {
        return JSONMDTypeNames.hasTypeMember(type) || !standard.asTypeMap(type, KeyNamePolicy.UML_IDENTIFIER,
                TypeValuePolicy.ELEMENT_TYPE).containsKey(JSONMDTypeNames.PROPERTY_TYPE);
    }

    /**
     * Returns the SIS value of a JSON element, or {@code null} with a warning if it cannot be decoded.
     */
    private Object value(final JsonNode node, final Class<?> elementType) {
        if (node.isNull()) {
            return null;
        }
        if (standard.isMetadata(elementType)) {
            return object(node, elementType);
        }
        if (elementType == ReferenceSystem.class) {
            return referenceSystem(node);
        }
        return decoder.value(node, elementType);
    }

    /**
     * Returns the reference system of a {@code MD_ReferenceSystem} object.
     *
     * <p>The {@code crs} URI is resolved to a coordinate reference system. If there is no URI,
     * or if it cannot be resolved, a reference system holding only the identifier is created,
     * as the SIS XML reader does.
     *
     * @see <a href="https://schemas.isotc211.org/json/19115/-4/mdj/1.0.0/mdj.json">mdj.json#MD_ReferenceSystem</a>
     */
    private ReferenceSystem referenceSystem(final JsonNode node) {
        final JsonNode crs = node.path(JSONMDWriter.PROPERTY_CRS);
        if (crs.isTextual()) {
            final CoordinateReferenceSystem resolved = decoder.crs(crs.textValue());
            if (resolved != null) {
                return resolved;
            }
        }
        Object name = null;
        final JsonNode identifier = node.path(JSONMDWriter.PROPERTY_REFERENCE_SYSTEM_IDENTIFIER);
        if (identifier.isObject()) {
            name = object(identifier, Identifier.class);
        }
        if (name == null && crs.isTextual()) {
            name = crs.textValue();
        }
        if (name == null) {
            decoder.warning("Reference system without identifier is ignored.");
            return null;
        }
        try {
            return new AbstractReferenceSystem(Map.of(ReferenceSystem.NAME_KEY, name));
        } catch (IllegalArgumentException e) {
            decoder.warning("Invalid reference system identifier: " + e.getMessage());
            return null;
        }
    }

    /**
     * Sets a property value, logging a warning if the value is not accepted.
     */
    private void set(final Map<String, Object> properties, final String key, final Object value) {
        try {
            properties.put(key, value);
        } catch (RuntimeException e) {
            decoder.warning("Property \"" + key + "\" can not be set: " + e.getMessage());
        }
    }

    /**
     * Returns the elements of a JSON array, or the given value if it is not an array.
     *
     * @param split  {@code false} if the JSON form of a single value can be an array (e.g. an interval).
     */
    private static Iterable<JsonNode> elements(final JsonNode value, final boolean split) {
        return (split && value.isArray()) ? value : List.of(value);
    }

    /**
     * Returns the SIS implementation of a metadata interface, or {@code null} if none.
     */
    private Class<?> implementation(final Class<?> type) {
        final Class<?> implementation = IMPLEMENTATIONS.get(type);
        return (implementation != null) ? implementation : standard.getImplementation(type);
    }
}
