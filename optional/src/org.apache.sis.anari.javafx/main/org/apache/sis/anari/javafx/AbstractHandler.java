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

import java.lang.foreign.Arena;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.beans.value.ObservableValue;
import javafx.event.EventType;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import org.apache.sis.anari.api.Camera;
import static org.apache.sis.anari.api.DataType.UFIXED8_RGBA_SRGB;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Frame;
import org.apache.sis.anari.api.Renderer;
import org.apache.sis.anari.api.WaitMask;
import org.apache.sis.anari.api.World;

/**
 *
 * @author Johann Sorel
 */
public class AbstractHandler extends AnariHandler {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.javafx");

    //last rendering state
    private int width;
    private int height;

    //cache anari objects
    protected Arena arena;
    protected Renderer renderer;
    protected Camera.Perspective camera;
    protected Frame frame;
    protected World world;

    @Override
    public void initialize(AnariPane pane) {
        super.initialize(pane);
        pane.addEventHandler(MouseEvent.ANY, this::mouseChange);
        pane.addEventHandler(KeyEvent.ANY, this::keyChange);
        pane.addEventHandler(ScrollEvent.ANY, this::scrollChange);
        pane.widthProperty().addListener(this::sizeChanged);
        pane.heightProperty().addListener(this::sizeChanged);
    }

    @Override
    public void initialize(Device device) {
        super.initialize(device);
        arena = Arena.ofShared();
    }

    @Override
    public void release(Device device) {
        if (arena != null) {
            arena.close();
            arena = null;
        }
        //objects may not exist if no frame was rendered
        for (org.apache.sis.anari.api.Object<?> object : new org.apache.sis.anari.api.Object<?>[] {renderer, camera, frame, world}) {
            if (object == null) continue;
            try {
                object.release();
            } catch (Throwable ex) {
                LOGGER.log(Level.WARNING, "Failed to release ANARI object " + object, ex);
            }
        }

        renderer = null;
        camera = null;
        frame = null;
        world = null;

        super.release(device);
    }

    protected void sizeChanged(ObservableValue ov, Object t, Object t1) {
        requestRepaint();
    }

    protected void mouseChange(MouseEvent event) {
        if (event.getEventType() == MouseEvent.MOUSE_ENTERED) {
            pane.requestFocus();
        }
    }

    protected void keyChange(KeyEvent event) {
        EventType<KeyEvent> eventType = event.getEventType();
        requestRepaint();
    }

    protected void scrollChange(ScrollEvent event) {
        EventType<ScrollEvent> eventType = event.getEventType();
        requestRepaint();
    }

    @Override
    public Frame repaint(TimerState timer, int width, int height) throws Throwable {

        if (camera == null) {
            camera = device.newCamera(Camera.SubType.PERSPECTIVE)
                .setAspect((float) width / (float) height)
                .setPosition(0.0f, 0.0f, 0.0f)
                .setDirection(0.1f, 0.0f, 1.0f)
                .setUp(0.0f, 1.0f, 0.0f)
                .commit(); // commit each object to indicate mods are done
        }

        if (renderer == null) {
            renderer = device.newRenderer("default")
                .setBackground(0, 0, 0, 0)
                .commit();
        }

        if (world == null) {
            world = device.newWorld()
                    .commit();
        }

        if (frame == null) {
            frame = device.newFrame()
                .setSize(width, height)
                .setChannelColor(UFIXED8_RGBA_SRGB)
                .setRenderer(renderer)
                .setCamera(camera)
                .setWorld(world)
                .commit();
        }

        if (this.width != width || this.height != height) {
            frame.setSize(width, height)
                 .commit();
            camera.setAspect((float) width / (float) height)
                  .commit();
            this.width = width;
            this.height = height;
        }

        updateScene(timer);

        frame.render();
        frame.ready(WaitMask.WAIT);
        return frame;
    }

    protected void updateScene(TimerState timer) throws Throwable {
    }


}
