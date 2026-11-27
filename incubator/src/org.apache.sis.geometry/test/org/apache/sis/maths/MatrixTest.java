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
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;


/**
 * Tests the default methods of {@link Matrix}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class MatrixTest {

    private static final double TOLERANCE = 1E-12;

    private static final double HALF_SQRT2 = Math.sqrt(0.5);

    /**
     * The eigenvalues of a diagonal matrix are its diagonal, and its eigenvectors the coordinate axes.
     */
    @Test
    public void testSymmetricEigenOfDiagonal() {
        final Matrix.Eigen eigen = new Matrix3D(3, 0, 0,  0, 1, 0,  0, 0, 2).symmetricEigen();
        assertArrayEquals(new double[] {1, 2, 3}, eigen.values(), TOLERANCE);
        assertArrayEquals(new double[] {0, 1, 0}, eigen.vectors()[0].toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {0, 0, 1}, eigen.vectors()[1].toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {1, 0, 0}, eigen.vectors()[2].toArrayDouble(), TOLERANCE);
    }

    /**
     * A symmetric matrix coupling the two first axes, whose eigenvectors are the diagonals of the (x,y) plane.
     */
    @Test
    public void testSymmetricEigen() {
        final Matrix.Eigen eigen = new Matrix3D(2, 1, 0,  1, 2, 0,  0, 0, 5).symmetricEigen();
        assertArrayEquals(new double[] {1, 3, 5}, eigen.values(), TOLERANCE);
        assertArrayEquals(new double[] {HALF_SQRT2, -HALF_SQRT2, 0}, eigen.vectors()[0].toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {HALF_SQRT2,  HALF_SQRT2, 0}, eigen.vectors()[1].toArrayDouble(), TOLERANCE);
        assertArrayEquals(new double[] {0, 0, 1}, eigen.vectors()[2].toArrayDouble(), TOLERANCE);
    }

    /**
     * A matrix of 5 × 5 made of two blocks: the 2 × 2 block of {@link #testSymmetricEigen()}
     * and a diagonal of 7, 6, 4.
     */
    @Test
    public void testSymmetricEigenND() {
        final MatrixND matrix = new MatrixND(new double[][] {
            {2, 1, 0, 0, 0},
            {1, 2, 0, 0, 0},
            {0, 0, 7, 0, 0},
            {0, 0, 0, 6, 0},
            {0, 0, 0, 0, 4}});
        assertArrayEquals(new double[] {1, 3, 4, 6, 7}, matrix.symmetricEigen().values(), TOLERANCE);
    }

    /**
     * Only square matrices have eigenvalues.
     */
    @Test
    public void testSymmetricEigenOfNonSquare() {
        assertThrows(IllegalStateException.class, () -> new MatrixND(2, 3).symmetricEigen());
    }
}
