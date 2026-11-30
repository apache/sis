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

import java.util.Comparator;
import java.util.stream.IntStream;


/**
 *
 * @author Johann Sorel (Geomatys)
 * @todo Remove this class when all elements are merged in MatrixSIS
 */
public interface Matrix<T extends Matrix<T>> extends ReadOnly.Matrix<T>, org.opengis.referencing.operation.Matrix {

    @Override
    int getNumRow();

    @Override
    int getNumCol();

    @Override
    default boolean isIdentity() {
        return org.opengis.referencing.operation.Matrix.super.isIdentity();
    }

    @Override
    default boolean isSquare() {
        return getNumRow() == getNumCol();
    }

    @Override
    default double getElement(int row, int col) {
        return get(row,col);
    }

    @Override
    default void setElement(int row, int col, double value) {
        set(row, col, value);
    }

    T set(int row, int col, double value);

    T set(ReadOnly.Matrix<?> toCopy);

    T setFromGeoapi(org.opengis.referencing.operation.Matrix matrix);

    /**
     * set to ad square matrix of size dimensions+1
     * The last matrix line will be [0,...,1]
     *
     * @return this matrix
     */
    T setFromAffine(ReadOnly.Affine<?> affine);

    T set(double[] values, boolean rowOrder);

    T set(double[][] values, boolean rowOrder);

    T setRow(int row, double[] values);

    T setCol(int col, double[] values);

    /**
     * Set a submatrix.
     *
     * @param i0 Initial row index
     * @param i1 Final row index
     * @param j0 Initial column index
     * @param j1 Final column index
     * @param X A(i0:i1,j0:j1)
     * @exception ArrayIndexOutOfBoundsException Submatrix indices
     */
    T setRange(int i0, int i1, int j0, int j1, ReadOnly.Matrix<?> X);

    /**
     * Set a submatrix.
     *
     * @param r Array of row indices.
     * @param c Array of column indices.
     * @param X A(r(:),c(:))
     * @exception ArrayIndexOutOfBoundsException Submatrix indices
     */
    T setRange(int[] r, int[] c, ReadOnly.Matrix<?> X);

    /**
     * Set a submatrix.
     *
     * @param r Array of row indices.
     * @param j0 Initial column index
     * @param j1 Final column index
     * @param X A(r(:),j0:j1)
     * @exception ArrayIndexOutOfBoundsException Submatrix indices
     */
    T setRange(int[] r, int j0, int j1, ReadOnly.Matrix<?> X);

    /**
     * Set a submatrix.
     *
     * @param i0 Initial row index
     * @param i1 Final row index
     * @param c Array of column indices.
     * @param X A(i0:i1,c(:))
     * @exception ArrayIndexOutOfBoundsException Submatrix indices
     */
    T setRange(int i0, int i1, int[] c, ReadOnly.Matrix<?> X);

    /**
     * Set Matrix value to identity matrix.
     * @return this matrix
     */
    T setToIdentity();

    /**
     * invert matrix
     */
    T invert();

    T add(ReadOnly.Matrix<?> other);

    T subtract(ReadOnly.Matrix<?> other);

    T scale(double[] tuple);

    T scale(double scale);

    T multiply(ReadOnly.Matrix<?> other);

    T transpose();

    /**
     * replace valeus close to 0 with zero, removing -0 if present
     *
     * @param epsilon tolerance
     * @return this matrix
     */
    T roundZeros(double epsilon);

    T copy();

    @Override
    default org.opengis.referencing.operation.Matrix clone() {
        return copy();
    }

    /**
     * Eigenvalues and eigenvectors of a symmetric matrix.
     *
     * @param values   the eigenvalues, in increasing order.
     * @param vectors  the unit eigenvector of each eigenvalue, in the same order.
     *
     * @see #symmetricEigen()
     */
    record Eigen(double[] values, Vector<?>[] vectors) {
    }

    /**
     * Computes the eigenvalues and eigenvectors of this matrix, which shall be symmetric.
     * For example, the eigenvector of the smallest eigenvalue of a covariance matrix
     * is the normal of the plane best fitting the positions.
     *
     * <ul>
     *   <li>Computed with the cyclic Jacobi algorithm, which is accurate for symmetric matrices.</li>
     *   <li>Only symmetric matrices are supported: the result is meaningless for other matrices.</li>
     * </ul>
     *
     * @return the eigenvalues in increasing order and their eigenvectors.
     * @throws IllegalStateException if this matrix is not square.
     *
     * @see "https://en.wikipedia.org/wiki/Jacobi_eigenvalue_algorithm"
     */
    default Eigen symmetricEigen() {
        if (!isSquare()) {
            throw new IllegalStateException("The eigenvalues are computed on square matrices only.");
        }
        final int n = getNumRow();
        final double[][] a = toArray2Double(ROW_ORDER);
        final double[][] v = new double[n][n];
        double norm = 0;
        for (int i = 0; i < n; i++) {
            v[i][i] = 1;
            for (int j = 0; j < n; j++) {
                norm += a[i][j] * a[i][j];
            }
        }
        final double threshold = norm * Math.ulp(1.0) * Math.ulp(1.0);
        for (int sweep = 0; sweep < 50; sweep++) {
            double off = 0;
            for (int p = 0; p < n; p++) {
                for (int q = p + 1; q < n; q++) {
                    off += a[p][q] * a[p][q];
                }
            }
            if (off <= threshold) {
                break;
            }
            for (int p = 0; p < n; p++) {
                for (int q = p + 1; q < n; q++) {
                    if (a[p][q] == 0) {
                        continue;
                    }
                    // Rotation in the (p,q) plane cancelling a[p][q].
                    final double theta = (a[q][q] - a[p][p]) / (2 * a[p][q]);
                    final double t = (theta == 0) ? 1 : Math.signum(theta) / (Math.abs(theta) + Math.sqrt(theta * theta + 1));
                    final double c = 1 / Math.sqrt(t * t + 1);
                    final double s = t * c;
                    for (int k = 0; k < n; k++) {
                        final double kp = a[k][p], kq = a[k][q];
                        a[k][p] = c * kp - s * kq;
                        a[k][q] = s * kp + c * kq;
                    }
                    for (int k = 0; k < n; k++) {
                        final double pk = a[p][k], qk = a[q][k];
                        a[p][k] = c * pk - s * qk;
                        a[q][k] = s * pk + c * qk;
                    }
                    for (int k = 0; k < n; k++) {
                        final double kp = v[k][p], kq = v[k][q];
                        v[k][p] = c * kp - s * kq;
                        v[k][q] = s * kp + c * kq;
                    }
                }
            }
        }
        final int[] order = IntStream.range(0, n).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> a[i][i]))
                .mapToInt(Integer::intValue).toArray();
        final double[] values = new double[n];
        final Vector<?>[] vectors = new Vector<?>[n];
        for (int i = 0; i < n; i++) {
            final int column = order[i];
            values[i] = a[column][column];
            final double[] vector = new double[n];
            for (int k = 0; k < n; k++) {
                vector[k] = v[k][column];
            }
            vectors[i] = Vector.of(vector);
        }
        return new Eigen(values, vectors);
    }
}
