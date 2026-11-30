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
package org.apache.sis.maths;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link AffineND}, the affine of more than 4 dimensions.
 *
 * @author Johann Sorel (Geomatys)
 */
public class AffineNDTest {

    /**
     * A new affine is the identity.
     */
    @Test
    public void testIdentity() {
        final AffineND affine = new AffineND(5);
        assertTrue(affine.isIdentity());
        assertArrayEquals(new double[] {1, 2, 3, 4, 5}, affine.transform(Vector.of(1, 2, 3, 4, 5)).toArrayDouble());
    }

    /**
     * Tests the transform of a position with a scale and a translation.
     */
    @Test
    public void testTransform() {
        final AffineND affine = new AffineND(5).set(0, 0, 2).set(4, 5, 10);
        assertArrayEquals(new double[] {2, 2, 3, 4, 15}, affine.transform(Vector.of(1, 2, 3, 4, 5)).toArrayDouble());
        assertArrayEquals(new float[] {2, 2, 3, 4, 15}, affine.transform(new float[] {1, 2, 3, 4, 5}, null));
    }

    /**
     * The matrix of an affine of dimension 5 is a square matrix of size 6 ending with the row (0 0 0 0 0 1).
     */
    @Test
    public void testToMatrix() {
        final Matrix<?> matrix = new AffineND(5).set(4, 5, 10).toMatrix();
        assertEquals(6, matrix.getNumRow());
        assertEquals(6, matrix.getNumCol());
        assertEquals(10, matrix.get(4, 5));
        assertArrayEquals(new double[] {0, 0, 0, 0, 0, 1}, matrix.getRow(5));
    }
}
