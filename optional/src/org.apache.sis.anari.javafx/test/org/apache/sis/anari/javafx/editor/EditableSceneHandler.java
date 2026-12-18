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

import static java.lang.foreign.MemorySegment.NULL;
import org.apache.sis.anari.api.Array1D;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Frame;
import org.apache.sis.anari.api.Geometry;
import org.apache.sis.anari.api.Light;
import org.apache.sis.anari.api.Material;
import org.apache.sis.anari.api.Renderer;
import org.apache.sis.anari.api.Surface;
import org.apache.sis.anari.introspection.DeviceDescription;
import org.apache.sis.anari.introspection.ObjectSettings;
import org.apache.sis.anari.javafx.AbstractHandler;
import org.apache.sis.anari.javafx.TimerState;

/**
 * A lit square whose renderer, camera, light and material are edited by the user.
 *
 * @author Johann Sorel
 */
final class EditableSceneHandler extends AbstractHandler {

    final ObjectSettings rendererSettings = ObjectSettings.selectable(DataType.RENDERER, DeviceDescription.DEFAULT_RENDERER, "background");
    final ObjectSettings cameraSettings = ObjectSettings.fixed(DataType.CAMERA, DeviceDescription.PERSPECTIVE, "aspect", "position", "direction", "up");
    final ObjectSettings lightSettings = ObjectSettings.fixed(DataType.LIGHT, "directional", "direction");
    final ObjectSettings materialSettings = ObjectSettings.fixed(DataType.MATERIAL, "matte", "color");

    /** Subtype of the current renderer. */
    private String rendererSubtype;
    private Light light;
    private Material material;

    @Override
    public void initialize(Device device) {
        super.initialize(device);
        rendererSettings.initialize(device);
        cameraSettings.initialize(device);
        lightSettings.initialize(device);
        materialSettings.initialize(device);
    }

    @Override
    public void release(Device device) {
        try {
            if (light != null) light.release();
            if (material != null) material.release();
        } catch (Throwable ex) {
            throw new IllegalStateException(ex);
        }
        light = null;
        material = null;
        super.release(device);
    }

    @Override
    public Frame repaint(TimerState timer, int width, int height) throws Throwable {
        final String subtype = rendererSettings.getSubtype();
        final boolean create = (renderer == null || !subtype.equals(rendererSubtype));
        if (create) {
            final Renderer previous = renderer;
            renderer = device.newRenderer(subtype);
            rendererSubtype = subtype;
            if (frame != null) frame.setRenderer(renderer).commit();
            if (previous != null) previous.release();
        }
        if (rendererSettings.apply(renderer, create, () -> renderer.setBackground(0.2f, 0.2f, 0.3f, 1))) renderer.commit();
        return super.repaint(timer, width, height);
    }

    @Override
    protected void updateScene(TimerState timer) throws Throwable {
        final boolean create = (material == null);
        if (create) createScene();
        if (cameraSettings.apply(camera, create, () -> camera.setPosition(0, 0, 0).setDirection(0, 0, 1).setUp(0, 1, 0)
                .setAspect((float) pane.getViewWidth() / pane.getViewHeight()))) camera.commit();
        if (lightSettings.apply(light, create, () -> light.setFloat32Vec3("direction", 0, 0, 1))) light.commit();
        if (materialSettings.apply(material, create, () -> material.setFloat32Vec3("color", 0.8f, 0.8f, 0.8f))) material.commit();
    }

    private void createScene() throws Throwable {
        final Array1D positions = device.newArray1D(DataType.FLOAT32_VEC3, 6)
                .set(true, new float[] {-1, -1, 3,  1, -1, 3,  1, 1, 3,  -1, -1, 3,  1, 1, 3,  -1, 1, 3})
                .commit();
        final Geometry.Triangle geometry = device.newGeometry(Geometry.SubType.TRIANGLE).setVertexPosition(positions).commit();
        positions.release();
        material = device.newMaterial(Material.SubType.MATTE).commit();
        final Surface surface = device.newSurface().setGeometry(geometry).setMaterial(material).commit();
        geometry.release();
        light = device.newLight(Light.SubType.DIRECTIONAL).commit();
        final Array1D surfaces = device.newArray1D(surface.getAddress(arena), NULL, NULL, DataType.SURFACE, 1).commit();
        final Array1D lights = device.newArray1D(light.getAddress(arena), NULL, NULL, DataType.LIGHT, 1).commit();
        world.setSurface(surfaces).setLight(lights).commit();
        surface.release();
        surfaces.release();
        lights.release();
    }
}
