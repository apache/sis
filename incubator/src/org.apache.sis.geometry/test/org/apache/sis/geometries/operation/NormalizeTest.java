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
import org.apache.sis.geometries.adapter.WellKnownText3;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;


/**
 * Tests the {@code normalize} operation of {@link GeometryProcessor}.
 * The test cases are declared in {@code NormalizeTest.adoc}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class NormalizeTest {
    /**
     * Creates a new test case.
     */
    public NormalizeTest() {
    }

    /**
     * Returns the test cases declared in {@code NormalizeTest.adoc}.
     * This method is public because JUnit cannot open the package of a named module.
     *
     * @return the test cases.
     */
    public static Stream<AsciiDocTestCase> cases() {
        return AsciiDocTestCase.read(NormalizeTest.class, "NormalizeTest.adoc");
    }

    /**
     * Tests {@code normalize(Geometry)} on one test case, and verifies that normalizing again changes nothing.
     * The geometries are compared by their Well-Known Text 3, which is written in canonical form.
     *
     * @param test  the test case.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    public void testNormalize(final AsciiDocTestCase test) {
        final WellKnownText3 codec = new WellKnownText3();
        final String expected = codec.encode(test.geometry("result"));
        final Geometry normalized = test.geometry("input").normalized();
        assertEquals(expected, codec.encode(normalized), test.description());
        assertEquals(expected, codec.encode(normalized.normalized()), "Normalizing twice shall change nothing.");
    }
}
