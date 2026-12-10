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

import java.awt.image.BandedSampleModel;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.util.Arrays;
import org.opengis.referencing.operation.MathTransform;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.referencing.CommonCRS;
import org.apache.sis.referencing.operation.transform.MathTransforms;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link TriangleRasterizer}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class TriangleRasterizerTest {
    /**
     * Not-a-number, for readability of expected rasters.
     */
    private static final double NaN = Double.NaN;

    /**
     * Creates a new test case.
     */
    public TriangleRasterizerTest() {
    }

    /**
     * Creates a 4×4 single-band raster filled with NaN.
     */
    private static WritableRaster raster() {
        final WritableRaster raster = Raster.createWritableRaster(new BandedSampleModel(DataBuffer.TYPE_DOUBLE, 4, 4, 1), null);
        final double[] fill = new double[16];
        Arrays.fill(fill, NaN);
        raster.setSamples(0, 0, 4, 4, 0, fill);
        return raster;
    }

    /**
     * Creates a triangle with a "value" attribute at each corner.
     */
    private static Triangle triangle(final double x1, final double y1, final double v1,
                                     final double x2, final double y2, final double v2,
                                     final double x3, final double y3, final double v3)
    {
        final MeshPrimitive.Triangles primitive = new MeshPrimitive.Triangles();
        primitive.setPositions(NDArrays.of(CommonCRS.WGS84.normalizedGeographic(), x1, y1, x2, y2, x3, y3));
        primitive.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2));
        primitive.setAttribute("value", NDArrays.of(1, v1, v2, v3));
        return primitive.getPatchN(0);
    }

    /**
     * Rasterizes the given triangle and returns all samples, row by row.
     */
    private static double[] draw(final Triangle triangle, final MathTransform tinToGrid) throws Exception {
        final WritableRaster raster = raster();
        new TriangleRasterizer(raster, tinToGrid, new String[] {"value"}).draw(triangle);
        return raster.getSamples(0, 0, 4, 4, 0, (double[]) null);
    }

    /**
     * Tests a triangle in grid coordinates. The value is 10x + 20y.
     * Pixels on the hypotenuse are inside.
     */
    @Test
    public void testDraw() throws Exception {
        assertArrayEquals(new double[] {
                 0,  10,  20,  30,
                20,  30,  40, NaN,
                40,  50, NaN, NaN,
                60, NaN, NaN, NaN
            }, draw(triangle(0, 0, 0,  3, 0, 30,  0, 3, 60), MathTransforms.identity(2)), 1e-9);
    }

    /**
     * Tests that corners are transformed to grid coordinates before rasterization.
     */
    @Test
    public void testTransform() throws Exception {
        assertArrayEquals(new double[] {
                 0,  10,  20,  30,
                20,  30,  40, NaN,
                40,  50, NaN, NaN,
                60, NaN, NaN, NaN
            }, draw(triangle(0, 0, 0,  30, 0, 30,  0, 30, 60), MathTransforms.scale(0.1, 0.1)), 1e-9);
    }

    /**
     * Tests a triangle larger than the raster.
     */
    @Test
    public void testClamp() throws Exception {
        final double[] expected = new double[16];
        Arrays.fill(expected, 5);
        assertArrayEquals(expected, draw(triangle(-10, -10, 5,  20, -10, 5,  -10, 20, 5), MathTransforms.identity(2)), 1e-9);
    }

    /**
     * Tests that a triangle with collinear corners draws nothing.
     */
    @Test
    public void testDegenerate() throws Exception {
        final double[] expected = new double[16];
        Arrays.fill(expected, NaN);
        assertArrayEquals(expected, draw(triangle(0, 0, 1,  1, 1, 1,  2, 2, 1), MathTransforms.identity(2)));
    }
}
