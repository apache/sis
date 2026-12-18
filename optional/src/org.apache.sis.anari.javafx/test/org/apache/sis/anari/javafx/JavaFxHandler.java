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
package org.apache.sis.anari.javafx;

import org.apache.sis.anari.javafx.control.FirstPersonUpdater;
import static java.lang.foreign.MemorySegment.NULL;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import org.apache.sis.geometries.BBox;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.Matrix3D;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.ReadOnly;
import org.apache.sis.maths.Similarity3D;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.scene.SceneNode;
import org.apache.sis.anari.api.Array1D;
import static org.apache.sis.anari.api.DataType.FLOAT32_VEC3;
import static org.apache.sis.anari.api.DataType.FLOAT32_VEC4;
import static org.apache.sis.anari.api.DataType.LIGHT;
import static org.apache.sis.anari.api.DataType.SURFACE;
import static org.apache.sis.anari.api.DataType.UINT32_VEC3;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Geometry;
import org.apache.sis.anari.api.Light;
import org.apache.sis.anari.api.Material;
import org.apache.sis.anari.api.Surface;
import org.apache.sis.anari.javafx.AbstractHandler;
import org.apache.sis.anari.javafx.TimerState;

/**
 *
 * @author Johann Sorel
 */
public class JavaFxHandler extends AbstractHandler {

    private final SceneNode cameraNode = new SceneNode();
    private final FirstPersonUpdater updater = new FirstPersonUpdater(cameraNode, new Vector3D.Double(0,1,0), new Vector3D.Double(0,0,1));

    public JavaFxHandler() {
        updater.configureFirstPersonControls();
        updater.setKeySpeed(20);
    }

    @Override
    protected void mouseChange(MouseEvent event) {
        super.mouseChange(event);
        updater.receiveEvent(event);
        requestRepaint();
    }

    @Override
    protected void keyChange(KeyEvent event) {
        super.keyChange(event);
        updater.receiveEvent(event);
        requestRepaint();
    }

    /** Whether the world content is created, render thread only. */
    private boolean sceneBuilt;

    @Override
    public void release(Device device) {
        //the world is released : its content is created again with the next device
        sceneBuilt = false;
        super.release(device);
    }

    @Override
    protected void updateScene(TimerState timer) throws Throwable {

        updater.update(timer);
        Similarity3D cameraTrs = cameraNode.getTransform();
        Vector<?> translation = cameraTrs.getTranslation();
        ReadOnly.Matrix<?> rotation = cameraTrs.getRotation();
        final Vector<?> forward = rotation.transform(new Vector3D.Double(1, 0, 0));

        camera.setPosition((float)translation.get(0), (float)translation.get(1), (float)translation.get(2))
                .setDirection((float)forward.get(0), (float)forward.get(1), (float)forward.get(2))
                .commit();

        //the scene does not change : created once, not at each frame
        if (sceneBuilt) return;
        sceneBuilt = true;


        final List lines = new ArrayList();

        for (int i = -10; i <= 10; i++) {
            lines.add(new Vector3D.Double(i,-1,-10));
            lines.add(new Vector3D.Double(i,-1,10));
            lines.add(new Vector3D.Double(i+1,-1,10));
        }

        final Array1D arrayPos = device.newArray1D(FLOAT32_VEC3, lines.size())
                .set(true, NDArrays.of(lines, 3, DataType.FLOAT).toArrayFloat())
                .commit();

        // Affect all the mesh values
        final Geometry.Triangle mesh = device.newGeometry(Geometry.SubType.TRIANGLE)
                .setVertexPosition(arrayPos)
                .commit();
        arrayPos.release();


//        // triangle mesh data
//        final float[] vertex = new float[]{
//            0.0f, 0.0f, 0.0f,
//            1.0f, 0.0f, 0.0f,
//            0.0f, 0.0f, 1.0f,
//            0.0f, 0.0f, 1.0f
//        };
//        final float[] color = new float[]{
//            0.9f, 0.5f, 0.5f, 1.0f, // red
//            0.8f, 0.8f, 0.8f, 1.0f, // 80% gray
//            0.8f, 0.8f, 0.8f, 1.0f, // 80% gray
//            0.5f, 0.9f, 0.5f, 1.0f // green
//        };
//        final int[] index = new int[]{
//            0, 1, 2, // triangle-1
//            1, 2, 3 // triangle-2
//        };
//
//        // create and setup surface and mesh
//        //   A mesh requires an index, plus arrays of: locations & colors
//        // Set the vertex locations
//        final Array1D arrayPos = device.newArray1D(FLOAT32_VEC3, 4)
//                .set(true, vertex)
//                .commit();
//
//        // Set the vertex colors
//        final Array1D arrayColors = device.newArray1D(FLOAT32_VEC4, 4)
//                .set(true, color)
//                .commit();
//
//        // Set the index
//        final Array1D arrayIndex = device.newArray1D(UINT32_VEC3, 2)
//                .set(true, index)
//                .commit();
//
//        // Affect all the mesh values
//        final Geometry.Triangle mesh = device.newGeometry(Geometry.SubType.TRIANGLE)
//                .setVertexPosition(arrayPos)
//                .setVertexColor(arrayColors)
//                .setPrimitiveIndex(arrayIndex)
//                .commit();
//        arrayPos.release();
//        arrayColors.release();
//        arrayIndex.release();

        // Set the material rendering parameters
        final Material mat = device.newMaterial(Material.SubType.MATTE)
            .setColor("color")
            .commit();

        // put the mesh into a surface
        final Surface surface = device.newSurface()
                .setGeometry(mesh)
                .setMaterial(mat)
                .commit();
        mesh.release();
        mat.release();

        // put the surface directly onto the world
        final Array1D arraySurfaces = device.newArray1D(surface.getAddress(arena), NULL, NULL, SURFACE, 1)
                .commit();

        // create and setup light for Ambient Occlusion
        final Light light = device.newLight(Light.SubType.DIRECTIONAL)
                .commit();
        final Array1D arrayLights = device.newArray1D(light.getAddress(arena), NULL, NULL, LIGHT, 1)
                .commit();

        world.setSurface(arraySurfaces)
             .setLight(arrayLights)
             .commit();

        surface.release();
        arraySurfaces.release();
        light.release();
        arrayLights.release();
    }


}
