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

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.RenderedImage;
import java.lang.foreign.Arena;
import java.util.List;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.scene.SceneNode;
import org.apache.sis.anari.Anari;
import org.apache.sis.anari.api.AnariOO;
import org.apache.sis.anari.api.Camera;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Frame;
import org.apache.sis.anari.api.FrameChannel;
import org.apache.sis.anari.api.Library;
import org.apache.sis.anari.api.Light;
import org.apache.sis.anari.api.Renderer;
import org.apache.sis.anari.api.WaitMask;
import org.apache.sis.anari.api.World;

/**
 * Renders a SIS scene in an image, off screen. Each call to {@link #render()} creates a device,
 * converts the scene with {@link SceneNodeMapper}, renders one frame and releases everything.
 *
 * The ANARI library is given by {@link Anari#configuredLibrary()}.
 *
 * @author Johann Sorel
 */
public final class AnariRenderer {

    /** The ANARI library, loaded on first use and kept for the JVM lifetime. */
    private static Anari anari;

    private final SceneNode scene;
    private String deviceLibrary = "helide";
    private int imageWidth = 1024;
    private int imageHeight = 768;
    private Vector3D.Double cameraPosition = new Vector3D.Double(0, 0, 0);
    private Vector3D.Double cameraDirection = new Vector3D.Double(1, 0, 0);

    public AnariRenderer(SceneNode scene) {
        this.scene = scene;
    }

    private static synchronized Anari anari() {
        if (anari == null) {
            anari = Anari.load(Anari.configuredLibrary());
        }
        return anari;
    }

    /**
     * @param name device library, the shared library is {@code libanari_library_<name>.so}, "helide" by default
     */
    public void setDeviceLibrary(String name) {
        this.deviceLibrary = name;
    }

    public void setFrameSize(int imageWidth, int imageHeight) {
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
    }

    public void setCamera(Vector3D.Double cameraPosition, Vector3D.Double cameraDirection) {
        this.cameraPosition = cameraPosition;
        this.cameraDirection = cameraDirection;
    }

    /**
     * Render the scene, lit by a directional light along the view direction.
     *
     * @return the image, rows from the top
     */
    public RenderedImage render() throws Throwable {
        //the library status callback lives in this arena, it is closed after the library is unloaded
        try (Arena arena = Arena.ofShared()) {
            final Library library = new AnariOO(anari(), arena).loadLibrary(deviceLibrary, null);
            try {
                final Device device = library.newDevice("default").commit();
                final AnariState state = new AnariState(device);
                Camera.Perspective camera = null;
                Renderer renderer = null;
                World world = null;
                Frame frame = null;
                try {
                    camera = device.newCamera(Camera.SubType.PERSPECTIVE)
                            .setAspect((float) imageWidth / (float) imageHeight)
                            .setPosition((float) cameraPosition.x, (float) cameraPosition.y, (float) cameraPosition.z)
                            .setDirection((float) cameraDirection.x, (float) cameraDirection.y, (float) cameraDirection.z)
                            .setUp(0.0f, 1.0f, 0.0f)
                            .commit();
                    renderer = device.newRenderer("default")
                            .setBackground(0, 0, 0, 0)
                            .commit();
                    final Light light = device.newLight(Light.SubType.DIRECTIONAL)
                            .setDirection((float) cameraDirection.x, (float) cameraDirection.y, (float) cameraDirection.z)
                            .commit();
                    world = device.newWorld();
                    //the light is tracked and released by the state
                    SceneNodeMapper.map(state, scene, world, List.of(light));
                    world.commit();

                    frame = device.newFrame()
                            .setSize(imageWidth, imageHeight)
                            .setChannelColor(DataType.UFIXED8_RGBA_SRGB)
                            .setRenderer(renderer)
                            .setCamera(camera)
                            .setWorld(world)
                            .commit();
                    frame.render();
                    frame.ready(WaitMask.WAIT);
                    return toImage(frame);
                } finally {
                    for (org.apache.sis.anari.api.Object<?> object : new org.apache.sis.anari.api.Object<?>[] {frame, world, renderer, camera}) {
                        if (object != null) object.release();
                    }
                    state.unload();
                    device.release();
                }
            } finally {
                library.unload();
            }
        }
    }

    /**
     * Copy the frame pixels in an image, rows from the top : the frame rows go from the bottom.
     */
    private static BufferedImage toImage(Frame frame) throws Throwable {
        final FrameChannel channel = frame.mapChannel("channel.color");
        try {
            final int width = channel.width(), height = channel.height();
            final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            final int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            for (int row = 0; row < height; row++) {
                channel.toArgbRow(row, pixels, (height - 1 - row) * width);
            }
            return image;
        } finally {
            frame.unmap("channel.color");
        }
    }
}
