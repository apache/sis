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
package org.apache.sis.anari.javafx.control;

import java.util.HashSet;
import java.util.Set;
import javafx.event.EventType;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;


/**
 * Stores the current state of keyboard and mouse.
 * Can support mouse wrap.
 *
 *
 * @author Johann Sorel
 */
public class GestureState {

    //current event
    public InputEvent currentEvent;

    //keyboard state
    public final Set<KeyCode> keyboardPressedControls = new HashSet<>();
    public final Set<String> keyboardPressedKeys = new HashSet<>();

    public KeyCode keyboardCode;
    public String keyboardCodePoint;
    public EventType<KeyEvent> keyboardEventType;

    //mouse state
    public final Set<MouseButton> mousePressedKeys = new HashSet();
    public boolean mouseDrag = false;
    public MouseButton mouseButton;
    public EventType<? extends MouseEvent> mouseEventType;

    //scroll state
    public double wheelScroll;

    public double currentMouseX;
    public double currentMouseY;
    public double lastMouseX;
    public double lastMouseY;
    public double mouseDiffX;
    public double mouseDiffY;

    public void update(InputEvent event) {
        if (mouseEventType == MouseEvent.MOUSE_CLICKED) {
             //remember if last was a mouse typed, those have no end event, we must remove them on next event
             mouseButton = null;
        }

        if (event==null) return;
        currentEvent = event;

        //reset values
        mouseEventType = null;
        wheelScroll = 0;

        final EventType message = event.getEventType();
        if (event instanceof MouseEvent e) {
            mouseEventType = e.getEventType();

            updateMouseMove(e);
            if (e.isConsumed()) return;


            if (mouseEventType == MouseEvent.MOUSE_PRESSED) {
                mouseButton = e.getButton();
                mouseDrag = true;
            } else if (mouseEventType == MouseEvent.MOUSE_RELEASED) {
                mouseButton = null;
                mouseDrag = false;
            } else if (mouseEventType == MouseEvent.MOUSE_CLICKED) {
                mouseButton = e.getButton();
                mouseDrag = false;
            } else if (mouseEventType == MouseEvent.MOUSE_MOVED) {
//                mouseButton = e.getButton();
            } else if (mouseEventType == MouseEvent.MOUSE_ENTERED) {
//                mouseButton = e.getButton();
                mouseDrag = false;
            } else if (mouseEventType == MouseEvent.MOUSE_EXITED) {
//                mouseButton = e.getButton();
                mouseDrag = false;
            }

            if (mouseEventType == MouseEvent.MOUSE_PRESSED) {
                mousePressedKeys.add(e.getButton());
            } else if (mouseEventType == MouseEvent.MOUSE_RELEASED) {
                mousePressedKeys.remove(e.getButton());
            }

        } else if (event instanceof KeyEvent ke) {
            if (ke.isConsumed()) return;
            keyboardEventType = ke.getEventType();
            keyboardCode = ke.getCode();
            keyboardCodePoint = ke.getCharacter();

            if (keyboardEventType == KeyEvent.KEY_PRESSED) {
                if (keyboardCode != null) keyboardPressedControls.add(keyboardCode);
                if (keyboardCodePoint != null) keyboardPressedKeys.add(keyboardCodePoint);
            } else if (keyboardEventType == KeyEvent.KEY_RELEASED) {
                if (keyboardCode != null) keyboardPressedControls.remove(keyboardCode);
                if (keyboardCodePoint != null) keyboardPressedKeys.remove(keyboardCodePoint);
            }

        } else if (event instanceof ScrollEvent se) {
            if (se.isConsumed()) return;
            wheelScroll = se.getDeltaX();
        }

    }

    /**
     * Inform gesture state that mouse has warped to given position
     *
     * @param x
     * @param y
     */
    public void mouseWarped(double x, double y) {
        currentMouseX = x;
        currentMouseY = y;
        lastMouseX = currentMouseX-mouseDiffX;
        lastMouseY = currentMouseY-mouseDiffY;
    }

    private void updateMouseMove(MouseEvent e) {
        lastMouseX = currentMouseX;
        lastMouseY = currentMouseY;
        currentMouseX = e.getX();
        currentMouseY = e.getY();
        mouseDiffX = currentMouseX-lastMouseX;
        mouseDiffY = currentMouseY-lastMouseY;
    }


}
