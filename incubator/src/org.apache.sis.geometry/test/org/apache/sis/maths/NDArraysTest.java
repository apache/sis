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

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.opengis.util.FactoryException;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public class NDArraysTest {

    /**
     * Test integer type packing.
     */
    @Test
    public void testPackIntegerDataType() {

        final int[] datas = new int[]{0,1,2,3};
        Array array = NDArrays.of(2, datas);

        //test ubyte packing
        Array packed = NDArrays.packIntegerDataType(array);
        assertEquals(DataType.UBYTE, packed.getDataType());
        assertArrayEquals(datas, packed.toArrayInt());

        //test byte packing
        datas[1] = -2;
        packed = NDArrays.packIntegerDataType(array);
        assertEquals(DataType.BYTE, packed.getDataType());
        assertArrayEquals(datas, packed.toArrayInt());

        //test short packing
        datas[1] = -1000;
        packed = NDArrays.packIntegerDataType(array);
        assertEquals(DataType.SHORT, packed.getDataType());
        assertArrayEquals(datas, packed.toArrayInt());

        //test ushort packing
        datas[1] = 10000;
        packed = NDArrays.packIntegerDataType(array);
        assertEquals(DataType.USHORT, packed.getDataType());
        assertArrayEquals(datas, packed.toArrayInt());

        //test uint packaging
        datas[1] = 65535 + 20;
        packed = NDArrays.packIntegerDataType(array);
        assertEquals(DataType.UINT, packed.getDataType());
        assertArrayEquals(datas, packed.toArrayInt());

        //test no change
        datas[1] = - (65535 + 20);
        packed = NDArrays.packIntegerDataType(array);
        assertEquals(DataType.INT, packed.getDataType());
        assertArrayEquals(datas, packed.toArrayInt());
    }

    /**
     * Test array grouping.
     */
    @Test
    public void testGroup() throws FactoryException {

        final Array array1 = NDArrays.of(1, new double[]{ 0, 1, 2, 3});
        final Array array2 = NDArrays.of(2, new double[]{10,11,12,13,14,15,16,17});
        final Array array3 = NDArrays.of(1, new double[]{20,21,22,23});

        final Array group = NDArrays.group(array1, array2, array3);
        assertEquals(null, group.getCoordinateReferenceSystem());
        assertEquals(4, group.getSampleSystem().getSize());
        assertEquals(4, group.getLength());

        assertArrayEquals(new double[]{
            0,10,11,20,
            1,12,13,21,
            2,14,15,22,
            3,16,17,23
            },
            group.toArrayDouble(), 0.0);
    }

    /**
     * Tests the grouping of arrays of one tuple each.
     */
    @Test
    public void testGroupSingleTuple() throws FactoryException {
        final Array group = NDArrays.group(NDArrays.of(1, 5.0), NDArrays.of(2, 6.0, 7.0));
        assertEquals(1, group.getLength());
        assertEquals(3, group.getSampleSystem().getSize());
        assertArrayEquals(new double[] {5, 6, 7}, group.toArrayDouble());
    }

    /**
     * Test array group size different
     */
    @Test
    public void testGroupWrongSize() throws FactoryException {
        final Array array1 = NDArrays.of(1, new double[]{ 0, 1, 2, 3});
        final Array array2 = NDArrays.of(2, new double[]{10,11,12,13,14,15});

        assertThrows(IllegalArgumentException.class, ()->{
            final Array group = NDArrays.group(array1, array2);
        });
    }

    /**
     * Test stream over a TupleArray
     */
    @Test
    public void testStream() {

        final double[] arr = new double[100];
        for(int i=0;i<100;i++) {
            arr[i] = i;
        }
        final Array array = NDArrays.of(SampleSystem.ofSize(1), arr);

        final Set<Vector<?>> distinct = Collections.synchronizedSet(new HashSet<>());
        Stream<Vector<?>> stream = array.stream(true);
        stream.forEach((Vector t) -> {
            distinct.add(new Vector1D.Double(t));
        });

        assertEquals(100, distinct.size());
    }

    /**
     * Two clusters of four tuples, around (0.5 0.5) and (10.5 0.5).
     */
    private static Array twoClusters() {
        return NDArrays.of(2, 0.0, 0,  10, 0,  1, 0,  11, 0,  0, 1,  10, 1,  1, 1,  11, 1);
    }

    /**
     * Tests {@link NDArrays#medianCut(Array, int)}: the group with the largest span is split at the median of that span.
     */
    @Test
    public void testMedianCut() {
        final Array array = twoClusters();
        List<Array> groups = NDArrays.medianCut(array, 2);
        assertEquals(2, groups.size());
        assertArrayEquals(new double[] { 0,0,  0,1,  1,0,  1,1}, groups.get(0).toArrayDouble());
        assertArrayEquals(new double[] {10,0, 10,1, 11,0, 11,1}, groups.get(1).toArrayDouble());

        groups = NDArrays.medianCut(array, 3);
        assertEquals(3, groups.size());
        assertArrayEquals(new double[] { 0,0,  0,1}, groups.get(0).toArrayDouble());
        assertArrayEquals(new double[] {10,0, 10,1, 11,0, 11,1}, groups.get(1).toArrayDouble());
        assertArrayEquals(new double[] { 1,0,  1,1}, groups.get(2).toArrayDouble());
    }

    /**
     * Identical tuples stay in the same group, so there are fewer groups than requested.
     */
    @Test
    public void testMedianCutIdenticalTuples() {
        final Array array = NDArrays.of(2, 5.0, 5,  6, 5,  5, 5,  5, 5);
        final List<Array> groups = NDArrays.medianCut(array, 4);
        assertEquals(2, groups.size());
        assertArrayEquals(new double[] {5,5, 5,5, 5,5}, groups.get(0).toArrayDouble());
        assertArrayEquals(new double[] {6,5}, groups.get(1).toArrayDouble());
        assertTrue(NDArrays.medianCut(NDArrays.of(2, new double[0]), 4).isEmpty());
    }

    /**
     * Tests {@link NDArrays#kMeans(Array, int, int)}. The median cut gives the initial groups {0 1} and {2 3 100},
     * then the values 2 and 3 move to the cluster of the first mean.
     */
    @Test
    public void testKMeans() {
        final Array array = NDArrays.of(1, 0.0, 1, 2, 3, 100);
        assertArrayEquals(new double[] {0.5, 35},  NDArrays.kMeans(array, 2, 0).toArrayDouble());
        assertArrayEquals(new double[] {1.5, 100}, NDArrays.kMeans(array, 2, 10).toArrayDouble());
        assertArrayEquals(new double[] {0.5, 0.5,  10.5, 0.5}, NDArrays.kMeans(twoClusters(), 2, 10).toArrayDouble());
    }

    /**
     * Tests {@link Array#stream(boolean)} and {@link Array#toArray(long, long)} on an empty array.
     */
    @Test
    public void testStreamEmpty() {
        final Array array = NDArrays.of(3, new double[0]);
        assertEquals(0, array.stream(false).count());
        assertEquals(0, array.toArray().length);
        assertEquals(0, array.toArray(0, 0).length);
    }
}
