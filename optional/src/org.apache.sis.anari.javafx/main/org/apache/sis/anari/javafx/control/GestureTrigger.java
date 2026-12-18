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

import javafx.event.EventType;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;


/**
 *
 * @author Johann Sorel
 */
public class GestureTrigger {

    public static final Object ANY_BUTTON_OR_KEY = null;

    private static enum Type {
        MOUSE,
        KEY,
        SCROLL
    }
    private final Type triggerType;

    private final KeyCode keyboardCodePoint;
    private final EventType<KeyEvent> keyboardEventType;

    private final MouseButton mouseButton;
    private final EventType<? extends MouseEvent> mouseEventType;

    private final boolean isInstant;

    /**
     *
     * @param triggerType
     * @param keyboardCodePoint
     * @param keyboardEventType
     * @param mouseButton
     * @param mouseEventType
     * @param scrollEventType
     * @param instant indicate the event be executed when it happens only, no repetition
     */
    protected GestureTrigger(Type triggerType,
            KeyCode keyboardCodePoint, EventType<KeyEvent> keyboardEventType,
            MouseButton mouseButton, EventType<? extends MouseEvent> mouseEventType,
            EventType<? extends ScrollEvent> scrollEventType,
            boolean instant) {
        this.triggerType = triggerType;
        this.keyboardCodePoint = keyboardCodePoint;
        this.keyboardEventType = keyboardEventType;
        this.mouseButton = mouseButton;
        this.mouseEventType = mouseEventType;
        this.isInstant = instant;
    }

    public boolean isInstant() {
        return isInstant;
    }

    public boolean evaluate(GestureState state) {

        if (triggerType == Type.KEY) {
            if (isInstant) {
                if (!(state.currentEvent instanceof KeyEvent)) return false;
                if (state.keyboardEventType != keyboardEventType) return false;
                if (keyboardCodePoint == ANY_BUTTON_OR_KEY) return true;
                return state.keyboardCode == keyboardCodePoint;
            } else {
                return state.keyboardPressedControls.contains(keyboardCodePoint);
            }

        } else if (triggerType == Type.MOUSE) {
            if (isInstant) {
                if (!(state.currentEvent instanceof MouseEvent)) return false;
                if (state.mouseEventType != mouseEventType) return false;
                if (mouseButton == ANY_BUTTON_OR_KEY) return true;
                return state.mouseButton == mouseButton;
            } else {
                return state.mousePressedKeys.contains(mouseButton);
            }
        } else if (triggerType == Type.SCROLL) {
            return state.wheelScroll != 0;
        }

        return false;
    }

    public static GestureTrigger createRepeatKeyTrigger(KeyCode keyboardCodePoint) {
        return createKeyTrigger(keyboardCodePoint, null, false);
    }

    public static GestureTrigger createInstantKeyTrigger(KeyCode keyboardCodePoint) {
        return createInstantKeyTrigger(keyboardCodePoint, KeyEvent.KEY_PRESSED);
    }

    public static GestureTrigger createInstantKeyTrigger(KeyCode keyboardCodePoint, EventType<KeyEvent> keyboardEventType) {
        return createKeyTrigger(keyboardCodePoint, keyboardEventType, true);
    }

    public static GestureTrigger createKeyTrigger(KeyCode keyboardCodePoint, EventType<KeyEvent> keyboardEventType, boolean instant) {
        return new GestureTrigger(Type.KEY,keyboardCodePoint, keyboardEventType, null, null, null, instant);
    }

    public static GestureTrigger createRepeatInstantMouseTrigger(MouseButton mouseButton) {
        return createMouseTrigger(mouseButton, MouseEvent.MOUSE_PRESSED, false);
    }

    public static GestureTrigger createInstantMouseTrigger(MouseButton mouseButton) {
        return createMouseTrigger(mouseButton, MouseEvent.MOUSE_PRESSED, true);
    }

    public static GestureTrigger createInstantMouseTrigger(MouseButton mouseButton, EventType<? extends MouseEvent> mouseEventType) {
        return createMouseTrigger(mouseButton, mouseEventType, true);
    }

    public static GestureTrigger createMouseTrigger(MouseButton mouseButton, EventType<? extends MouseEvent> mouseEventType, boolean instant) {
        return new GestureTrigger(Type.MOUSE, null, null,mouseButton,mouseEventType, null, instant);
    }

    public static GestureTrigger createScrollTrigger(EventType<? extends ScrollEvent> scrollEventType, boolean instant) {
        return new GestureTrigger(Type.SCROLL, null, null,null,null, scrollEventType, instant);
    }
}
