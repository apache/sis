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
package org.apache.sis.anari.introspection;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import org.apache.sis.anari.api.DataType;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link AnariParameter}.
 *
 * @author Johann Sorel
 */
public class AnariParameterTest {

    @Test
    public void testWrite() {
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment color = AnariParameter.write("0.5, 1 2", DataType.FLOAT32_VEC3, arena);
            assertEquals(0.5f, color.getAtIndex(ValueLayout.JAVA_FLOAT, 0));
            assertEquals(1f, color.getAtIndex(ValueLayout.JAVA_FLOAT, 1));
            assertEquals(2f, color.getAtIndex(ValueLayout.JAVA_FLOAT, 2));
            //largest unsigned value
            assertEquals(-1, AnariParameter.write("4294967295", DataType.UINT32, arena).get(ValueLayout.JAVA_INT, 0));
            assertEquals("blend", AnariParameter.write("blend", DataType.STRING, arena).getString(0));
            assertThrows(IllegalArgumentException.class, () -> AnariParameter.write("1 2", DataType.FLOAT32_VEC3, arena));
            assertThrows(IllegalArgumentException.class, () -> AnariParameter.write("red", DataType.FLOAT32, arena));
            assertThrows(IllegalArgumentException.class, () -> AnariParameter.write("yes", DataType.BOOL, arena));
            assertThrows(IllegalArgumentException.class, () -> AnariParameter.write("1", DataType.SAMPLER, arena));
        }
    }

    @Test
    public void testRead() {
        try (Arena arena = Arena.ofConfined()) {
            assertEquals("0.5 1.0 2.0", AnariParameter.read(arena.allocateFrom(ValueLayout.JAVA_FLOAT, 0.5f, 1, 2), DataType.FLOAT32_VEC3));
            assertEquals("4294967295", AnariParameter.read(arena.allocateFrom(ValueLayout.JAVA_INT, -1), DataType.UINT32));
            assertEquals("true", AnariParameter.read(arena.allocateFrom(ValueLayout.JAVA_INT, 1), DataType.BOOL));
            assertNull(AnariParameter.read(MemorySegment.NULL, DataType.FLOAT32));
        }
    }

    private static AnariParameter parameter(DataType type, String minimum, String maximum) {
        return new AnariParameter("p", type, "", null, minimum, maximum, List.of(), false);
    }

    /**
     * Values outside of the range are rejected, for each component.
     */
    @Test
    public void testValidateRange() {
        final AnariParameter scalar = parameter(DataType.FLOAT32, "0", "1");
        scalar.validate("0.5");
        scalar.validate("0");
        scalar.validate("1");
        assertEquals("Below the minimum 0 : -0.1", assertThrows(IllegalArgumentException.class, () -> scalar.validate("-0.1")).getMessage());
        assertEquals("Above the maximum 1 : 1.5", assertThrows(IllegalArgumentException.class, () -> scalar.validate(" 1.5 ")).getMessage());
        final AnariParameter color = parameter(DataType.FLOAT32_VEC3, "0 0 0", null);
        color.validate("2 3 4");
        assertThrows(IllegalArgumentException.class, () -> color.validate("1 -1 1"));
        parameter(DataType.INT32, "1", null).validate("1");
        assertThrows(IllegalArgumentException.class, () -> parameter(DataType.INT32, "1", null).validate("0"));
        //a range which is not a number of each component is ignored
        parameter(DataType.FLOAT32_VEC3, "0", "1").validate("5 5 5");
    }

    /**
     * Only the missing bounds are added, if they have a number of each component.
     */
    @Test
    public void testWithRange() {
        final AnariParameter none = parameter(DataType.FLOAT32, null, null);
        final AnariParameter both = none.withRange("0", "1");
        assertEquals("0", both.minimum());
        assertEquals("1", both.maximum());
        final AnariParameter device = parameter(DataType.FLOAT32, "0.5", null).withRange("0", "1");
        assertEquals("0.5", device.minimum());
        assertEquals("1", device.maximum());
        assertSame(none, none.withRange(null, null));
        assertSame(none, none.withRange("0 0", null));
        final AnariParameter text = new AnariParameter("p", DataType.STRING, "", null, null, null, List.of(), false);
        assertSame(text, text.withRange("0", "1"));
    }
}
