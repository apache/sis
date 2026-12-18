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

import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Frame;
import org.apache.sis.anari.api.FrameChannel;

/**
 * Renders the content of an {@link AnariPane}.
 *
 * {@link #initialize(AnariPane)} is called on the thread setting the handler, usually the JavaFX thread.
 * The device methods, {@link #repaint repaint} and {@link #frameRendered frameRendered} are called on
 * the rendering thread of the pane.
 *
 * @author Johann Sorel
 */
public abstract class AnariHandler {

    protected volatile AnariPane pane;
    protected Device device;

    public void initialize(AnariPane pane) {
        this.pane = pane;
    }

    public void initialize(Device device) {
        this.device = device;
    }

    public void release(Device device) {
        this.device = null;
    }

    public void release(AnariPane pane) {
        this.pane = null;
    }

    /**
     * Request a new frame, can be called from any thread. Ignored once the handler is released from its pane.
     */
    public void requestRepaint() {
        final AnariPane p = pane;
        if (p != null) p.repaint();
    }

    /**
     * Render a frame, called on the rendering thread.
     *
     * @param timer time of this frame
     * @param width width of the view in pixels
     * @param height height of the view in pixels
     * @return the frame to display, it can be smaller than the view : it is stretched.
     *         Null if the displayed image must not change.
     */
    public abstract Frame repaint(TimerState timer, int width, int height) throws Throwable;

    /**
     * Receives the pixels of the frame returned by {@link #repaint repaint}, before they are displayed.
     * Called on the rendering thread, the pixels are valid until this method returns.
     * The default implementation does nothing.
     *
     * @param pixels color channel of the frame
     */
    public void frameRendered(FrameChannel pixels) throws Throwable {
    }

    /**
     * Pixels to display, called on the rendering thread after {@link #frameRendered frameRendered}.
     * A handler can post-process the image here, for example with effects reading other channels of the frame.
     * The default implementation returns the given pixels.
     *
     * @param frame the frame returned by {@link #repaint repaint}, its color channel is mapped
     * @param pixels color channel of the frame
     * @return pixels to display, rows from the bottom, read before this method is called again
     */
    public FrameChannel postProcess(Frame frame, FrameChannel pixels) throws Throwable {
        return pixels;
    }

    /**
     * Draw over the pixels about to be displayed, for example a border, without copying the frame.
     * Called on the rendering thread after {@link #postProcess postProcess}, with the pixels converted for JavaFX.
     * The default implementation does nothing.
     *
     * @param bgraPre the pixels as B, G, R, A bytes with the colors multiplied by the alpha, rows from the bottom
     * @param width image width in pixels
     * @param height image height in pixels
     */
    public void drawOver(byte[] bgraPre, int width, int height) {
    }
}
