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
package org.apache.sis.anari.api;

import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link Extension}.
 *
 * @author Johann Sorel
 */
public class ExtensionTest {

    /**
     * The extensions of the ANARI SDK code_gen/api definitions (khr_*.json).
     */
    @Test
    public void testAllKhrExtensions() {
        assertEquals(55, Extension.values().length);
    }

    /**
     * Names as declared by the devices, the vendor extensions are not KHR ones.
     */
    @Test
    public void testParse() {
        assertEquals(Optional.of(Extension.GEOMETRY_TRIANGLE), Extension.parse("ANARI_KHR_GEOMETRY_TRIANGLE"));
        assertEquals(Optional.of(Extension.MATERIAL_PHYSICALLY_BASED), Extension.parse("ANARI_KHR_MATERIAL_PHYSICALLY_BASED"));
        //declared with a lower case x by the devices
        assertEquals(Optional.of(Extension.SAMPLER_IMAGEXD_CLAMP_TO_BORDER), Extension.parse("ANARI_KHR_SAMPLER_IMAGExD_CLAMP_TO_BORDER"));
        assertEquals(Optional.empty(), Extension.parse("ANARI_VISRTX_RENDERER_FAST"));
        assertEquals(Optional.empty(), Extension.parse("HALOGEN_MATERIAL_UNLIT"));
        assertEquals(Optional.empty(), Extension.parse(null));
        for (Extension extension : Extension.values()) {
            assertEquals(Optional.of(extension), Extension.parse(extension.identifier()), extension.name());
            assertTrue(extension.identifier().startsWith("ANARI_KHR_"), extension.name());
        }
    }

    /**
     * Extensions defining an object subtype, with the subtype names of the specification.
     */
    @Test
    public void testSubtypes() {
        assertEquals(DataType.GEOMETRY, Extension.GEOMETRY_TRIANGLE.objectType());
        assertEquals("triangle", Extension.GEOMETRY_TRIANGLE.subtype());
        assertEquals(DataType.MATERIAL, Extension.MATERIAL_PHYSICALLY_BASED.objectType());
        assertEquals("physicallyBased", Extension.MATERIAL_PHYSICALLY_BASED.subtype());
        assertEquals("image2D", Extension.SAMPLER_IMAGE2D.subtype());
        assertEquals("structuredRegular", Extension.SPATIAL_FIELD_STRUCTURED_REGULAR.subtype());
        assertEquals("transferFunction1D", Extension.VOLUME_TRANSFER_FUNCTION1D.subtype());
        assertEquals("motionScaleRotationTranslation", Extension.INSTANCE_MOTION_SCALE_ROTATION_TRANSLATION.subtype());
        //features of an object, not a subtype
        assertNull(Extension.RENDERER_BACKGROUND_IMAGE.objectType());
        assertNull(Extension.RENDERER_BACKGROUND_IMAGE.subtype());
        assertNull(Extension.LIGHT_PRIMARY_VISIBILITY.objectType());
        assertNull(Extension.GEOMETRY_TRIANGLE_MOTION_DEFORMATION.objectType());

        assertEquals(Optional.of(Extension.GEOMETRY_SPHERE), Extension.forSubtype(DataType.GEOMETRY, "sphere"));
        assertEquals(Optional.of(Extension.LIGHT_HDRI), Extension.forSubtype(DataType.LIGHT, "hdri"));
        assertEquals(Optional.empty(), Extension.forSubtype(DataType.MATERIAL, "unlit"));
        assertEquals(Optional.empty(), Extension.forSubtype(DataType.GEOMETRY, "image2D"));
    }
}
