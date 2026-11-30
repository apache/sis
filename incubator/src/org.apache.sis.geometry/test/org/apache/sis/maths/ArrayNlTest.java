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
public class ArrayNlTest extends AbstractArrayTest {

    @Override
    protected int[] getSupportedDimensions() {
        return new int[]{1,2,3,4};
    }

    @Override
    protected Array create(int dim, int length) {
        return new ArrayFactoryJava.Long(SampleSystem.ofSize(dim), new long[length*dim]);
    }

    /**
     * Tests that values outside the 32 bits range are stored, through a vector, a cursor and another array.
     */
    @Test
    public void testSetLargeValues() {
        final Array array = create(1, 2);
        array.set(0, Vector.of(1099511627776.0));
        final Cursor cursor = array.cursor();
        cursor.moveTo(1);
        cursor.setSample(0, -1099511627776.0);
        assertArrayEquals(new long[] {1099511627776L, -1099511627776L}, array.toArrayLong());

        final Array copy = create(1, 3);
        copy.set(1, new ArrayFactoryJava.Long(SampleSystem.ofSize(1), new long[] {9007199254740993L, Long.MIN_VALUE}), 0, 2);
        assertArrayEquals(new long[] {0, 9007199254740993L, Long.MIN_VALUE}, copy.toArrayLong());
    }

    /**
     * Tests that {@link Array#toArrayLong()} keeps the values which a {@code double} cannot represent.
     */
    @Test
    public void testToArrayLongExact() {
        final Array array = new ArrayFactoryJava.Long(SampleSystem.ofSize(2),
                new long[] {9007199254740993L, -9007199254740993L, Long.MAX_VALUE, Long.MIN_VALUE});
        assertArrayEquals(new long[] {9007199254740993L, -9007199254740993L, Long.MAX_VALUE, Long.MIN_VALUE}, array.toArrayLong());
        assertArrayEquals(new long[] {Long.MAX_VALUE, Long.MIN_VALUE}, array.toArrayLong(1, 1));
    }

}
