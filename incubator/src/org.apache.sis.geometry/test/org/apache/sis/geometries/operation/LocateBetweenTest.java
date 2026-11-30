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

import java.util.stream.Stream;
import org.apache.sis.geometries.Geometry;

// Test dependencies
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;


/**
 * Tests the {@code locateBetween} operation of {@link GeometryProcessor}.
 * The test cases are declared in {@code LocateBetweenTest.adoc}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class LocateBetweenTest {
    /**
     * Creates a new test case.
     */
    public LocateBetweenTest() {
    }

    /**
     * Returns the test cases declared in {@code LocateBetweenTest.adoc}.
     * This method is public because JUnit cannot open the package of a named module.
     *
     * @return the test cases.
     */
    public static Stream<AsciiDocTestCase> cases() {
        return AsciiDocTestCase.read(LocateBetweenTest.class, "LocateBetweenTest.adoc");
    }

    /**
     * Tests {@code locateBetween(Geometry, String, Number, Number)} on one test case of {@code LocateBetweenTest.adoc}.
     *
     * @param test  the test case.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    public void testLocateBetween(final AsciiDocTestCase test) {
        final Geometry input = test.geometry("input");
        final String attribute = test.value("attribute");
        final double start = test.number("start");
        final double end = test.number("end");
        test.assertGeometry(() -> new GeometryProcessor().locateBetween(input, attribute, start, end));
    }
}
