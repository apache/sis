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
import javax.measure.Quantity;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.Surface;
import org.apache.sis.measure.Quantities;
import org.apache.sis.measure.Units;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;


/**
 * Tests the {@code buffer} operations of {@link GeometryProcessor}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class BufferTest extends AbstractD9IMTest {
    /**
     * Returns the test cases declared in {@code BufferTest.adoc}.
     * This method is public because JUnit cannot open the package of a named module.
     *
     * @return the test cases.
     */
    public static Stream<AsciiDocTestCase> cases() {
        return AsciiDocTestCase.read(BufferTest.class, "BufferTest.adoc");
    }

    /**
     * Tests {@code buffer(Geometry, Quantity)} on one test case of {@code BufferTest.adoc}.
     *
     * @param test  the test case.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    public void testBuffer(final AsciiDocTestCase test) {
        final Geometry input = test.geometry("input");
        final Quantity<?> radius = test.quantity("radius");
        test.assertGeometry(() -> new GeometryProcessor().buffer(input, radius));
    }

    /**
     * Tests that growing a buffer around a point gives a surface approximating a disk.
     * The operation is delegated to JTS, which approximates the disk by a polygon inscribed
     * in it. The area of that polygon is therefore slightly less than the area of the disk,
     * by an amount which depends on the number of segments used by JTS for each quadrant.
     * This test verifies only that the result is close to the disk, not the exact number
     * of segments.
     */
    @Test
    public void testBufferOfPoint() {
        final double radius = 10;
        final Geometry result = new GeometryProcessor().buffer(POINT_A, Quantities.create(radius, Units.METRE));
        assertFalse(result.isEmpty(), "The buffer of a point with a positive radius is not empty.");

        final Surface surface = assertInstanceOf(Surface.class, result, "The buffer of a point is a surface.");
        final double area = surface.getArea().getValue().doubleValue();
        final double disk = Math.PI * radius * radius;
        assertTrue(area <= disk, () -> "Inscribed polygon area " + area + " cannot exceed disk area " + disk);
        assertTrue(area >= 0.95 * disk, () -> "Area " + area + " is too far from the disk area " + disk);
    }

}
