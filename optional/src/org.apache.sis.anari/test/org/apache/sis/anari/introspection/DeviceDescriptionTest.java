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
import java.util.Map;
import org.apache.sis.anari.api.DataType;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link DeviceDescription}.
 *
 * @author Johann Sorel
 */
public class DeviceDescriptionTest {

    /**
     * Names from the specification file, vendor names are not in it.
     */
    @Test
    public void testStandardParameters() {
        assertTrue(DeviceDescription.isStandardParameter(DataType.MATERIAL, "matte", "alphaCutoff"));
        assertFalse(DeviceDescription.isStandardParameter(DataType.MATERIAL, "matte", "clearcoat"));
        assertTrue(DeviceDescription.isStandardParameter(DataType.DEVICE, null, "statusCallback"));
        assertTrue(DeviceDescription.isStandardParameter(DataType.RENDERER, "pathtracer", "background"));
        assertFalse(DeviceDescription.isStandardParameter(DataType.RENDERER, "pathtracer", "maxRayDepth"));
        //extension of every camera
        assertTrue(DeviceDescription.isStandardParameter(DataType.CAMERA, "perspective", "stereoMode"));
    }

    @Test
    public void testChoices() {
        final AnariParameter color = new AnariParameter("color", DataType.FLOAT32_VEC3, "", null, null, null, List.of(), false);
        final DeviceDescription description = new DeviceDescription(List.of(),
                Map.of(DataType.RENDERER, List.of("ao", "default"), DataType.MATERIAL, List.of("matte")),
                Map.of(DataType.MATERIAL, Map.of("matte", List.of(color)), DataType.DEVICE, Map.of("", List.of())));
        assertEquals(List.of("default", "ao"), description.choices(DataType.RENDERER));
        assertEquals(List.of("perspective"), description.choices(DataType.CAMERA));
        assertEquals(List.of("matte"), description.choices(DataType.MATERIAL));
        assertEquals(List.of(), description.choices(DataType.LIGHT));
        assertEquals(List.of(color), description.parameters(DataType.MATERIAL, "matte"));
        assertEquals(List.of(), description.parameters(DataType.MATERIAL, "glass"));
        assertEquals(List.of(), description.parameters(DataType.DEVICE, null));
    }

    /**
     * Ranges of the specification complete the ranges given by the device.
     */
    @Test
    public void testStandardRanges() {
        final List<AnariParameter> parameters = DeviceDescription.withStandardRanges(DataType.MATERIAL, "physicallyBased", List.of(
                new AnariParameter("opacity", DataType.FLOAT32, "", "1.0", null, null, List.of(), false),
                new AnariParameter("ior", DataType.FLOAT32, "", "1.5", null, "3", List.of(), false),
                new AnariParameter("baseColor", DataType.FLOAT32_VEC3, "", null, null, null, List.of(), false),
                new AnariParameter("vendorFactor", DataType.FLOAT32, "", null, null, null, List.of(), false)));
        assertEquals("0", parameters.get(0).minimum());
        assertEquals("1", parameters.get(0).maximum());
        assertEquals("1", parameters.get(1).minimum());
        assertEquals("3", parameters.get(1).maximum());
        assertEquals("0 0 0", parameters.get(2).minimum());
        assertEquals("1 1 1", parameters.get(2).maximum());
        assertNull(parameters.get(3).minimum());
        assertNull(parameters.get(3).maximum());
        //the ranges of a subtype do not apply to the other subtypes, the ranges of the type do
        final List<AnariParameter> matte = DeviceDescription.withStandardRanges(DataType.MATERIAL, "matte", List.of(
                new AnariParameter("roughness", DataType.FLOAT32, "", null, null, null, List.of(), false),
                new AnariParameter("opacity", DataType.FLOAT32, "", null, null, null, List.of(), false)));
        assertNull(matte.get(0).maximum());
        assertEquals("1", matte.get(1).maximum());
    }
}
