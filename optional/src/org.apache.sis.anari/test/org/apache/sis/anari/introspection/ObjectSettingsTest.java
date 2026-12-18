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

import java.util.List;
import org.apache.sis.anari.api.DataType;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link ObjectSettings}.
 *
 * @author Johann Sorel
 */
public class ObjectSettingsTest {

    /**
     * The subtype chosen by the user is selected again when the device has it.
     */
    @Test
    public void testPreferredSubtype() {
        final ObjectSettings settings = ObjectSettings.selectable(DataType.RENDERER, "default", "background");
        assertEquals("default", settings.getSubtype());
        settings.setSubtype("pathtracer");
        settings.initialize(List.of("default", "ao"));
        assertEquals("default", settings.getSubtype());
        settings.initialize(List.of("pathtracer"));
        assertEquals("pathtracer", settings.getSubtype());
    }

    /**
     * The values do not apply to another object.
     */
    @Test
    public void testValuesRemoved() {
        final ObjectSettings settings = ObjectSettings.selectable(DataType.RENDERER, "default");
        settings.getParameters().set("denoise", DataType.BOOL, "true");
        settings.setSubtype("default");
        assertEquals("true", settings.getParameters().get("denoise"));
        settings.setSubtype("ao");
        assertNull(settings.getParameters().get("denoise"));
        settings.getParameters().set("denoise", DataType.BOOL, "true");
        settings.initialize(List.of("ao"));
        assertNull(settings.getParameters().get("denoise"));
    }

    /**
     * A parameter accepting several types, like the color of a material, has one value.
     */
    @Test
    public void testSeveralTypes() {
        final ParameterOverrides parameters = new ParameterOverrides();
        parameters.set("color", DataType.FLOAT32_VEC3, "1 0 0");
        assertEquals("1 0 0", parameters.get("color", DataType.FLOAT32_VEC3));
        assertNull(parameters.get("color", DataType.STRING));
        parameters.set("color", DataType.STRING, "attribute0");
        assertNull(parameters.get("color", DataType.FLOAT32_VEC3));
        assertEquals("attribute0", parameters.get("color"));
    }

    @Test
    public void testFixed() {
        final ObjectSettings settings = ObjectSettings.fixed(DataType.MATERIAL, "matte");
        assertFalse(settings.isSelectable());
        assertThrows(IllegalStateException.class, () -> settings.setSubtype("physicallyBased"));
        settings.initialize(List.of());
        assertEquals("matte", settings.getSubtype());
    }

    /**
     * Problems are kept until the value of the parameter changes, the listener is told of each change.
     */
    @Test
    public void testProblems() {
        final ParameterOverrides overrides = new ParameterOverrides();
        final int[] calls = new int[1];
        overrides.setProblemListener(() -> calls[0]++);
        overrides.reportProblem("ior", "refused");
        overrides.reportProblem("ior", "refused");
        overrides.reportProblem(ParameterOverrides.OBJECT_PROBLEM, "missing 'surface'");
        assertEquals(Map.of("ior", "refused", "", "missing 'surface'"), overrides.getProblems());
        assertEquals(2, calls[0]);
        overrides.set("ior", DataType.FLOAT32, "1.4");
        assertEquals(Map.of("", "missing 'surface'"), overrides.getProblems());
        assertEquals(3, calls[0]);
        overrides.reportProblem("opacity", "refused");
        overrides.remove("opacity");
        assertEquals(Map.of("", "missing 'surface'"), overrides.getProblems());
        overrides.clear();
        assertEquals(Map.of(), overrides.getProblems());
        assertEquals(6, calls[0]);
    }

    /**
     * Names of parameters are found between single or double quotes.
     */
    @Test
    public void testQuotedWords() {
        assertEquals(List.of("group"), ObjectSettings.quotedWords("missing 'group' on ANARIInstance"));
        assertEquals(List.of("ior", "float"), ObjectSettings.quotedWords("parameter \"ior\" is not a 'float'"));
        assertEquals(List.of(), ObjectSettings.quotedWords("it's not 'two words' here"));
    }
}
