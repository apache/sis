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

import org.opengis.referencing.operation.TransformException;
import org.apache.sis.referencing.operation.matrix.Matrices;
import org.apache.sis.referencing.operation.matrix.MatrixSIS;
import org.apache.sis.referencing.operation.transform.MathTransforms;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public abstract class AbstractArrayTest {

    protected static final double TOLERANCE = 0.0000001;
    protected static final String UNVALID_INDEX_EXPECTED = "Accessing value our of tuple size must cause an IndexOutOfBoundsException";

    protected abstract int[] getSupportedDimensions();

    /**
     * Created tuple array must have all values at zero.
     */
    protected abstract Array create(int dim, int length);

    /**
     * Root test method, delegates to other methods.
     */
    @Test
    public void testArray() throws TransformException{

        final int[] supportedDimensions = getSupportedDimensions();

        for (int i = 0; i < supportedDimensions.length; i++) {
            final int dim = supportedDimensions[i];
            final Array array = create(dim, 5);
            assertEquals(dim, array.getDimension());
            assertEquals(5, array.getLength());
            testArray(array);
        }

    }

    /**
     * Test a single tuple array.
     */
    private void testArray(Array array) throws TransformException {
        testGetSet(array);
        testToArray(array);
        testToArrayWithRange(array);
        testCopy(array);
        testResize(array);
        testCursor(array);
        testTransform(array);
    }

    /**
     * Test array resizing.
     */
    private void testResize(Array array) {
        final long length = array.getLength();
        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0, dn = array.getDimension(); d < dn; d++) {
                values[d] = inc++;
            }
            Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);
        }

        final Array resized = array.resize(array.getLength() + 10);
        assertEquals(length + 10, resized.getLength());

        //test values are still here
        inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            Vector tuple = resized.get(i);
            for (int d = 0, dn = array.getDimension(); d < dn; d++) {
                assertEquals(inc++, tuple.get(d), TOLERANCE);
            }
        }
    }

    /**
     * Test array copy.
     */
    private void testCopy(Array array) {
        final long length = array.getLength();
        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0, dn = array.getDimension(); d < dn; d++) {
                values[d] = inc++;
            }
            Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);
        }

        final Array copy = array.copy();

        //test values are still here
        inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            Vector tuple = copy.get(i);
            for (int d = 0, dn = array.getDimension(); d < dn; d++) {
                assertEquals(inc++, tuple.get(d), TOLERANCE);
            }
        }

        assertEquals(array, copy);
        assertFalse(array == copy);
    }

    /**
     * Test tuple array to arrays.
     */
    private void testToArray(Array array) {
        final long length = array.getLength();
        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++;
            }
            Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);
        }

        {//to short array
            final short[] table = array.toArrayShort();
            inc = 0;
            for (long i = 0, n = length; i < n; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[(int)(i * dimension + d)], TOLERANCE);
                }
            }
        }

        {//to int array
            final int[] table = array.toArrayInt();
            inc = 0;
            for (long i = 0, n = length; i < n; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[(int)(i * dimension + d)], TOLERANCE);
                }
            }
        }

        {//to long array
            final long[] table = array.toArrayLong();
            inc = 0;
            for (long i = 0, n = length; i < n; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[(int)(i * dimension + d)]);
                }
            }
        }

        {//to float array
            final float[] table = array.toArrayFloat();
            inc = 0;
            for (long i = 0, n = length; i < n; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[(int)(i * dimension + d)], TOLERANCE);
                }
            }
        }

        {//to double array
            final double[] table = array.toArrayDouble();
            inc = 0;
            for (long i = 0, n = length; i < n; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[(int)(i * dimension + d)], TOLERANCE);
                }
            }
        }
    }

    /**
     * Test tuple array range to arrays.
     */
    private void testToArrayWithRange(Array array) {
        final long length = array.getLength();
        if (length < 3) return;

        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++;
            }
            Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);
        }

        int clip = 1;
        int rangeStart = clip;
        int rangeEnd = (int)(length - 2 * clip);
        int rangeLength = rangeEnd - rangeStart;
        {//to short array
            final short[] table = array.toArrayShort(rangeStart, rangeLength);
            inc = rangeStart*dimension;
            for (int i = 0; i < rangeLength; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[i * dimension + d], TOLERANCE);
                }
            }
        }

        {//to int array
            final int[] table = array.toArrayInt(rangeStart, rangeLength);
            inc = rangeStart*dimension;
            for (int i = 0; i < rangeLength; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[i * dimension + d], TOLERANCE);
                }
            }
        }

        {//to long array
            final long[] table = array.toArrayLong(rangeStart, rangeLength);
            inc = rangeStart*dimension;
            for (int i = 0; i < rangeLength; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[i * dimension + d]);
                }
            }
        }

        {//to float array
            final float[] table = array.toArrayFloat(rangeStart, rangeLength);
            inc = rangeStart*dimension;
            for (int i = 0; i < rangeLength; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[i * dimension + d], TOLERANCE);
                }
            }
        }

        {//to double array
            final double[] table = array.toArrayDouble(rangeStart, rangeLength);
            inc = rangeStart*dimension;
            for (int i = 0; i < rangeLength; i++) {
                for (int d = 0; d < dimension; d++) {
                    assertEquals(inc++, table[i * dimension + d], TOLERANCE);
                }
            }
        }
    }

    /**
     * Test array getter and setter methods.
     */
    private void testGetSet(Array array) {
        final long length = array.getLength();
        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++;
            }
            final Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);

            assertEquals(tuple, array.get(i));
            assertEquals(tuple, array.get(new long[] {i}));
        }
    }

    /**
     * Test array cursor.
     */
    private void testCursor(Array array) {
        final long length = array.getLength();
        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++;
            }
            Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);
        }

        final Cursor cursor = array.cursor();
        inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            assertTrue(cursor.next());

            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++;
            }
            final Vector tuple = Vectors.create(values, DataType.DOUBLE);

            assertEquals(tuple, cursor.getSamples());
        }
        assertFalse(cursor.next());

        //check error on wrong index
        try {
            cursor.moveTo(-1);
            fail(UNVALID_INDEX_EXPECTED);
        } catch (IndexOutOfBoundsException ex) {
            //ok
        }
        try {
            cursor.moveTo(length);
            fail(UNVALID_INDEX_EXPECTED);
        } catch (IndexOutOfBoundsException ex) {
            //ok
        }
    }

    /**
     * Test array transform.
     */
    private void testTransform(Array array) throws TransformException {
        final long length = array.getLength();
        final int dimension = array.getDimension();
        int inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++;
            }
            Vector tuple = Vectors.create(values, DataType.DOUBLE);
            array.set(i, tuple);
        }

        //add 2 to each sample
        final MatrixSIS matrix = Matrices.createIdentity(dimension +1);
        for (int d = 0; d < dimension; d++) {
            matrix.setElement(d, dimension, 2);
        }
        array.transform(MathTransforms.linear(matrix));

        inc = 0;
        for (long i = 0, n = length; i < n; i++) {
            final double[] values = new double[dimension];
            for (int d = 0; d < dimension; d++) {
                values[d] = inc++ + 2;
            }
            Vector tuple = Vectors.create(values, array.getDataType());
            assertEquals(tuple, array.get(i));
        }

    }
}
