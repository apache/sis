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

import org.apache.sis.scene.Camera.Orthographic;
import org.apache.sis.scene.Camera.Perspective;
import org.apache.sis.anari.api.Camera;

/**
 * Converts a SIS {@link org.apache.sis.scene.Camera} (projection
 * parameters only) into an ANARI {@link Camera}.
 *
 * The SIS scene model carries no position/direction/up on the camera itself
 * (that lives in the owning {@link org.apache.sis.scene.SceneNode}'s
 * transform, glTF-style) — callers must set those separately, typically via
 * {@link SceneNodeMapper}.
 *
 * @author Johann Sorel
 */
public final class CameraMapper {

    private CameraMapper() {
    }

    public static Camera map(AnariState state, org.apache.sis.scene.Camera camera) throws Throwable {
        final Camera anariCamera;
        if (camera instanceof Perspective perspective) {
            anariCamera = mapPerspective(state, perspective);
        } else if (camera instanceof Orthographic orthographic) {
            anariCamera = mapOrthographic(state, orthographic);
        } else {
            throw new UnsupportedOperationException("Unsupported camera type " + camera.getClass());
        }
        return state.track(state.cameras, anariCamera);
    }

    private static Camera.Perspective mapPerspective(AnariState state, Perspective camera) throws Throwable {
        final Camera.Perspective anariCamera = state.device.newCamera(Camera.SubType.PERSPECTIVE);
        anariCamera.setFovY((float) camera.getYfov());
        if (camera.getAspectRatio() != null) {
            anariCamera.setAspect(camera.getAspectRatio().floatValue());
        }
        anariCamera.setNear((float) camera.getZnear());
        if (camera.getZfar() != null) {
            anariCamera.setFar(camera.getZfar().floatValue());
        }
        anariCamera.commit();
        return anariCamera;
    }

    private static Camera.Orthographic mapOrthographic(AnariState state, Orthographic camera) throws Throwable {
        final Camera.Orthographic anariCamera = state.device.newCamera(Camera.SubType.ORTHOGRAPHIC);
        //glTF-style xmag/ymag (half extents) -> ANARI height/aspect
        anariCamera.setHeight((float) (2.0 * camera.getYmag()));
        anariCamera.setAspect((float) (camera.getXmag() / camera.getYmag()));
        anariCamera.setNear((float) camera.getZnear());
        anariCamera.setFar((float) camera.getZfar());
        anariCamera.commit();
        return anariCamera;
    }
}
