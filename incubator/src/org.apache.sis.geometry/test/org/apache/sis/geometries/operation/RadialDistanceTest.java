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

import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.curve.LineString;
import org.apache.sis.geometries.curve.LinearRing;
import org.apache.sis.geometries.internal.shared.ArrayDataPoints;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.referencing.CommonCRS;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link RadialDistance}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class RadialDistanceTest {

    private static final double TOLERANCE = 1E-9;

    private static final CoordinateReferenceSystem CRS_2D = CommonCRS.WGS84.normalizedGeographic();

    private static ArrayDataPoints points(double... coords) {
        return new ArrayDataPoints(NDArrays.of(CRS_2D, coords));
    }

    private static double[] positions(Geometry geom) {
        return geom.getDataPoints().getAttributeArray(DataPointsType.ATT_POSITION).toArrayDouble();
    }

    /**
     * The points closer than the tolerance to the previous point kept are removed. The last point is always kept.
     */
    @Test
    public void testLineString() {
        final LineString line = GeometryFactory.DEFAULT.createLineString(points(0, 0,  0.5, 0,  1, 0,  1.2, 0,  3, 0,  3.1, 0,  5, 0));
        final Geometry result = RadialDistance.simplify(line, 1);
        assertInstanceOf(LineString.class, result);
        assertArrayEquals(new double[] {0, 0,  1, 0,  3, 0,  5, 0}, positions(result), TOLERANCE);
        assertArrayEquals(positions(result), positions(new GeometryProcessor().simplifyRadial(line, 1)), TOLERANCE);
    }

    /**
     * The geometry is returned unchanged when no point is removed or when the tolerance is not strictly positive.
     */
    @Test
    public void testUnchanged() {
        final LineString line = GeometryFactory.DEFAULT.createLineString(points(0, 0,  2, 0,  4, 0));
        assertSame(line, RadialDistance.simplify(line, 1));
        assertSame(line, RadialDistance.simplify(line, 0));
        assertSame(line, RadialDistance.simplify(line, Double.NaN));
    }

    /**
     * A ring smaller than the tolerance keeps the four points of a triangle.
     */
    @Test
    public void testRingCollapse() {
        final LinearRing ring = GeometryFactory.DEFAULT.createLinearRing(points(0, 0,  0.1, 0,  0.1, 0.1,  0, 0.1,  0, 0));
        final Geometry result = RadialDistance.simplify(ring, 5);
        assertInstanceOf(LinearRing.class, result);
        assertArrayEquals(new double[] {0, 0,  0.1, 0,  0.1, 0.1,  0, 0}, positions(result), TOLERANCE);
    }
}
