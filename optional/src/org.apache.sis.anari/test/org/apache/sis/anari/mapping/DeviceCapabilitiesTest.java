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
package org.apache.sis.anari.mapping;

import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Extension;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link DeviceCapabilities}, with the declarations of real devices.
 *
 * @author Johann Sorel
 */
public class DeviceCapabilitiesTest {

    private static Set<String> khr(String... names) {
        final java.util.TreeSet<String> set = new java.util.TreeSet<>();
        for (String name : names) set.add("ANARI_KHR_" + name);
        return set;
    }

    /**
     * Viskores declares its extensions and lists the same subtypes : matte only, no curve, no lights.
     */
    @Test
    public void testViskores() {
        final DeviceCapabilities caps = new DeviceCapabilities(
                khr("CAMERA_ORTHOGRAPHIC", "CAMERA_PERSPECTIVE", "GEOMETRY_CYLINDER", "GEOMETRY_QUAD", "GEOMETRY_SPHERE",
                    "GEOMETRY_TRIANGLE", "MATERIAL_MATTE", "RENDERER_BACKGROUND_COLOR", "SAMPLER_IMAGE1D", "SAMPLER_IMAGE2D",
                    "VOLUME_TRANSFER_FUNCTION1D"),
                Map.of(DataType.GEOMETRY, List.of("cylinder", "quad", "sphere", "triangle"),
                       DataType.MATERIAL, List.of("matte"),
                       DataType.SAMPLER, List.of("image1D", "image2D"),
                       DataType.LIGHT, List.of()));
        assertTrue(caps.supports(DataType.MATERIAL, "matte"));
        assertFalse(caps.supports(DataType.MATERIAL, "physicallyBased"));
        assertTrue(caps.supports(DataType.GEOMETRY, "sphere"));
        assertFalse(caps.supports(DataType.GEOMETRY, "curve"));
        assertFalse(caps.supports(DataType.GEOMETRY, "cone"));
        assertTrue(caps.supports(DataType.SAMPLER, "image2D"));
        assertFalse(caps.supports(DataType.LIGHT, "directional"));
        assertTrue(caps.supports(Extension.RENDERER_BACKGROUND_COLOR));
        assertFalse(caps.supports(Extension.RENDERER_BACKGROUND_IMAGE));
        assertFalse(caps.supports(Extension.MATERIAL_PHYSICALLY_BASED));
    }

    /**
     * WebGPU declares few extensions, the listed subtypes complete them : triangles and textures.
     */
    @Test
    public void testWebGPU() {
        final Set<String> declared = khr("INSTANCE_TRANSFORM", "MATERIAL_MATTE", "MATERIAL_PHYSICALLY_BASED");
        declared.add("ANARI_WEBGPU_MATERIAL_SLANG");
        final DeviceCapabilities caps = new DeviceCapabilities(declared,
                Map.of(DataType.GEOMETRY, List.of("triangle"),
                       DataType.MATERIAL, List.of("matte", "physicallyBased"),
                       DataType.SAMPLER, List.of("image2D"),
                       DataType.LIGHT, List.of("directional")));
        assertTrue(caps.supports(DataType.GEOMETRY, "triangle"));
        assertFalse(caps.supports(DataType.GEOMETRY, "sphere"));
        assertFalse(caps.supports(DataType.GEOMETRY, "cylinder"));
        assertTrue(caps.supports(DataType.SAMPLER, "image2D"));
        assertTrue(caps.supports(DataType.MATERIAL, "physicallyBased"));
        assertTrue(caps.supports(DataType.LIGHT, "directional"));
        assertFalse(caps.supports(Extension.RENDERER_BACKGROUND_IMAGE));
        assertEquals(Set.of(Extension.INSTANCE_TRANSFORM, Extension.MATERIAL_MATTE, Extension.MATERIAL_PHYSICALLY_BASED),
                caps.extensions());
    }

    /**
     * Photon declares no extension, its subtypes are listed : the features without subtype are assumed.
     */
    @Test
    public void testPhoton() {
        final DeviceCapabilities caps = new DeviceCapabilities(Set.of(),
                Map.of(DataType.GEOMETRY, List.of("triangle", "sphere", "cylinder"),
                       DataType.MATERIAL, List.of("matte", "physicallyBased"),
                       DataType.SAMPLER, List.of("image2D")));
        assertTrue(caps.supports(DataType.GEOMETRY, "sphere"));
        assertFalse(caps.supports(DataType.GEOMETRY, "curve"));
        assertTrue(caps.supports(DataType.MATERIAL, "physicallyBased"));
        assertFalse(caps.supports(DataType.SAMPLER, "image3D"));
        //nothing known about the lights
        assertTrue(caps.supports(DataType.LIGHT, "spot"));
        assertTrue(caps.supports(Extension.RENDERER_BACKGROUND_IMAGE));
    }

    /**
     * A device declaring nothing is assumed to support everything, triangles are always assumed.
     */
    @Test
    public void testUnknownDevice() {
        final DeviceCapabilities caps = DeviceCapabilities.all();
        assertTrue(caps.supports(DataType.MATERIAL, "physicallyBased"));
        assertTrue(caps.supports(DataType.GEOMETRY, "curve"));
        assertTrue(caps.supports(Extension.RENDERER_BACKGROUND_IMAGE));
        assertTrue(new DeviceCapabilities(khr("MATERIAL_MATTE"), Map.of()).supports(DataType.GEOMETRY, "triangle"));
    }
}
