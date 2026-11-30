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
import org.apache.sis.geometries.Plane;
import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;


/**
 * Tests the {@code intersects} operations of {@link GeometryProcessor}.
 * The test cases are declared in {@code IntersectsTest.adoc}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class IntersectsTest {
    /**
     * Creates a new test case.
     */
    public IntersectsTest() {
    }

    /**
     * Returns the test cases declared in {@code IntersectsTest.adoc}.
     * This method is public because JUnit cannot open the package of a named module.
     *
     * @return the test cases.
     */
    public static Stream<AsciiDocTestCase> cases() {
        return AsciiDocTestCase.read(IntersectsTest.class, "IntersectsTest.adoc");
    }

    /**
     * Tests {@code intersects(Geometry, Geometry)} on one test case.
     *
     * @param test  the test case.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    public void testIntersects(final AsciiDocTestCase test) {
        test.assertRelation(new GeometryProcessor()::intersects);
    }

    /**
     * Tests {@code intersects(Geometry, Geometry)} between a ray and a plane of finite size, which is not supported.
     * This case is not in {@code IntersectsTest.adoc} because Well-Known Text 3 cannot hold a bounded plane.
     */
    @Test
    public void testBoundedPlane() {
        final Plane quad = new Plane(AbstractD9IMTest.CRS_3D, Vector.of(0.0, 0.0, 5.0), Vector.of(0.0, 0.0, 1.0));
        quad.setSizeX(2);
        quad.setSizeZ(2);
        final Geometry ray = AbstractD9IMTest.ray(1, 2, 0, 0, 0, 1);
        assertThrows(OperationException.class, () -> new GeometryProcessor().intersects(ray, quad));
    }
}
