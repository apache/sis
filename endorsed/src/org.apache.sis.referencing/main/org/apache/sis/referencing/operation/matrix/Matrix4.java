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
package org.apache.sis.referencing.operation.matrix;

import org.opengis.referencing.operation.Matrix;


/**
 * A matrix of fixed {@value #SIZE}×{@value #SIZE} size, often used in datum shifts.
 * The matrix members are:
 *
 * <blockquote><pre> ┌                 ┐
 * │ {@linkplain #m00} {@linkplain #m01} {@linkplain #m02} {@linkplain #m03} │
 * │ {@linkplain #m10} {@linkplain #m11} {@linkplain #m12} {@linkplain #m13} │
 * │ {@linkplain #m20} {@linkplain #m21} {@linkplain #m22} {@linkplain #m23} │
 * │ {@linkplain #m30} {@linkplain #m31} {@linkplain #m32} {@linkplain #m33} │
 * └                 ┘</pre></blockquote>
 *
 * @author  Martin Desruisseaux (IRD, Geomatys)
 * @version 1.8
 *
 * @see Matrix1
 * @see Matrix2
 * @see Matrix3
 *
 * @since SIS 0.4
 */
public class Matrix4 extends MatrixSIS {
    /**
     * Serial number for inter-operability with different versions.
     */
    private static final long serialVersionUID = 5685762518066856310L;

    /**
     * The matrix size, which is {@value}.
     */
    public static final int SIZE = 4;

    /** The first matrix element in the first row.   */ public double m00;
    /** The second matrix element in the first row.  */ public double m01;
    /** The third matrix element in the first row.   */ public double m02;
    /** The forth matrix element in the first row.   */ public double m03;
    /** The first matrix element in the second row.  */ public double m10;
    /** The second matrix element in the second row. */ public double m11;
    /** The third matrix element in the second row.  */ public double m12;
    /** The forth matrix element in the second row.  */ public double m13;
    /** The first matrix element in the third row.   */ public double m20;
    /** The second matrix element in the third row.  */ public double m21;
    /** The third matrix element in the third row.   */ public double m22;
    /** The forth matrix element in the third row.   */ public double m23;
    /** The first matrix element in the forth row.   */ public double m30;
    /** The second matrix element in the forth row.  */ public double m31;
    /** The third matrix element in the forth row.   */ public double m32;
    /** The forth matrix element in the forth row.   */ public double m33;

    /**
     * Creates a new identity matrix.
     */
    public Matrix4() {
        m00 = m11 = m22 = m33 = 1;
    }

    /**
     * Creates a new matrix for an affine transform initialized to the specified values.
     * The last row is omitted in constructor arguments and implicitly set to [0 0 0 1].
     *
     * @param m00  the first matrix element in the first row.
     * @param m01  the second matrix element in the first row.
     * @param m02  the third matrix element in the first row.
     * @param m03  the forth matrix element in the first row.
     * @param m10  the first matrix element in the second row.
     * @param m11  the second matrix element in the second row.
     * @param m12  the third matrix element in the second row.
     * @param m13  the forth matrix element in the second row.
     * @param m20  the first matrix element in the third row.
     * @param m21  the second matrix element in the third row.
     * @param m22  the third matrix element in the third row.
     * @param m23  the forth matrix element in the third row.
     * @since SIS 1.8
     */
    public Matrix4(final double m00, final double m01, final double m02, final double m03,
                   final double m10, final double m11, final double m12, final double m13,
                   final double m20, final double m21, final double m22, final double m23)
    {
        this.m00 = m00;    this.m01 = m01;    this.m02 = m02;    this.m03 = m03;
        this.m10 = m10;    this.m11 = m11;    this.m12 = m12;    this.m13 = m13;
        this.m20 = m20;    this.m21 = m21;    this.m22 = m22;    this.m23 = m23;
        m33 = 1;
    }

    /**
     * Creates a new matrix initialized to the specified values.
     *
     * @param m00  the first matrix element in the first row.
     * @param m01  the second matrix element in the first row.
     * @param m02  the third matrix element in the first row.
     * @param m03  the forth matrix element in the first row.
     * @param m10  the first matrix element in the second row.
     * @param m11  the second matrix element in the second row.
     * @param m12  the third matrix element in the second row.
     * @param m13  the forth matrix element in the second row.
     * @param m20  the first matrix element in the third row.
     * @param m21  the second matrix element in the third row.
     * @param m22  the third matrix element in the third row.
     * @param m23  the forth matrix element in the third row.
     * @param m30  the first matrix element in the forth row.
     * @param m31  the second matrix element in the forth row.
     * @param m32  the third matrix element in the forth row.
     * @param m33  the forth matrix element in the forth row.
     */
    public Matrix4(final double m00, final double m01, final double m02, final double m03,
                   final double m10, final double m11, final double m12, final double m13,
                   final double m20, final double m21, final double m22, final double m23,
                   final double m30, final double m31, final double m32, final double m33)
    {
        this.m00 = m00;    this.m01 = m01;    this.m02 = m02;    this.m03 = m03;
        this.m10 = m10;    this.m11 = m11;    this.m12 = m12;    this.m13 = m13;
        this.m20 = m20;    this.m21 = m21;    this.m22 = m22;    this.m23 = m23;
        this.m30 = m30;    this.m31 = m31;    this.m32 = m32;    this.m33 = m33;
    }

    /**
     * Creates a new matrix initialized to the specified values.
     * The length of the given array must be 12 (affine transform case) or 16 (general case)
     * and the values must be in the same order as the arguments of above two constructors.
     *
     * @param  elements  elements of the matrix, or {@code null} for all zeros. Column indices vary fastest.
     * @throws IllegalArgumentException if the given array does not have the expected length.
     *
     * @see #setElements(double[])
     * @see Matrices#create(int, int, double[])
     */
    public Matrix4(final double[] elements) {
        if (elements != null) {
            if (elements.length == SIZE * (SIZE-1)) {
                setAffineElements(elements);
                m33 = 1;
            } else {
                setElements(elements);
            }
        }
    }

    /**
     * Creates a new matrix initialized to the same value as the specified one.
     * The specified matrix size must be {@value #SIZE}×{@value #SIZE}.
     * This is not verified by this constructor, since it shall be verified by {@link Matrices}.
     *
     * @param  matrix  the matrix to copy.
     * @throws IllegalArgumentException if the given matrix is not of the expected size.
     */
    Matrix4(final Matrix matrix) throws IllegalArgumentException {
        for (int j=0; j<SIZE; j++) {
            for (int i=0; i<SIZE; i++) {
                setElement(j,i, matrix.getElement(j,i));
            }
        }
    }

    /**
     * Casts or copies the given matrix to a {@code Matrix4} implementation. If the given {@code matrix}
     * is already an instance of {@code Matrix4}, then it is returned unchanged. Otherwise this method
     * verifies the matrix size, then copies all elements in a new {@code Matrix4} object.
     *
     * @param  matrix  the matrix to cast or copy, or {@code null}.
     * @return the matrix argument if it can be safely cast (including {@code null} argument),
     *         or a copy of the given matrix otherwise.
     * @throws MismatchedMatrixSizeException if the size of the given matrix is not {@value #SIZE}×{@value #SIZE}.
     */
    public static Matrix4 castOrCopy(final Matrix matrix) throws MismatchedMatrixSizeException {
        if (matrix == null || matrix instanceof Matrix4) {
            return (Matrix4) matrix;
        }
        ensureSizeMatch(SIZE, SIZE, matrix);
        return new Matrix4(matrix);
    }

    /*
     * The 'final' modifier in following method declarations is redundant with the 'final' modifier
     * in this class declaration, but we keep them as a reminder of which methods should stay final
     * if this class was modified to a non-final class. Some methods should stay final because:
     *
     *  - returning a different value would make no-sense for this class (e.g. 'getNumRow()');
     *  - they are invoked by a constructor or by another method expecting this exact semantic.
     */

    /**
     * Returns the number of rows in this matrix, which is always {@value #SIZE} in this implementation.
     *
     * @return always {@value #SIZE}.
     */
    @Override
    public final int getNumRow() {
        return SIZE;
    }

    /**
     * Returns the number of columns in this matrix, which is always {@value #SIZE} in this implementation.
     *
     * @return always {@value #SIZE}.
     */
    @Override
    public final int getNumCol() {
        return SIZE;
    }

    /**
     * Retrieves the value at the specified row and column of this matrix.
     * This method can be invoked when the matrix size or type is unknown.
     * If the matrix is known to be an instance of {@code Matrix4},
     * then the {@link #m00} … {@link #m33} fields can be read directly for efficiency.
     *
     * @param  row     the row index, from 0 inclusive to {@value #SIZE} exclusive.
     * @param  column  the column index, from 0 inclusive to {@value #SIZE} exclusive.
     * @return the current value at the given row and column.
     */
    @Override
    public final double getElement(final int row, final int column) {
        if (row >= 0 && row < SIZE && column >= 0 && column < SIZE) {
            switch (row*SIZE + column) {
                case  0: return m00;
                case  1: return m01;
                case  2: return m02;
                case  3: return m03;
                case  4: return m10;
                case  5: return m11;
                case  6: return m12;
                case  7: return m13;
                case  8: return m20;
                case  9: return m21;
                case 10: return m22;
                case 11: return m23;
                case 12: return m30;
                case 13: return m31;
                case 14: return m32;
                case 15: return m33;
            }
        }
        throw indexOutOfBounds(row, column);
    }

    /**
     * Modifies the value at the specified row and column of this matrix.
     * This method can be invoked when the matrix size or type is unknown.
     * If the matrix is known to be an instance of {@code Matrix4},
     * then the {@link #m00} … {@link #m33} fields can be set directly for efficiency.
     *
     * @param  row     the row index, from 0 inclusive to {@value #SIZE} exclusive.
     * @param  column  the column index, from 0 inclusive to {@value #SIZE} exclusive.
     * @param  value   the new value to set at the given row and column.
     */
    @Override
    public final void setElement(final int row, final int column, final double value) {
        if (row >= 0 && row < SIZE && column >= 0 && column < SIZE) {
            switch (row*SIZE + column) {
                case  0: m00 = value; return;
                case  1: m01 = value; return;
                case  2: m02 = value; return;
                case  3: m03 = value; return;
                case  4: m10 = value; return;
                case  5: m11 = value; return;
                case  6: m12 = value; return;
                case  7: m13 = value; return;
                case  8: m20 = value; return;
                case  9: m21 = value; return;
                case 10: m22 = value; return;
                case 11: m23 = value; return;
                case 12: m30 = value; return;
                case 13: m31 = value; return;
                case 14: m32 = value; return;
                case 15: m33 = value; return;
            }
        }
        throw indexOutOfBounds(row, column);
    }

    /**
     * Returns all matrix elements in a flat, row-major (column indices vary fastest) array.
     * The array length is 16.
     *
     * @return {@inheritDoc}
     */
    @Override
    public final double[] getElements() {
        return new double[] {
            m00, m01, m02, m03,
            m10, m11, m12, m13,
            m20, m21, m22, m23,
            m30, m31, m32, m33
        };
    }

    /**
     * Sets the elements of an affine transform. The last row is unchanged.
     * It is caller's responsibility to set the values in the last row.
     */
    private void setAffineElements(final double[] elements) {
        m00 = elements[0];    m01 = elements[ 1];    m02 = elements[ 2];    m03 = elements[ 3];
        m10 = elements[4];    m11 = elements[ 5];    m12 = elements[ 6];    m13 = elements[ 7];
        m20 = elements[8];    m21 = elements[ 9];    m22 = elements[10];    m23 = elements[11];
    }

    /**
     * Sets all matrix elements from a flat, row-major (column indices vary fastest) array.
     * The array length shall be 16.
     */
    @Override
    public final void setElements(final double[] elements) {
        ensureLengthMatch(SIZE*SIZE, elements);
        setAffineElements(elements);
        m30 = elements[12];
        m31 = elements[13];
        m32 = elements[14];
        m33 = elements[15];
    }

    /**
     * {@inheritDoc}
     *
     * @return {@inheritDoc}
     */
    @Override
    public final boolean isAffine() {
        return m30 == 0 && m31 == 0 && m32 == 0 && m33 == 1;
    }

    /**
     * {@inheritDoc}
     *
     * @return {@inheritDoc}
     */
    @Override
    public final boolean isIdentity() {
        return m00 == 1 && m01 == 0 && m02 == 0 && m03 == 0 &&
               m10 == 0 && m11 == 1 && m12 == 0 && m13 == 0 &&
               m20 == 0 && m21 == 0 && m22 == 1 && m23 == 0 &&
               isAffine();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void transpose() {
        double swap;
        swap = m01; m01 = m10; m10 = swap;
        swap = m02; m02 = m20; m20 = swap;
        swap = m03; m03 = m30; m30 = swap;
        swap = m12; m12 = m21; m21 = swap;
        swap = m13; m13 = m31; m31 = swap;
        swap = m23; m23 = m32; m32 = swap;
    }

    /**
     * {@inheritDoc}
     *
     * @since SIS 1.5
     */
    @Override
    public double[] multiply(final double[] vector) {
        ensureLengthMatch(4, vector);
        final double x = vector[0];
        final double y = vector[1];
        final double z = vector[2];
        final double w = vector[3];
        return new double[] {
            m00 * x + m01 * y + m02 * z + m03 * w,
            m10 * x + m11 * y + m12 * z + m13 * w,
            m20 * x + m21 * y + m22 * z + m23 * w,
            m30 * x + m31 * y + m32 * z + m33 * w
        };
    }

    /**
     * Returns the inverse of this matrix.
     * This implementation overrides the default method for performance reasons,
     * but at the cost of some rounding errors.
     *
     * @return the inverse of this matrix.
     * @throws NoninvertibleMatrixException if this matrix is not invertible.
     *
     * @since SIS 1.8
     */
    @Override
    public MatrixSIS inverse() throws NoninvertibleMatrixException {
        if (isAffine()) {
            final double c00 = m11*m22 - m12*m21;
            final double c10 = m12*m20 - m10*m22;
            final double c20 = m10*m21 - m11*m20;
            final double det = m00*c00 + m01*c10 + m02*c20;
            if (det != 0 && Double.isFinite(det) && Double.isFinite(m03) && Double.isFinite(m13) && Double.isFinite(m23)) {
                final double c01 = m02*m21 - m01*m22;
                final double c02 = m01*m12 - m02*m11;
                final double c11 = m00*m22 - m02*m20;
                final double c12 = m02*m10 - m00*m12;
                final double c21 = m01*m20 - m00*m21;
                final double c22 = m00*m11 - m01*m10;
                return new Matrix4(
                        c00 / det, c01 / det, c02 / det, -(c00*m03 + c01*m13 + c02*m23) / det,
                        c10 / det, c11 / det, c12 / det, -(c10*m03 + c11*m13 + c12*m23) / det,
                        c20 / det, c21 / det, c22 / det, -(c20*m03 + c21*m13 + c22*m23) / det);
            }
        } else {
            // 2×2 sub-determinants of the two upper rows.
            final double s0 = m00*m11 - m10*m01;
            final double s1 = m00*m12 - m10*m02;
            final double s2 = m00*m13 - m10*m03;
            final double s3 = m01*m12 - m11*m02;
            final double s4 = m01*m13 - m11*m03;
            final double s5 = m02*m13 - m12*m03;
            // 2×2 sub-determinants of the two lower rows.
            final double c0 = m20*m31 - m30*m21;
            final double c1 = m20*m32 - m30*m22;
            final double c2 = m20*m33 - m30*m23;
            final double c3 = m21*m32 - m31*m22;
            final double c4 = m21*m33 - m31*m23;
            final double c5 = m22*m33 - m32*m23;
            final double det = s0*c5 - s1*c4 + s2*c3 + s3*c2 - s4*c1 + s5*c0;
            if (det != 0 && Double.isFinite(det)) {
                return new Matrix4(
                        ( m11*c5 - m12*c4 + m13*c3) / det,
                        (-m01*c5 + m02*c4 - m03*c3) / det,
                        ( m31*s5 - m32*s4 + m33*s3) / det,
                        (-m21*s5 + m22*s4 - m23*s3) / det,

                        (-m10*c5 + m12*c2 - m13*c1) / det,
                        ( m00*c5 - m02*c2 + m03*c1) / det,
                        (-m30*s5 + m32*s2 - m33*s1) / det,
                        ( m20*s5 - m22*s2 + m23*s1) / det,

                        ( m10*c4 - m11*c2 + m13*c0) / det,
                        (-m00*c4 + m01*c2 - m03*c0) / det,
                        ( m30*s4 - m31*s2 + m33*s0) / det,
                        (-m20*s4 + m21*s2 - m23*s0) / det,

                        (-m10*c3 + m11*c1 - m12*c0) / det,
                        ( m00*c3 - m01*c1 + m02*c0) / det,
                        (-m30*s3 + m31*s1 - m32*s0) / det,
                        ( m20*s3 - m21*s1 + m22*s0) / det);
            }
        }
        return super.inverse();     // Generic algorithm, which handles NaN in a special way.
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Matrix4 clone() {
        return (Matrix4) super.clone();
    }
}
