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

import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link Device}.
 *
 * @author Johann Sorel
 */
public class DeviceTest {

    /**
     * Devices declare their extensions through the library, through the device, or both.
     */
    @Test
    public void testMergeExtensions() {
        final String triangle = "ANARI_KHR_GEOMETRY_TRIANGLE";
        final String matte = "ANARI_KHR_MATERIAL_MATTE";
        final String vendor = "ANARI_VISRTX_RENDERER_FAST";
        assertEquals(Set.of(triangle, matte, vendor), Device.mergeExtensions(List.of(triangle, matte), List.of(matte, vendor)));
        //helide_gpu and VisGL : the library only
        assertEquals(Set.of(triangle), Device.mergeExtensions(List.of(triangle), null));
        //WebGPU : the device only
        assertEquals(Set.of(matte), Device.mergeExtensions(null, List.of(matte)));
        assertEquals(Set.of(), Device.mergeExtensions(null, null));
        //sorted, for display
        assertEquals(List.of(triangle, matte, vendor), List.copyOf(Device.mergeExtensions(List.of(vendor, matte, triangle), List.of())));
    }
}
