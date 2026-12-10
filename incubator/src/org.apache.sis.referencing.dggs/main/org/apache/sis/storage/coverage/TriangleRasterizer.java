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

import java.awt.image.WritableRaster;
import org.opengis.coverage.CannotEvaluateException;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.TransformException;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.maths.Maths;
import org.apache.sis.maths.Vector;


/**
 * Writes the interpolated attributes of triangles in the pixels whose center is inside the triangles.
 * Pixel centers are at integer grid coordinates.
 *
 * <ul>
 *   <li>A pixel is inside if its barycentric weights are positive, with a tolerance of {@value #TOLERANCE}
 *       on the edge opposite to the first corner.</li>
 *   <li>Triangles can be drawn from many threads. Pixels shared by two triangles get the value of the last one.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 */
final class TriangleRasterizer {
    /**
     * Tolerance on the sum of the second and third barycentric weights.
     */
    private static final double TOLERANCE = 0.001;

    /**
     * The raster where to write the attributes, one band per attribute.
     */
    private final WritableRaster raster;

    /**
     * Transform from the horizontal coordinates of the triangles to grid coordinates.
     */
    private final MathTransform tinToGrid;

    /**
     * Name of the attribute written in each band.
     */
    private final String[] attributes;

    /**
     * Raster bounds, maximum values exclusive.
     */
    private final int minX, minY, maxX, maxY;

    /**
     * Creates a rasterizer writing in the given raster.
     *
     * @param raster      the raster where to write, one band per attribute.
     * @param tinToGrid   two-dimensional transform from the horizontal coordinates of the triangles to grid coordinates.
     * @param attributes  name of the attribute written in each band.
     */
    TriangleRasterizer(final WritableRaster raster, final MathTransform tinToGrid, final String[] attributes) {
        this.raster     = raster;
        this.tinToGrid  = tinToGrid;
        this.attributes = attributes.clone();
        minX = raster.getMinX();
        minY = raster.getMinY();
        maxX = minX + raster.getWidth();
        maxY = minY + raster.getHeight();
    }

    /**
     * Writes the given triangle.
     *
     * @param  triangle  the triangle to write.
     * @throws TransformException if the corners cannot be transformed to grid coordinates.
     * @throws CannotEvaluateException if an attribute is missing.
     */
    void draw(final Triangle triangle) throws TransformException {
        final DataPoints corners = triangle.getExteriorRing().getDataPoints();
        final double[] xy = new double[6];
        for (int i = 0; i < 3; i++) {
            final Vector<?> position = corners.getPosition(i);
            xy[i*2  ] = position.get(0);
            xy[i*2+1] = position.get(1);
        }
        tinToGrid.transform(xy, 0, xy, 0, 3);
        final int xmin = clamp(Math.min(xy[0], Math.min(xy[2], xy[4])),     minX, maxX);
        final int xmax = clamp(Math.max(xy[0], Math.max(xy[2], xy[4])) + 1, minX, maxX);
        final int ymin = clamp(Math.min(xy[1], Math.min(xy[3], xy[5])),     minY, maxY);
        final int ymax = clamp(Math.max(xy[1], Math.max(xy[3], xy[5])) + 1, minY, maxY);
        for (int y = ymin; y < ymax; y++) {
            for (int x = xmin; x < xmax; x++) {
                final double[] weights = Maths.getBarycentricValue2D(xy[0], xy[1], xy[2], xy[3], xy[4], xy[5], x, y);
                if (weights[1] >= 0 && weights[2] >= 0 && weights[1] + weights[2] <= 1 + TOLERANCE) {
                    final double[] pixel = sample(triangle.interpolate(weights));
                    synchronized (raster) {
                        raster.setPixel(x, y, pixel);
                    }
                }
            }
        }
    }

    /**
     * Returns the attribute values of the given point, in band order.
     */
    private double[] sample(final Point point) {
        final double[] pixel = new double[attributes.length];
        for (int i = 0; i < pixel.length; i++) {
            final Vector<?> value = point.getAttribute(attributes[i]);
            if (value == null) {
                throw new CannotEvaluateException("No attribute named \"" + attributes[i] + "\" in the TIN.");
            }
            pixel[i] = value.get(0);
        }
        return pixel;
    }

    /**
     * Returns the floor of the given grid coordinate, clamped to the given range.
     * NaN is clamped to the maximum, so that nothing is drawn.
     */
    private static int clamp(final double value, final int min, final int max) {
        if (!(value < max)) {
            return max;
        }
        return (int) Math.max(min, Math.floor(value));
    }
}
