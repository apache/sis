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
 * Tests the detection of the colors by {@link ColorField}.
 *
 * @author Johann Sorel
 */
public class ColorFieldTest {

    private static AnariParameter parameter(String name, DataType type, String minimum, String maximum) {
        return new AnariParameter(name, type, "", null, minimum, maximum, List.of(), false);
    }

    /**
     * Colors are found from their name or their range.
     */
    @Test
    public void testIsColor() {
        assertTrue (ColorField.isColor(parameter("baseColor", DataType.FLOAT32_VEC3, null, null)));
        assertTrue (ColorField.isColor(parameter("fog:color", DataType.FLOAT32_VEC3, null, null)));
        assertTrue (ColorField.isColor(parameter("background", DataType.FLOAT32_VEC4, null, null)));
        assertTrue (ColorField.isColor(parameter("emissive", DataType.FLOAT32_VEC3, null, null)));
        assertTrue (ColorField.isColor(parameter("tint", DataType.FLOAT32_VEC3, "0 0 0", "1 1 1")));
        assertFalse(ColorField.isColor(parameter("direction", DataType.FLOAT32_VEC3, null, null)));
        assertFalse(ColorField.isColor(parameter("cutPlane", DataType.FLOAT32_VEC4, null, null)));
        assertFalse(ColorField.isColor(parameter("colorIndex", DataType.INT32, null, null)));
        assertFalse(ColorField.isColor(parameter("color", DataType.UINT32_VEC3, null, null)));
    }
}
