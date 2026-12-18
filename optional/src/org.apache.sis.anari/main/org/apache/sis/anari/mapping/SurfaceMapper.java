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

import org.apache.sis.anari.api.Geometry;
import org.apache.sis.anari.api.Material;
import org.apache.sis.anari.api.Surface;

/**
 * Converts a SIS {@link org.apache.sis.scene.Surface} (a
 * geometry/material pair) into an ANARI {@link Surface}.
 *
 * @author Johann Sorel
 */
public final class SurfaceMapper {

    private SurfaceMapper() {
    }

    public static Surface map(AnariState state, org.apache.sis.scene.Surface surf) throws Throwable {
        final Geometry geometry = GeometryMapper.map(state, surf.getGeometry());
        final Material material = MaterialMapper.map(state, surf.getMaterial());

        final Surface surface = state.device.newSurface()
                .setGeometry(geometry)
                .setMaterial(material)
                .commit();
        geometry.release();
        //material is cached in AnariState and released once, at unload()

        return state.track(state.surfaces, surface);
    }
}
