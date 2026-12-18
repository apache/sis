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

import java.util.ArrayList;
import java.util.List;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.scene.SceneNode;
import org.apache.sis.anari.javafx.TimerState;


/**
 * Local space controller.
 * This can be used to create first person or plane like controllers.
 * Node controller responding to Z,Q,S,D and mouse to move node around.
 *
 * @author Johann Sorel
 */
public class FirstPersonUpdater extends NodeTransformUpdater {

    //variables
    private boolean enable = true;
    private double keySpeed = 1;
    private double mouseSpeed = 0.005;
    private double deltaTime = -1;
    private Vector<?> warpPosition = null;

    //current gesture state
    private final GestureState gestureState = new GestureState();
    private final List<GestureTask> gestureTasks = new ArrayList<>();

    public FirstPersonUpdater(SceneNode node, Vector3D.Double up, Vector3D.Double right) {
        super(node, up, right);
    }

    public void setEnable(boolean enable) {
        this.enable = enable;
    }

    public boolean isEnable() {
        return enable;
    }

    /**
     * Get pointer warp position.
     * Works ony if event source is a NewtFrame.
     *
     * On each mouse event the mouse position is reset to this coordinate.
     * This allow to avoid mouse hitting the frame borders.
     *
     * @return Vector can be null
     */
    public Vector<?> getWarpPointer() {
        return warpPosition;
    }

    public void setWarpPointer(Vector<?> autoWarp) {
        this.warpPosition = autoWarp;
    }

    /**
     *
     * @return keyboard speed, in unit/second
     */
    public double getKeySpeed() {
        return keySpeed;
    }

    public void setKeySpeed(double keySpeed) {
        this.keySpeed = keySpeed;
    }

    /**
     *
     * @return mouse move speed, in radian/pixel
     */
    public double getMouseSpeed() {
        return mouseSpeed;
    }

    public void setMouseSpeed(double mouseSpeed) {
        this.mouseSpeed = mouseSpeed;
    }


    /**
     * Create a flying control with default controls.
     * Similar to what would be used for a plane or spaceship game.
     *
     * @return LocalController
     */
    public FirstPersonUpdater configureFlyingControls() {
        gestureTasks.clear();
        gestureTasks.add(new MoveForward("Forward",GestureTrigger.createRepeatKeyTrigger(KeyCode.Z)));
        gestureTasks.add(new MoveBackward("Backward",GestureTrigger.createRepeatKeyTrigger(KeyCode.S)));
        gestureTasks.add(new MoveLeft("Left",GestureTrigger.createRepeatKeyTrigger(KeyCode.Q)));
        gestureTasks.add(new MoveRight("Right",GestureTrigger.createRepeatKeyTrigger(KeyCode.D)));
        gestureTasks.add(new MoveUp("Up",GestureTrigger.createRepeatKeyTrigger(KeyCode.R)));
        gestureTasks.add(new MoveDown("Down",GestureTrigger.createRepeatKeyTrigger(KeyCode.F)));
        gestureTasks.add(new RotateHorizontal("Rotate H",GestureTrigger.createMouseTrigger(MouseButton.PRIMARY,MouseEvent.MOUSE_DRAGGED,true)));
        gestureTasks.add(new RotateVertical("Rotate V",GestureTrigger.createMouseTrigger(MouseButton.PRIMARY,MouseEvent.MOUSE_DRAGGED,true)));
        gestureTasks.add(new RotateRoll("Roll",GestureTrigger.createMouseTrigger(MouseButton.MIDDLE,MouseEvent.MOUSE_DRAGGED,true)));
        return this;
    }

    /**
     * Create a first person control with default controls.
     * Similar to what would be used for a first person shooter game.
     *
     * @return LocalController
     */
    public FirstPersonUpdater configureFirstPersonControls() {
        gestureTasks.clear();
        gestureTasks.add(new MoveForward("Forward",GestureTrigger.createRepeatKeyTrigger(KeyCode.Z)));
        gestureTasks.add(new MoveBackward("Backward",GestureTrigger.createRepeatKeyTrigger(KeyCode.S)));
        gestureTasks.add(new MoveLeft("Left",GestureTrigger.createRepeatKeyTrigger(KeyCode.Q)));
        gestureTasks.add(new MoveRight("Right",GestureTrigger.createRepeatKeyTrigger(KeyCode.D)));
        gestureTasks.add(new RotateHorizontal("Rotate H",GestureTrigger.createMouseTrigger(MouseButton.PRIMARY,MouseEvent.MOUSE_MOVED,false)));
        gestureTasks.add(new RotateVertical("Rotate V",GestureTrigger.createMouseTrigger(MouseButton.PRIMARY,MouseEvent.MOUSE_MOVED,false)));
        return this;
    }

    /**
     * Live sequence of GestureTasks.
     *
     * @return Sequence of GestureTask.
     */
    public List<GestureTask> getGestureTasks() {
        return gestureTasks;
    }

    /**
     * Difference time with previous event.
     * @returndiff time in seconds
     */
    public double getDeltaTime() {
        return deltaTime;
    }

    @Override
    public void update(TimerState context) {
        if (!enable) return;
        deltaTime = context.getDiffTimeSecond();

        synchronized (gestureState) {
            gestureState.update(null);
            for (int i=0,n=gestureTasks.size();i<n;i++) {
                final GestureTask task = (GestureTask) gestureTasks.get(i);
                //execute controls which do not requiere instantanous operations
                if (!task.getTrigger().isInstant()) {
                    final GestureTrigger trigger = task.getTrigger();
                    if (trigger.evaluate(gestureState)) {
                        task.execute(gestureState, this);
                    }
                }
            }
        }

        super.update(context); //To change body of generated methods, choose Tools | Templates.
    }



    public void receiveEvent(InputEvent event) {
        if (!enable) return;
        if (event.isConsumed()) return;

        synchronized (gestureState) {
            gestureState.update(event);
            for (int i=0,n=gestureTasks.size();i<n;i++) {
                final GestureTask task = (GestureTask) gestureTasks.get(i);
                //execute controls which requiere instantanous operations
                if (task.getTrigger().isInstant()) {
                    final GestureTrigger trigger = task.getTrigger();
                    if (trigger.evaluate(gestureState)) {
                        task.execute(gestureState, this);
                    }
                }
            }

            //warp pointer if requested
            if (warpPosition!=null) {
//                if (source instanceof NewtFrame) {
//                    ((NewtFrame) source).glWindow.warpPointer((int) warpPosition.getX(), (int) warpPosition.getY());
//                    gestureState.mouseWarped(warpPosition.getX(), warpPosition.getY());
//                }
            }

        }
    }

    public abstract static class GestureTask {

        protected GestureTrigger trigger;
        protected String name = "";

        public GestureTask() {}

        public GestureTask(GestureTrigger trigger) {
            this.trigger = trigger;
        }

        public GestureTask(String name,GestureTrigger trigger) {
            this.name = name;
            this.trigger = trigger;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public GestureTrigger getTrigger() {
            return trigger;
        }

        public void setTrigger(GestureTrigger trigger) {
            this.trigger = trigger;
        }

        public abstract void execute(GestureState state, FirstPersonUpdater control);

    }

    public static class MoveForward extends GestureTask{
        public MoveForward() {}
        public MoveForward(GestureTrigger trigger) {super(trigger);}
        public MoveForward(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final float scale = (float) (control.keySpeed*control.deltaTime);
            control.moveForward(scale);
        }
    }

    public static class MoveBackward extends GestureTask{
        public MoveBackward() {}
        public MoveBackward(GestureTrigger trigger) {super(trigger);}
        public MoveBackward(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final float scale = (float) (control.keySpeed*control.deltaTime);
            control.moveBackward(scale);
        }
    }

    public static class MoveLeft extends GestureTask{
        public MoveLeft() {}
        public MoveLeft(GestureTrigger trigger) {super(trigger);}
        public MoveLeft(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final float scale = (float) (control.keySpeed*control.deltaTime);
            control.moveLeft(scale);
        }
    }

    public static class MoveRight extends GestureTask{
        public MoveRight() {}
        public MoveRight(GestureTrigger trigger) {super(trigger);}
        public MoveRight(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final float scale = (float) (control.keySpeed*control.deltaTime);
            control.moveRight(scale);
        }
    }

    public static class MoveUp extends GestureTask{
        public MoveUp() {}
        public MoveUp(GestureTrigger trigger) {super(trigger);}
        public MoveUp(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final float scale = (float) (control.keySpeed*control.deltaTime);
            control.moveUp(scale);
        }
    }

    public static class MoveDown extends GestureTask{
        public MoveDown() {}
        public MoveDown(GestureTrigger trigger) {super(trigger);}
        public MoveDown(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final float scale = (float) (control.keySpeed*control.deltaTime);
            control.moveDown(scale);
        }
    }

    public static class RotateHorizontal extends GestureTask{
        public RotateHorizontal() {}
        public RotateHorizontal(GestureTrigger trigger) {super(trigger);}
        public RotateHorizontal(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final double horizontalAngle = control.mouseSpeed * -state.mouseDiffX;
            control.rotate(control.getUp(), (float) horizontalAngle);
        }
    }

    public static class RotateVertical extends GestureTask{
        public RotateVertical() {}
        public RotateVertical(GestureTrigger trigger) {super(trigger);}
        public RotateVertical(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final double verticalAngle = control.mouseSpeed * -state.mouseDiffY;
            control.rotate(control.getRight(), (float) verticalAngle);
        }
    }

    public static class RotateRoll extends GestureTask{
        public RotateRoll() {}
        public RotateRoll(GestureTrigger trigger) {super(trigger);}
        public RotateRoll(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, FirstPersonUpdater control) {
            final double horizontalAngle = control.mouseSpeed * -state.mouseDiffX;
            control.rotate(control.getForward(), -(float) horizontalAngle);
        }
    }

}
