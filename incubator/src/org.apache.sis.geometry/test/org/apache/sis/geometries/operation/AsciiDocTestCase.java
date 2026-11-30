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
package org.apache.sis.geometries.operation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.measure.Quantity;
import javax.measure.Unit;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.util.FactoryException;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.adapter.WellKnownText3;
import org.apache.sis.measure.Quantities;
import org.apache.sis.measure.Units;
import org.apache.sis.referencing.CRS;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import org.junit.jupiter.api.function.Executable;


/**
 * A test case read from an AsciiDoc file, with geometries in Well-Known Text 3.
 * The file is laid out as below:
 *
 * <ul>
 *   <li>Each level-2 section is a test case, whose title is the test identifier:
 *       lowercase words separated by hyphens, unique in the file.</li>
 *   <li>The paragraph below the title describes the test case.</li>
 *   <li>Each line of the form {@code key:: `value`} gives an operand or the expected outcome.
 *       A value can be wrapped in {@code +} signs, which AsciiDoc renders verbatim.</li>
 *   <li>The text before the first level-2 section is documentation, and {@code //} lines are comments.</li>
 * </ul>
 *
 * @param id           the test identifier, which is the JUnit display name.
 * @param description  the description of the test case.
 * @param values       the operands and the expected outcome, by key.
 *
 * @author Johann Sorel (Geomatys)
 */
record AsciiDocTestCase(String id, String description, Map<String,String> values) {
    /**
     * Pattern of the title of a test case.
     */
    private static final Pattern HEADER = Pattern.compile("== ([a-z0-9]+(?:-[a-z0-9]+)*)");

    /**
     * Pattern of a line giving an operand or the expected outcome.
     */
    private static final Pattern ENTRY = Pattern.compile("([a-z]+):: `(.*)`");

    /**
     * Reads the test cases of an AsciiDoc file located next to the given class.
     *
     * @param  caller  the test class, used for locating the file.
     * @param  file    the file name.
     * @return the test cases, in the order of the file.
     */
    static Stream<AsciiDocTestCase> read(final Class<?> caller, final String file) {
        final List<AsciiDocTestCase> cases = new ArrayList<>();
        final Set<String> ids = new HashSet<>();
        String id = null;
        final StringBuilder description = new StringBuilder();
        Map<String,String> values = new LinkedHashMap<>();
        final InputStream in = caller.getResourceAsStream(file);
        if (in == null) {
            fail("Test file not found: " + file);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("//")) {
                    continue;
                }
                if (line.startsWith("== ")) {
                    final Matcher m = HEADER.matcher(line);
                    if (!m.matches() || !ids.add(m.group(1))) {
                        fail("Invalid or duplicated test identifier in " + file + ": " + line);
                    }
                    if (id != null) {
                        cases.add(create(id, description, values));
                    }
                    id = m.group(1);
                    description.setLength(0);
                    values = new LinkedHashMap<>();
                } else if (id != null) {
                    final Matcher m = ENTRY.matcher(line);
                    if (m.matches()) {
                        String value = m.group(2);
                        if (value.length() >= 2 && value.startsWith("+") && value.endsWith("+")) {
                            value = value.substring(1, value.length() - 1);     // AsciiDoc passthrough.
                        }
                        if (values.put(m.group(1), value) != null) {
                            fail("Duplicated " + m.group(1) + " in test " + id);
                        }
                    } else if (!line.isBlank()) {
                        if (!values.isEmpty()) {
                            fail("Unexpected text after the values of test " + id + ": " + line);
                        }
                        description.append(description.isEmpty() ? "" : " ").append(line.strip());
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (id != null) {
            cases.add(create(id, description, values));
        }
        return cases.stream();
    }

    /**
     * Creates a test case after checking that it has a description and an expected outcome.
     */
    private static AsciiDocTestCase create(final String id, final CharSequence description, final Map<String,String> values) {
        if (description.isEmpty()) {
            fail("Test " + id + " has no description.");
        }
        if (values.containsKey("result") == values.containsKey("error")) {
            fail("Test " + id + " shall have either a result or an error.");
        }
        return new AsciiDocTestCase(id, description.toString(), values);
    }

    /**
     * Returns a required value.
     */
    String value(final String key) {
        final String value = values.get(key);
        if (value == null) {
            fail("Test " + id + " has no " + key + '.');
        }
        return value;
    }

    /**
     * Returns a required geometry, decoded from Well-Known Text 3.
     */
    Geometry geometry(final String key) {
        return new WellKnownText3().decode(value(key));
    }

    /**
     * Returns a required number.
     */
    double number(final String key) {
        return Double.parseDouble(value(key));
    }

    /**
     * Returns a required quantity, written as a number optionally followed by a unit symbol:
     * {@code 10 m}, {@code 1 deg}, {@code inf}. A quantity without unit is dimensionless.
     */
    Quantity<?> quantity(final String key) {
        final String[] parts = value(key).strip().split("\\s+", 2);
        final double amount = switch (parts[0]) {
            case "inf", "+inf" -> Double.POSITIVE_INFINITY;
            case "-inf" -> Double.NEGATIVE_INFINITY;
            default -> Double.parseDouble(parts[0]);
        };
        final Unit<?> unit = (parts.length > 1) ? Units.valueOf(parts[1]) : Units.UNITY;
        return Quantities.create(amount, unit);
    }

    /**
     * Returns a required coordinate reference system, given by its authority code.
     */
    CoordinateReferenceSystem crs(final String key) {
        try {
            return CRS.forCode(value(key));
        } catch (FactoryException e) {
            throw new AssertionError("Test " + id + " has an invalid CRS.", e);
        }
    }

    /**
     * Returns the expected boolean result.
     */
    boolean booleanResult() {
        final String result = value("result");
        if (!result.equals("true") && !result.equals("false")) {
            fail("Test " + id + " shall have a true or false result.");
        }
        return Boolean.parseBoolean(result);
    }

    /**
     * Returns whether this test case expects an error instead of a result.
     */
    boolean expectsError() {
        return values.containsKey("error");
    }

    /**
     * Asserts that the given operation throws the expected error, an exception whose class
     * or one of its parent classes has the simple name given by the {@code error} value.
     */
    void assertError(final Executable operation) {
        final String expected = value("error");
        final Exception error = assertThrows(Exception.class, operation, description);
        for (Class<?> type = error.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getSimpleName().equals(expected)) {
                return;
            }
        }
        throw new AssertionError("Expected " + expected + " but got " + error, error);
    }

    /**
     * Verifies a relation between the {@code input} and {@code other} geometries:
     * its result against the {@code result} value, or its failure against the {@code error} value.
     *
     * @param relation  the relation to test, invoked with the input then the other geometry.
     */
    void assertRelation(final BiPredicate<Geometry, Geometry> relation) {
        final Geometry input = geometry("input");
        final Geometry other = geometry("other");
        if (expectsError()) {
            assertError(() -> relation.test(input, other));
        } else {
            assertEquals(booleanResult(), relation.test(input, other), description);
        }
    }

    /**
     * Verifies an operation returning a geometry: its result against the {@code result} geometry,
     * or its failure against the {@code error} value. The {@code compare} value selects the comparison:
     *
     * <ul>
     *   <li>{@code exact} (the default): the Well-Known Text 3 of the two geometries are equal.</li>
     *   <li>{@code normalized}: the same after {@link Geometry#normalized()}, which ignores the
     *       first vertex of the rings and the order of the parts.</li>
     *   <li>{@code emptiness}: the result is empty, whatever its type.</li>
     * </ul>
     *
     * @param operation  the operation to test, which shall not decode the geometries itself.
     */
    void assertGeometry(final Supplier<Geometry> operation) {
        if (expectsError()) {
            assertError(operation::get);
            return;
        }
        final Geometry actual = operation.get();
        final WellKnownText3 codec = new WellKnownText3();
        switch (values.getOrDefault("compare", "exact")) {
            case "exact"      -> assertEquals(codec.encode(geometry("result")), codec.encode(actual), description);
            case "normalized" -> assertEquals(codec.encode(geometry("result").normalized()), codec.encode(actual.normalized()), description);
            case "emptiness"  -> assertTrue(actual.isEmpty(), description);
            default -> fail("Test " + id + " has an unknown comparison: " + values.get("compare"));
        }
    }

    /**
     * Returns the identifier, which is the JUnit display name of the test case.
     */
    @Override
    public String toString() {
        return id;
    }
}
