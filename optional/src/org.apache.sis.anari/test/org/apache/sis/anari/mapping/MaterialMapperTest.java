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

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.sis.scene.Texture;
import org.apache.sis.scene.material.BlinnPhong;
import org.apache.sis.scene.material.PBR;
import org.apache.sis.scene.material.PBRSG;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Material;
import org.junit.jupiter.api.Test;

/**
 * Tests the material fallbacks of {@link MaterialMapper}.
 *
 * @author Johann Sorel
 */
public class MaterialMapperTest {

    private static final DeviceCapabilities MATTE_ONLY = new DeviceCapabilities(
            Set.of("ANARI_KHR_MATERIAL_MATTE", "ANARI_KHR_GEOMETRY_TRIANGLE"),
            Map.of(DataType.MATERIAL, List.of("matte")));

    private static final DeviceCapabilities PBR_ONLY = new DeviceCapabilities(
            Set.of("ANARI_KHR_MATERIAL_PHYSICALLY_BASED"),
            Map.of(DataType.MATERIAL, List.of("physicallyBased")));

    /**
     * Each material keeps its ANARI subtype when supported, the other one is used otherwise.
     */
    @Test
    public void testSubtype() {
        assertSame(Material.SubType.PHYSICALLYBASED, MaterialMapper.subtypeFor(DeviceCapabilities.all(), new PBR()));
        assertSame(Material.SubType.PHYSICALLYBASED, MaterialMapper.subtypeFor(DeviceCapabilities.all(), new PBRSG()));
        assertSame(Material.SubType.MATTE, MaterialMapper.subtypeFor(DeviceCapabilities.all(), new BlinnPhong()));

        assertSame(Material.SubType.MATTE, MaterialMapper.subtypeFor(MATTE_ONLY, new PBR()));
        assertSame(Material.SubType.MATTE, MaterialMapper.subtypeFor(MATTE_ONLY, new PBRSG()));
        assertSame(Material.SubType.MATTE, MaterialMapper.subtypeFor(MATTE_ONLY, new BlinnPhong()));

        assertSame(Material.SubType.PHYSICALLYBASED, MaterialMapper.subtypeFor(PBR_ONLY, new BlinnPhong()));
        assertSame(Material.SubType.PHYSICALLYBASED, MaterialMapper.subtypeFor(PBR_ONLY, new PBR()));
    }

    /**
     * Without texture support, a texture is replaced by its average color, times the color factor.
     */
    @Test
    public void testFallbackColor() {
        final BufferedImage image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFFFF0000);
        image.setRGB(1, 0, 0x800000FF);
        assertArrayEquals(new float[]{0.5f, 0, 0.5f, (255 + 128) / 510f}, TextureMapper.averageColor(image), 1e-3f);

        final Texture texture = new Texture();
        texture.setImage(image);
        final float[] factor = ColorConversion.toFloat4(new Color(1f, 0.5f, 0.5f, 1f));
        assertArrayEquals(new float[]{0.5f, 0, 0.25f, (255 + 128) / 510f}, MaterialMapper.fallbackColor(factor, texture), 1e-3f);
        assertArrayEquals(factor, MaterialMapper.fallbackColor(factor, null), 1e-6f);
    }

    /**
     * The upper case SIS alpha modes become the lower case ANARI ones, the devices ignore any other value.
     */
    @Test
    public void testAlphaMode() {
        assertEquals("opaque", MaterialMapper.toAlphaMode(new PBR().getAlphaMode()));
        assertEquals("opaque", MaterialMapper.toAlphaMode("OPAQUE"));
        assertEquals("blend", MaterialMapper.toAlphaMode("BLEND"));
        assertEquals("mask", MaterialMapper.toAlphaMode("MASK"));
        assertEquals("opaque", MaterialMapper.toAlphaMode(null));
    }
}
