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

import org.apache.sis.geometries.Geometry;


/**
 * Simplification of geometries removing the points too close to the previous point kept.
 * This is faster than the {@linkplain DouglasPeucker Douglas-Peucker} algorithm but keeps more points,
 * so it is often used to remove the noise of dense lines before the Douglas-Peucker algorithm.
 *
 * <ul>
 *   <li>The first and last points of each line are kept.</li>
 *   <li>The geometry types and attributes are handled as described in {@link DouglasPeucker}:
 *       rings keep at least the four points of a triangle, points having a non-finite coordinate are kept, etc.</li>
 *   <li>When no point is removed, the given geometry is returned unchanged.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see <a href="https://psimpl.sourceforge.net/radial-distance.html">Radial distance simplification</a>
 */
public final class RadialDistance {

    private RadialDistance() {
    }

    /**
     * Simplifies the given geometry.
     *
     * @param  geometry   the geometry to simplify.
     * @param  tolerance  minimal distance between two consecutive points of the simplified geometry.
     *                    If not strictly positive, the geometry is returned unchanged.
     * @return the simplified geometry, of the same type as the given geometry.
     */
    public static Geometry simplify(final Geometry geometry, final double tolerance) {
        if (!(tolerance > 0)) {
            return geometry;
        }
        final double tolerance2 = tolerance * tolerance;
        return DouglasPeucker.simplify(geometry, (coordinates, dimension, first, last, keep) -> {
            keep[first] = true;
            keep[last]  = true;
            int previous = first;
            for (int i = first + 1; i < last; i++) {
                if (distanceSquared(coordinates, dimension, previous, i) >= tolerance2) {
                    keep[i] = true;
                    previous = i;
                }
            }
        });
    }

    /**
     * Returns the square of the distance between the points at the given indices.
     */
    private static double distanceSquared(final double[] coordinates, final int dimension, final int a, final int b) {
        double sum = 0;
        for (int k = 0; k < dimension; k++) {
            final double d = coordinates[b * dimension + k] - coordinates[a * dimension + k];
            sum += d * d;
        }
        return sum;
    }
}
