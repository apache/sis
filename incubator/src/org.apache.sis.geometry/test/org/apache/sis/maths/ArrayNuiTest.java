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
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public class ArrayNuiTest extends AbstractArrayTest {

    @Override
    protected int[] getSupportedDimensions() {
        return new int[]{1,2,3,4};
    }

    @Override
    protected Array create(int dim, int length) {
        return new ArrayFactoryJava.UInt(SampleSystem.ofSize(dim), new int[length*dim]);
    }

    /**
     * Tests that values of 2<sup>31</sup> and more are stored, through a vector, a cursor and another array.
     */
    @Test
    public void testSetLargeValues() {
        final Array array = create(1, 2);
        array.set(0, Vector.of(4294967295.0));
        final Cursor cursor = array.cursor();
        cursor.moveTo(1);
        cursor.setSample(0, 2147483648.0);
        assertArrayEquals(new double[] {4294967295.0, 2147483648.0}, array.toArrayDouble());

        final Array copy = create(1, 2);
        copy.set(0, NDArrays.of(1, 2147483648.0, 4294967295.0), 0, 2);
        assertArrayEquals(new double[] {2147483648.0, 4294967295.0}, copy.toArrayDouble());
        assertEquals(array, array.retype(DataType.DOUBLE).retype(DataType.UINT));
    }

}
