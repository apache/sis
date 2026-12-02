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
package org.apache.sis.geometries;

import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.curve.Circle;
import org.apache.sis.geometries.surface.CurvePolygon;
import org.apache.sis.geometries.surface.Polygon;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import org.junit.jupiter.api.Test;


/**
 * Tests the shape creation methods of {@link GeometryFactory}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class GeometryFactoryTest extends GeometryTest {

    /**
     * Tolerance on the areas computed on a linear approximation of the curves.
     */
    private static final double CURVE_TOLERANCE = 1E-3;

    private static final GeometryFactory F = GeometryFactory.DEFAULT;

    private static final CoordinateReferenceSystem CRS2 = Geometries.getUndefinedCRS(2);

    private static void assertEnvelope(final Envelope envelope, final double... bounds) {
        assertArrayEquals(new double[] {bounds[0], bounds[1]}, envelope.getLowerCorner().getCoordinates(), CURVE_TOLERANCE);
        assertArrayEquals(new double[] {bounds[2], bounds[3]}, envelope.getUpperCorner().getCoordinates(), CURVE_TOLERANCE);
    }

    /**
     * Data points created with a sample system are in the coordinate reference system of that sample system.
     */
    @Test
    public void testCreateDataPoints() {
        final DataPoints points = F.createDataPoints(SampleSystem.of(CRS2), 1, 2,  3, 4);
        assertSame(CRS2, points.getCoordinateReferenceSystem());
        assertEquals(2, points.size());
        assertArrayEquals(new double[] {1, 2, 3, 4}, points.getAttributeArray(DataPointsType.ATT_POSITION).toArrayDouble());
    }

    /**
     * The quadrilateral turns counterclockwise from the first half axis toward the second one.
     */
    @Test
    public void testCreateQuad() {
        final Polygon quad = F.createQuad(Geometries.getUndefinedCRS(3), Vector.of(1, 2, 3), Vector.of(1, 0, 0), Vector.of(0, 0, 2));
        assertArrayEquals(new double[] {0,2,1,  2,2,1,  2,2,5,  0,2,5,  0,2,1},
                quad.getExteriorRing().getDataPoints().getAttributeArray(DataPointsType.ATT_POSITION).toArrayDouble(), TOLERANCE);
    }

    /**
     * A disk of radius 2 centered on (1 1) is bounded by a circle.
     */
    @Test
    public void testCreateDisk() {
        final CurvePolygon disk = F.createDisk(CRS2, Vector.of(1, 1), 2, Vector.of(1, 0), Vector.of(0, 1));
        assertInstanceOf(Circle.class, disk.getExteriorRing());
        assertEquals(4 * Math.PI, disk.getArea().getValue().doubleValue(), CURVE_TOLERANCE);
        assertEnvelope(disk.getEnvelope(), -1, -1, 3, 3);
    }
}
