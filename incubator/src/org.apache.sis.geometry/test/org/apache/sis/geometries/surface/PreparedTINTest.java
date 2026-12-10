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
package org.apache.sis.geometries.surface;

import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.TransformException;
import org.opengis.util.FactoryException;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.CommonCRS;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.apache.sis.geometries.GeometryTest;


/**
 * Tests {@link PreparedTIN}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class PreparedTINTest extends GeometryTest {
    /**
     * A three-dimensional coordinate reference system used by the tests.
     */
    private static final CoordinateReferenceSystem CRS3D;
    static {
        try {
            CRS3D = CRS.compound(CommonCRS.WGS84.normalizedGeographic(), CommonCRS.Vertical.ELLIPSOIDAL.crs());
        } catch (FactoryException ex) {
            throw new RuntimeException(ex.getMessage(), ex);
        }
    }

    @Test
    @Disabled("Not implemented yet.")
    public void testGetPatches() {
    }

    @Test
    @Disabled("Not implemented yet.")
    public void testCreate_Collection() {
    }

    @Test
    @Disabled("Not implemented yet.")
    public void testCreate_TINArray() {
    }

    @Test
    @Disabled("Not implemented yet.")
    public void testEvaluator() {
    }

    /**
     * Test single prepared tin.
     */
    @Test
    public void testSingle() throws TransformException {

        final MeshPrimitive.Triangles geometry = new MeshPrimitive.Triangles();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));
        geometry.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 2, 3, 1));

        final PreparedTIN tin = PreparedTIN.create(geometry);
        assertEquals(2, tin.getPatches(null).count());

        GeneralEnvelope env = new GeneralEnvelope(CommonCRS.WGS84.normalizedGeographic());
        env.setRange(0, 8.9, 10);
        env.setRange(1, 8, 9);
        assertEquals(1, tin.getPatches(env).count());
        env.setRange(0, 0, 1);
        env.setRange(1, 1, 2);
        assertEquals(1, tin.getPatches(env).count());
        env.setRange(0, 5, 5);
        env.setRange(1, 6, 6);
        assertEquals(2, tin.getPatches(env).count());
        env.setRange(0, 20, 21);
        assertEquals(0, tin.getPatches(env).count());
    }

    /**
     * A multi prepared TIN is empty only if all its TINs are empty.
     */
    @Test
    public void testMultiEmpty() {
        final MeshPrimitive.Triangles empty = new MeshPrimitive.Triangles();
        empty.setPositions(NDArrays.of(CRS3D, new double[0]));
        final MeshPrimitive.Triangles geometry = new MeshPrimitive.Triangles();
        geometry.setPositions(NDArrays.of(CRS3D, 0,1,2, 3,4,5, 6,7,8));
        assertTrue (PreparedTIN.create(empty, empty).isEmpty());
        assertFalse(PreparedTIN.create(empty, geometry).isEmpty());
    }

    /**
     * Test multi prepared tin.
     */
    @Test
    public void testMulti() throws TransformException {

        final MeshPrimitive.Triangles geometry = new MeshPrimitive.Triangles();
        geometry.setPositions(NDArrays.of(CRS3D,
                0,1,2,
                3,4,5,
                6,7,8,
                9,10,11));
        geometry.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 2, 3, 1));

        final PreparedTIN tin = PreparedTIN.create(geometry, geometry);
        assertEquals(4, tin.getPatches(null).count());

        GeneralEnvelope env = new GeneralEnvelope(CommonCRS.WGS84.normalizedGeographic());
        env.setRange(0, 8.9, 10);
        env.setRange(1, 8, 9);
        assertEquals(2, tin.getPatches(env).count());
        env.setRange(0, 5, 5);
        env.setRange(1, 6, 6);
        assertEquals(4, tin.getPatches(env).count());

        assertFalse(tin.isEmpty());
        assertEquals(4, tin.getNumPatches());
        assertEquals("TRIANGLE Z ((0 1 2, 3 4 5, 6 7 8, 0 1 2))", tin.getPatchN(0).asText());
        assertEquals("TRIANGLE Z ((6 7 8, 9 10 11, 3 4 5, 6 7 8))", tin.getPatchN(1).asText());
        assertEquals("TRIANGLE Z ((0 1 2, 3 4 5, 6 7 8, 0 1 2))", tin.getPatchN(2).asText());
        assertEquals("TRIANGLE Z ((6 7 8, 9 10 11, 3 4 5, 6 7 8))", tin.getPatchN(3).asText());
    }
}
