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

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.net.URL;
import java.nio.charset.Charset;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javax.measure.Unit;
import org.opengis.metadata.citation.CitationDate;
import org.opengis.metadata.citation.Telephone;
import org.opengis.metadata.citation.TelephoneType;
import org.opengis.referencing.IdentifiedObject;
import org.opengis.temporal.Instant;
import org.opengis.temporal.Period;
import org.opengis.temporal.TemporalPrimitive;
import org.opengis.util.ControlledVocabulary;
import org.opengis.util.FactoryException;
import org.opengis.util.InternationalString;
import org.opengis.util.MemberName;
import org.opengis.util.Record;
import org.apache.sis.measure.Angle;
import org.apache.sis.referencing.IdentifiedObjects;
import org.apache.sis.util.iso.Types;
import org.apache.sis.xml.ValueConverter;


/**
 * Converts SIS metadata values which are not metadata objects to JSON values.
 *
 * <p>The encoder holds the output locale and logs the values which cannot be encoded.
 *
 * @author Johann Sorel (Geomatys)
 * @see "OGC 24-017r1 table 4"
 * @see "ISO-19115-4:2026 section 5.1.3"
 */
final class JSONMDEncoder {

    /**
     * Name of the JSON member holding the value of a measure.
     */
    static final String PROPERTY_VALUE = "value";

    /**
     * Name of the JSON member holding the unit of measurement of a measure.
     */
    static final String PROPERTY_UOM = "uom";

    /**
     * Name of the JSON member holding the language of a locale.
     */
    static final String PROPERTY_LANGUAGE = "language";

    /**
     * Name of the JSON member holding the country of a locale.
     */
    static final String PROPERTY_COUNTRY = "country";

    /**
     * Name of the JSON member holding the character encoding of a locale.
     */
    static final String PROPERTY_CHARACTER_ENCODING = "characterEncoding";

    private static final Logger LOGGER = Logger.getLogger(JSONMDWriter.LOGGER_NAME);

    private final JsonNodeFactory factory = JsonNodeFactory.instance;

    private final Locale locale;

    /**
     * Creates an encoder writing texts in the given locale.
     *
     * @param locale locale of the JSON representation, use {@code Locale.ROOT} for the default text.
     */
    JSONMDEncoder(final Locale locale) {
        this.locale = Objects.requireNonNull(locale);
    }

    ObjectNode objectNode() {
        return factory.objectNode();
    }

    ArrayNode arrayNode() {
        return factory.arrayNode();
    }

    /**
     * Returns the JSON value of a SIS value, or {@code null} with a warning if the value type is not supported.
     *
     * @see "ISO-19115-4:2026 section 5.1.5"
     */
    JsonNode value(final Object value) {
        if (value instanceof InternationalString text) {
            return factory.textNode(text.toString(locale));                     // ISO-19115-4:2026 section 4.8
        } else if (value instanceof CharSequence text) {
            return factory.textNode(text.toString());
        } else if (value instanceof ControlledVocabulary code) {
            return factory.textNode(Types.getCodeName(code));                   // ISO-19115-4:2026 section 5.1.4
        } else if (value instanceof Boolean flag) {
            return factory.booleanNode(flag);
        } else if (value instanceof Number number) {
            return number(number);
        } else if (value instanceof Angle angle) {
            return factory.numberNode(angle.degrees());
        } else if (value instanceof Temporal time) {
            return date(time);
        } else if (value instanceof TemporalPrimitive time) {
            return time(time);
        } else if (value instanceof TemporalAmount duration) {
            return factory.textNode(duration.toString());
        } else if (value instanceof Unit<?> unit) {
            return factory.textNode(unit.toString());
        } else if (value instanceof URI || value instanceof URL) {
            return factory.textNode(value.toString());
        } else if (value instanceof Record record) {
            return record(record);
        } else if (value instanceof IdentifiedObject crs) {
            return crs(crs);
        } else if (value instanceof Locale language) {
            return text(language(language));
        } else if (value instanceof Charset encoding) {
            return text(ValueConverter.DEFAULT.toCharsetCode(null, encoding));
        }
        warning("Value of type " + value.getClass().getName() + " can not be encoded.");
        return null;
    }

    private JsonNode text(final String value) {
        return (value == null) ? null : factory.textNode(value);
    }

    private JsonNode number(final Number value) {
        if (value instanceof Double v)     return factory.numberNode(v);
        if (value instanceof Float v)      return factory.numberNode(v);
        if (value instanceof Long v)       return factory.numberNode(v);
        if (value instanceof Integer v)    return factory.numberNode(v);
        if (value instanceof Short v)      return factory.numberNode(v);
        if (value instanceof Byte v)       return factory.numberNode(v);
        if (value instanceof BigInteger v) return factory.numberNode(v);
        if (value instanceof BigDecimal v) return factory.numberNode(v);
        return factory.numberNode(value.doubleValue());
    }

    /**
     * Returns the date, or {@code null} with a warning if the temporal type is not supported.
     *
     * @see "ISO-19115-4:2026 section 5.1.3 d)"
     */
    private JsonNode date(final Temporal value) {
        final JSONMDDateOrDateTime date = toDate(value);
        return (date == null) ? null : factory.textNode(date.toString());
    }

    private JSONMDDateOrDateTime toDate(final Temporal value) {
        if (value == null) {
            return null;
        }
        try {
            return new JSONMDDateOrDateTime(value);
        } catch (IllegalArgumentException e) {
            warning(e.getMessage());
            return null;
        }
    }

    /**
     * Returns the instant or interval, or {@code null} with a warning if it cannot be encoded.
     *
     * <p>Constraints:
     * <ul>
     *   <li>only {@code Instant} and {@code Period} are supported,</li>
     *   <li>an instant without position cannot be encoded,</li>
     *   <li>a period bound without position is encoded as an open bound.</li>
     * </ul>
     *
     * @see "ISO-19115-4:2026 section 5.1.5"
     */
    private JsonNode time(final TemporalPrimitive value) {
        JSONMDInstantOrInterval time = null;
        if (value instanceof Period period) {
            final JSONMDDateOrDateTime begin = position(period.getBeginning());
            final JSONMDDateOrDateTime end = position(period.getEnding());
            if (begin != null || end != null) {
                time = new JSONMDInstantOrInterval(begin, end);
            }
        } else if (value instanceof Instant instant) {
            final JSONMDDateOrDateTime position = position(instant);
            if (position != null) {
                time = new JSONMDInstantOrInterval(position);
            }
        }
        if (time == null) {
            warning("Temporal primitive can not be encoded: " + value);
            return null;
        }
        final Object json = time.toJSON();
        if (json instanceof List<?> bounds) {
            final ArrayNode array = factory.arrayNode();
            for (final Object bound : bounds) {
                array.add(bound.toString());
            }
            return array;
        }
        return factory.textNode(json.toString());
    }

    private JSONMDDateOrDateTime position(final Instant instant) {
        return (instant == null) ? null : toDate(instant.getPosition());
    }

    /**
     * Returns the URN of a reference system, or {@code null} with a warning if none is found.
     *
     * @see "ISO-19115-4:2026 section 5.1.5"
     */
    JsonNode crs(final IdentifiedObject value) {
        try {
            final String urn = IdentifiedObjects.lookupURN(value, null);
            if (urn == null) {
                warning("No URN found for reference system " + IdentifiedObjects.getDisplayName(value, locale));
            }
            return text(urn);
        } catch (FactoryException e) {
            warning("No URN found for reference system: " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns a record as the value of its single field, or as an object with the field names as keys.
     */
    private JsonNode record(final Record record) {
        final Map<MemberName, Object> fields = record.getFields();
        if (fields.size() == 1) {
            return field(fields.values().iterator().next());
        }
        final ObjectNode json = factory.objectNode();
        for (final Map.Entry<MemberName, Object> entry : fields.entrySet()) {
            final JsonNode value = field(entry.getValue());
            if (value != null) {
                json.set(entry.getKey().toString(), value);
            }
        }
        return json;
    }

    private JsonNode field(final Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof CharSequence) {
            return value(value);
        }
        return factory.textNode(value.toString());
    }

    /**
     * Returns a value with its unit of measurement.
     *
     * @see "OGC 24-017r1 requirement 4 B"
     */
    JsonNode measure(final Number value, final Unit<?> unit) {
        final ObjectNode json = factory.objectNode();
        json.set(PROPERTY_VALUE, number(value));
        json.put(PROPERTY_UOM, unit.toString());
        return json;
    }

    /**
     * Returns the dates keyed by date type, or {@code null} if there is none.
     *
     * <p>Constraints:
     * <ul>
     *   <li>only one date per date type, other dates are ignored with a warning,</li>
     *   <li>dates without date type are ignored with a warning.</li>
     * </ul>
     *
     * @see "ISO-19115-4:2026 section 5.1.3 c)"
     */
    JsonNode dates(final Collection<?> values) {
        final ObjectNode json = factory.objectNode();
        for (final Object element : values) {
            if (element instanceof CitationDate date) {
                final JsonNode value = date(date.getReferenceDate());
                if (date.getDateType() == null) {
                    warning("Citation date without date type is ignored: " + value);
                } else if (value != null) {
                    final String type = Types.getCodeName(date.getDateType());
                    if (json.putIfAbsent(type, value) != null) {
                        warning("Only one citation date of type \"" + type + "\" can be encoded, " + value + " is ignored.");
                    }
                }
            }
        }
        return json.isEmpty() ? null : json;
    }

    /**
     * Returns the telephone numbers keyed by telephone type, or {@code null} if there is none.
     *
     * <p>Constraints:
     * <ul>
     *   <li>only one number per telephone type, other numbers are ignored with a warning,</li>
     *   <li>a number without telephone type is written with the {@code voice} type.</li>
     * </ul>
     *
     * @see "ISO-19115-4:2026 section 5.1.3 c)"
     */
    JsonNode phones(final Collection<?> values) {
        final ObjectNode json = factory.objectNode();
        for (final Object element : values) {
            if (element instanceof Telephone phone && phone.getNumber() != null) {
                final TelephoneType code = phone.getNumberType();
                final String type = Types.getCodeName(code != null ? code : TelephoneType.VOICE);
                if (json.putIfAbsent(type, factory.textNode(phone.getNumber())) != null) {
                    warning("Only one telephone number of type \"" + type + "\" can be encoded, "
                            + phone.getNumber() + " is ignored.");
                }
            }
        }
        return json.isEmpty() ? null : json;
    }

    /**
     * Returns a locale with its character encoding.
     *
     * <p>Constraints:
     * <ul>
     *   <li>the language is written as an ISO 639-2 three letters code when available,</li>
     *   <li>the character encoding is written as an ISO 19115 {@code MD_CharacterSetCode} (e.g. {@code utf8}).</li>
     * </ul>
     *
     * @see <a href="https://schemas.isotc211.org/json/19115/-4/mdj/1.0.0/mdj.json">mdj.json#PT_Locale</a>
     */
    JsonNode locale(final Locale language, final Charset encoding) {
        final ObjectNode json = factory.objectNode();
        if (language != null) {
            putText(json, PROPERTY_LANGUAGE, language(language));
            putText(json, PROPERTY_COUNTRY, ValueConverter.DEFAULT.toCountryCode(null, language));
        }
        putText(json, PROPERTY_CHARACTER_ENCODING, ValueConverter.DEFAULT.toCharsetCode(null, encoding));
        return json;
    }

    private static String language(final Locale language) {
        try {
            return ValueConverter.DEFAULT.toLanguageCode(null, language);
        } catch (MissingResourceException e) {
            return language.getLanguage().isEmpty() ? null : language.getLanguage();
        }
    }

    private static void putText(final ObjectNode json, final String name, final String value) {
        if (value != null) {
            json.put(name, value);
        }
    }

    /**
     * Logs a value which cannot be encoded.
     */
    void warning(final String message) {
        LOGGER.log(Level.WARNING, message);
    }
}
