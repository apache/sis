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
package org.apache.sis.anari.javafx.editor;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.introspection.AnariParameter;

/**
 * Tests {@link NumberSlider}.
 *
 * @author Johann Sorel
 */
public class NumberSliderTest {

    private static NumberSlider.Range range(DataType type, String defaultValue, String minimum, String maximum) {
        return NumberSlider.range(new AnariParameter("p", type, "", defaultValue, minimum, maximum, List.of(), false));
    }

    /**
     * The device range is used, missing bounds are guessed from the default value.
     */
    @Test
    public void testRange() {
        assertEquals(new NumberSlider.Range(0.001, 10, true, true), range(DataType.FLOAT32, "0.5", "0.001", "10.0"));
        assertEquals(new NumberSlider.Range(0, 2048, true, false), range(DataType.INT32, "1024", "0", null));
        assertEquals(new NumberSlider.Range(1, 11, true, false), range(DataType.INT32, "1", "1", null));
        assertEquals(new NumberSlider.Range(0, 3, false, false), range(DataType.FLOAT32, "1.5", null, null));
        assertEquals(new NumberSlider.Range(0, 1, false, false), range(DataType.FLOAT64, null, null, null));
        assertEquals(new NumberSlider.Range(-4, 0, false, false), range(DataType.FLOAT32, "-2", null, null));
        assertEquals(new NumberSlider.Range(-10, -1, false, true), range(DataType.INT32, "-5", null, "-1"));
        assertEquals(new NumberSlider.Range(0, 10, false, false), range(DataType.UINT32, "-5", null, null));
    }

    /**
     * Parameters which are not a single number, or without range and with a very large default value, have no slider.
     */
    @Test
    public void testNoSlider() {
        assertNull(range(DataType.FLOAT32_VEC3, "1 1 1", "0 0 0", "1 1 1"));
        assertNull(range(DataType.BOOL, "true", null, null));
        assertNull(range(DataType.STRING, "a", null, null));
        assertNull(range(DataType.FLOAT32, "1.0E20", "0.0", null));
        assertNull(range(DataType.FLOAT32, "Infinity", null, null));
        assertNull(range(DataType.FLOAT32, "1", "2", "1"));
        assertEquals(new NumberSlider.Range(0, 1E30, true, true), range(DataType.FLOAT32, "1.0E20", "0", "1E30"));
    }
}
