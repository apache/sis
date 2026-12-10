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

import java.lang.reflect.Method;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.time.format.DateTimeParseException;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import java.util.ArrayList;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.fasterxml.jackson.databind.JsonNode;
import javax.measure.IncommensurableException;
import javax.measure.UnconvertibleException;
import javax.measure.Quantity;
import javax.measure.Unit;
import javax.measure.format.MeasurementParseException;
import org.opengis.metadata.citation.CitationDate;
import org.opengis.metadata.citation.DateType;
import org.opengis.metadata.citation.Telephone;
import org.opengis.metadata.citation.TelephoneType;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.temporal.TemporalPrimitive;
import org.opengis.util.CodeList;
import org.opengis.util.FactoryException;
import org.opengis.util.InternationalString;
import org.opengis.util.Record;
import org.apache.sis.measure.Angle;
import org.apache.sis.measure.Units;
import org.apache.sis.measure.Quantities;
import org.apache.sis.metadata.iso.citation.DefaultCitationDate;
import org.apache.sis.metadata.iso.citation.DefaultTelephone;
import org.apache.sis.referencing.CRS;
import org.apache.sis.temporal.GeneralDuration;
import org.apache.sis.util.SimpleInternationalString;
import org.apache.sis.util.iso.DefaultRecord;
import org.apache.sis.util.iso.DefaultRecordType;
import org.apache.sis.util.iso.Types;
import org.apache.sis.xml.ValueConverter;


/**
 * Converts JSON values to SIS metadata values which are not metadata objects.
 *
 * <p>The decoder logs the values which cannot be decoded, and returns {@code null} for them.
 *
 * @author Johann Sorel (Geomatys)
 * @see "OGC 24-017r1 table 4"
 * @see "ISO-19115-4:2026 section 5.1.3"
 */
final class JSONMDDecoder {

    private static final Logger LOGGER = Logger.getLogger(JSONMDWriter.LOGGER_NAME);

    JSONMDDecoder() {
    }

    /**
     * Returns the SIS value of the given type, or {@code null} with a warning if the value cannot be decoded.
     *
     * @param  node  the JSON value, not null.
     * @param  type  the type of the SIS value.
     */
    Object value(final JsonNode node, final Class<?> type) {
        if (node.isValueNode() && !node.isNull()) {
            if (CharSequence.class.isAssignableFrom(type)) {
                return InternationalString.class.isAssignableFrom(type)
                        ? new SimpleInternationalString(node.asText()) : node.asText();
            } else if (CodeList.class.isAssignableFrom(type)) {
                return code(type.asSubclass(CodeList.class), node.asText());
            } else if (Enum.class.isAssignableFrom(type)) {
                return enumeration(type.asSubclass(Enum.class), node.asText());
            } else if (type == Boolean.class && node.isBoolean()) {
                return node.booleanValue();
            } else if (Number.class.isAssignableFrom(type) && node.isNumber()) {
                return number(node, type);
            } else if (Angle.class.isAssignableFrom(type) && node.isNumber()) {
                return node.doubleValue();          // Converted to longitude or latitude by SIS.
            } else if (type == Temporal.class) {
                return date(node.asText());
            } else if (type == TemporalAmount.class) {
                return duration(node.asText());
            } else if (type == Unit.class) {
                return unit(node.asText());
            } else if (type == URI.class) {
                return uri(node.asText());
            } else if (CoordinateReferenceSystem.class.isAssignableFrom(type)) {
                return crs(node.asText());
            } else if (type == Locale.class) {
                return locale(node.asText(), null);
            } else if (type == Charset.class) {
                return charset(node.asText());
            }
        }
        if (type == TemporalPrimitive.class) {
            return time(node);
        } else if (type == Record.class) {
            return record(node);
        }
        warning("Value " + node + " can not be decoded as " + type.getSimpleName() + '.');
        return null;
    }

    private Object number(final JsonNode node, final Class<?> type) {
        if (type == Double.class)  return node.doubleValue();
        if (type == Float.class)   return node.floatValue();
        if (type == Long.class)    return node.longValue();
        if (type == Integer.class) return node.intValue();
        if (type == Short.class)   return node.shortValue();
        return node.numberValue();
    }

    /**
     * Returns the code list value, creating a new code with a warning if the name is unknown.
     *
     * @see "ISO-19115-4:2026 section 5.1.4"
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object code(final Class<? extends CodeList> type, final String name) {
        return Types.forCodeName((Class) type, name, (String unknown) -> {
            warning("Unknown " + type.getSimpleName() + " code \"" + unknown + "\", a new code is created.");
            try {
                final Method valueOf = type.getMethod("valueOf", String.class);
                return (CodeList) valueOf.invoke(null, unknown);
            } catch (ReflectiveOperationException e) {
                warning("Can not create code \"" + unknown + "\": " + e);
                return null;
            }
        });
    }

    /**
     * Returns the enumeration value, or {@code null} with a warning if the name is unknown.
     *
     * <p>Enumerations such as {@code TopicCategory} cannot be extended.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object enumeration(final Class<? extends Enum> type, final String name) {
        final Object value = Types.forEnumName((Class) type, name);
        if (value == null) {
            warning("Unknown " + type.getSimpleName() + " value \"" + name + "\".");
        }
        return value;
    }

    /**
     * Returns the date or date-time, or {@code null} with a warning if the text cannot be parsed.
     *
     * @see "ISO-19115-4:2026 section 5.1.3 d)"
     */
    private Temporal date(final String text) {
        try {
            return new JSONMDDateOrDateTime(text).getValue();
        } catch (IllegalArgumentException | DateTimeParseException e) {
            warning("Invalid date \"" + text + "\": " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns the instant or interval, or {@code null} with a warning if the value cannot be parsed.
     *
     * @see "ISO-19115-4:2026 section 5.1.5"
     */
    private TemporalPrimitive time(final JsonNode node) {
        try {
            return new JSONMDInstantOrInterval(node).toTemporal();
        } catch (IllegalArgumentException | DateTimeParseException e) {
            warning("Invalid instant or interval " + node + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns the ISO 8601 duration, or {@code null} with a warning if the text cannot be parsed.
     *
     * @see "ISO-19115-4:2026 section 5.1.5"
     */
    private TemporalAmount duration(final String text) {
        try {
            return GeneralDuration.parse(text);
        } catch (DateTimeParseException e) {
            warning("Invalid duration \"" + text + "\": " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns the unit of measurement, or {@code null} with a warning if the symbol cannot be parsed.
     */
    private Unit<?> unit(final String symbol) {
        try {
            return Units.valueOf(symbol);
        } catch (MeasurementParseException e) {
            warning("Invalid unit of measurement \"" + symbol + "\": " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns the URI, or {@code null} with a warning if the text is not a valid URI.
     */
    private URI uri(final String text) {
        try {
            return new URI(text);
        } catch (URISyntaxException e) {
            warning("Invalid URI \"" + text + "\": " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns the coordinate reference system for the given URI or code,
     * or {@code null} with a warning if the reference system cannot be created.
     *
     * @see "ISO-19115-4:2026 section 5.1.5"
     */
    CoordinateReferenceSystem crs(final String code) {
        try {
            return CRS.forCode(code);
        } catch (FactoryException e) {
            warning("Can not create reference system \"" + code + "\": " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns a record of a single number or text.
     *
     * <p>Constraints:
     * <ul>
     *   <li>only numbers and texts are supported, other values are ignored with a warning.</li>
     * </ul>
     */
    private Record record(final JsonNode node) {
        final DefaultRecord record;
        if (node.isNumber()) {
            record = new DefaultRecord(DefaultRecordType.SINGLE_REAL);
            record.setAll(node.doubleValue());
        } else if (node.isTextual()) {
            record = new DefaultRecord(DefaultRecordType.SINGLE_STRING);
            record.setAll(node.textValue());
        } else {
            warning("Record value is not supported: " + node);
            return null;
        }
        return record;
    }

    /**
     * Returns a value with its unit of measurement converted to the given unit.
     *
     * <p>The value can be a number in the target unit, or an object with {@code value} and {@code uom} members.
     * A single-element array as value (as in the ISO 19115-4 reference example) is also accepted.
     * Returns {@code null} with a warning if the value or the unit is invalid.
     *
     * @see "OGC 24-017r1 requirement 4 B"
     */
    Quantity<?> measure(final JsonNode node, final Unit<?> target) {
        if (node.isNumber()) {
            return quantity(node.doubleValue(), target);
        }
        JsonNode number = node.path(JSONMDEncoder.PROPERTY_VALUE);
        if (number.isArray() && number.size() == 1) {
            number = number.get(0);
        }
        if (!number.isNumber()) {
            warning("Expected a numeric value, found: " + node);
            return null;
        }
        final JsonNode symbol = node.path(JSONMDEncoder.PROPERTY_UOM);
        if (!symbol.isTextual()) {
            return quantity(number.doubleValue(), target);
        }
        final Unit<?> unit = unit(symbol.textValue());
        if (unit == null) {
            return null;
        }
        try {
            return quantity(unit.getConverterToAny(target).convert(number.doubleValue()), target);
        } catch (IncommensurableException | UnconvertibleException e) {
            warning("Unit \"" + unit + "\" can not be converted to " + target + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Creates a quantity for the given value in the given unit of measurement.
     * The parameterized type is not known at compile time, but the returned object
     * is an instance of the quantity type associated to the given unit (e.g. {@code Length}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Quantity<?> quantity(final double value, final Unit<?> unit) {
        return Quantities.create(value, (Unit) unit);
    }

    /**
     * Returns the dates of an object having the date type codes as keys.
     *
     * @see "ISO-19115-4:2026 section 5.1.3 c)"
     */
    List<CitationDate> dates(final JsonNode node) {
        final List<CitationDate> result = new ArrayList<>();
        for (final Map.Entry<String, JsonNode> entry : node.properties()) {
            final Temporal date = date(entry.getValue().asText());
            if (date != null) {
                final DateType type = (DateType) code(DateType.class, entry.getKey());
                result.add(new DefaultCitationDate(date, type));
            }
        }
        return result;
    }

    /**
     * Returns the telephones of an object having the telephone type codes as keys.
     *
     * @see "ISO-19115-4:2026 section 5.1.3 c)"
     */
    List<Telephone> phones(final JsonNode node) {
        final List<Telephone> result = new ArrayList<>();
        for (final Map.Entry<String, JsonNode> entry : node.properties()) {
            if (entry.getValue().isTextual()) {
                final TelephoneType type = (TelephoneType) code(TelephoneType.class, entry.getKey());
                result.add(new DefaultTelephone(entry.getValue().textValue(), type));
            }
        }
        return result;
    }

    /**
     * Adds a locale and its character encoding to the given map.
     *
     * <p>Invalid language, country or encoding codes are ignored with a warning.
     *
     * @see <a href="https://schemas.isotc211.org/json/19115/-4/mdj/1.0.0/mdj.json">mdj.json#PT_Locale</a>
     */
    void addLocale(final JsonNode node, final Map<Locale, Charset> target) {
        final JsonNode language = node.path(JSONMDEncoder.PROPERTY_LANGUAGE);
        final JsonNode country  = node.path(JSONMDEncoder.PROPERTY_COUNTRY);
        final JsonNode encoding = node.path(JSONMDEncoder.PROPERTY_CHARACTER_ENCODING);
        final Locale locale = language.isTextual() ? locale(language.textValue(), country.textValue()) : null;
        final Charset charset = encoding.isTextual() ? charset(encoding.textValue()) : null;
        if (locale != null || charset != null) {
            target.putIfAbsent(locale, charset);
        }
    }

    private Locale locale(final String language, final String country) {
        final String code = (country == null) ? language : language + '_' + country;
        try {
            return ValueConverter.DEFAULT.toLocale(null, code);
        } catch (IllformedLocaleException e) {
            warning("Invalid locale \"" + code + "\": " + e.getMessage());
            return null;
        }
    }

    private Charset charset(final String code) {
        try {
            return ValueConverter.DEFAULT.toCharset(null, code);
        } catch (IllegalArgumentException e) {
            warning("Invalid character encoding \"" + code + "\": " + e.getMessage());
            return null;
        }
    }

    /**
     * Logs a value which cannot be decoded.
     */
    void warning(final String message) {
        LOGGER.log(Level.WARNING, message);
    }
}
