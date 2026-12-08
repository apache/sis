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
package org.apache.sis.storage.coverage;

import java.util.List;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometry.DirectPosition2D;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.referencing.CommonCRS;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link PreparedTINCoverage}.
 *
 * <p>The TIN is a 10×10 square split along its diagonal into two triangles, translated along x.
 * Corner temperatures are 100, 200, 300 and 400, corner depths are 1, 2, 3 and 4.
 * The two-component "wind" attribute cannot be a sample dimension.</p>
 *
 * @author Johann Sorel (Geomatys)
 */
public class PreparedTINCoverageTest {
    /**
     * Tolerance on interpolated values.
     */
    private static final double TOLERANCE = 1e-9;

    /**
     * Creates a new test case.
     */
    public PreparedTINCoverageTest() {
    }

    /**
     * Creates the square described in the class Javadoc.
     *
     * @param crs  CRS of the positions, two- or three-dimensional.
     * @param dx   translation along x.
     */
    private static MeshPrimitive.Triangles square(final CoordinateReferenceSystem crs, final double dx) {
        final MeshPrimitive.Triangles primitive = new MeshPrimitive.Triangles();
        if (crs.getCoordinateSystem().getDimension() == 3) {
            primitive.setPositions(NDArrays.of(crs,
                    dx +  0.0,  0.0,  0.0,
                    dx + 10.0,  0.0, 10.0,
                    dx + 10.0, 10.0, 20.0,
                    dx +  0.0, 10.0, 10.0));
        } else {
            primitive.setPositions(NDArrays.of(crs,
                    dx +  0.0,  0.0,
                    dx + 10.0,  0.0,
                    dx + 10.0, 10.0,
                    dx +  0.0, 10.0));
        }
        primitive.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 0, 2, 3));
        primitive.setAttribute("temperature", NDArrays.of(1, 100.0, 200.0, 300.0, 400.0));
        primitive.setAttribute("depth",       NDArrays.of(1, 1.0, 2.0, 3.0, 4.0));
        primitive.setAttribute("wind",        NDArrays.of(2, 1.0, 0.0, 1.0, 0.0, 1.0, 0.0, 1.0, 0.0));
        return primitive;
    }

    /**
     * Creates a sample dimension of the given name.
     */
    private static SampleDimension dimension(final String name) {
        return new SampleDimension.Builder().setName(name).build();
    }

    /**
     * Tests the sample dimensions derived from the one-component attributes, sorted by name.
     */
    @Test
    public void testDerivedSampleDimensions() {
        final PreparedTINCoverage coverage = new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 0));
        assertEquals(List.of("depth", "temperature"),
                coverage.getSampleDimensions().stream().map((s) -> s.getName().toString()).toList());
    }

    /**
     * Tests explicit sample dimensions, used in the given order.
     */
    @Test
    public void testExplicitSampleDimensions() {
        final PreparedTINCoverage coverage = new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 0),
                dimension("temperature"), dimension("depth"));
        assertEquals(List.of(dimension("temperature"), dimension("depth")), coverage.getSampleDimensions());
        assertArrayEquals(new double[] {200, 2}, coverage.evaluator().apply(new DirectPosition2D(7.5, 2.5)), TOLERANCE);
    }

    /**
     * Tests that a sample dimension without attribute is rejected.
     */
    @Test
    public void testMissingAttribute() {
        assertThrows(IllegalArgumentException.class,
                () -> new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 0), dimension("salinity")));
    }

    /**
     * Tests that a sample dimension on a multi-component attribute is rejected.
     */
    @Test
    public void testMultiComponentAttribute() {
        assertThrows(IllegalArgumentException.class,
                () -> new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 0), dimension("wind")));
    }

    /**
     * Tests {@link PreparedTINCoverage#combine(List)}.
     */
    @Test
    public void testCombine() throws Exception {
        final PreparedTINCoverage combined = PreparedTINCoverage.combine(List.of(
                new PreparedTINCoverage(square(TINCoverageTest.CRS3D,  0)),
                new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 10))));
        assertEquals(4, combined.getPatches(null).count());
        assertEquals(20, combined.getDomain().getEnvelope().getMaximum(0));
        assertEquals(List.of(dimension("depth"), dimension("temperature")), combined.getSampleDimensions());
        assertArrayEquals(new double[] {2, 200}, combined.evaluator().apply(new DirectPosition2D(17.5, 2.5)), TOLERANCE);
    }

    /**
     * Tests that {@link PreparedTINCoverage#combine(List)} rejects different CRS.
     */
    @Test
    public void testCombineDifferentCRS() {
        final List<PreparedTINCoverage> coverages = List.of(
                new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 0)),
                new PreparedTINCoverage(square(CommonCRS.WGS84.normalizedGeographic(), 10)));
        assertThrows(IllegalArgumentException.class, () -> PreparedTINCoverage.combine(coverages));
    }

    /**
     * Tests that {@link PreparedTINCoverage#combine(List)} rejects different sample dimensions.
     */
    @Test
    public void testCombineDifferentSampleDimensions() {
        final List<PreparedTINCoverage> coverages = List.of(
                new PreparedTINCoverage(square(TINCoverageTest.CRS3D,  0)),
                new PreparedTINCoverage(square(TINCoverageTest.CRS3D, 10), dimension("temperature")));
        assertThrows(IllegalArgumentException.class, () -> PreparedTINCoverage.combine(coverages));
    }

    /**
     * Tests that {@link PreparedTINCoverage#combine(List)} rejects an empty list.
     */
    @Test
    public void testCombineEmpty() {
        assertThrows(IllegalArgumentException.class, () -> PreparedTINCoverage.combine(List.of()));
    }
}
