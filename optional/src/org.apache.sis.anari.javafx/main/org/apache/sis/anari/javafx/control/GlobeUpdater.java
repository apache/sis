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
import javafx.event.Event;
import javafx.scene.input.InputEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import org.apache.sis.anari.mapping.Models;
import org.apache.sis.maths.Affine3D;
import org.apache.sis.maths.Affines;
import org.apache.sis.maths.Matrices;
import org.apache.sis.maths.Matrix3D;
import org.apache.sis.maths.ReadOnly;
import org.apache.sis.maths.Similarity3D;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.scene.SceneNode;
import org.apache.sis.anari.javafx.TimerState;


/**
 * Controller orbiting around a given target.
 *
 * @author Johann Sorel
 */
public class GlobeUpdater implements Updater {

    private static final double EPSILON = 1e-12;

    //variables
    private boolean enable = true;
    private final Vector3D.Double up;
    private final Vector3D.Double right;
    private final SceneNode mover;
    private final SceneNode target;
    private final boolean rightHanded;
    private final double mouseSpeed = 0.005;
    private Vector<?> warpPosition = null;

    //mouse wheel variables
    private float pushpull = 0;

    //constraints
    private double mindistance = 0.1;
    private double maxdistance = Double.MAX_VALUE;
    private boolean linear = false;
    private double step = 0.3;

    //state
    private float distance = 1;
    private double horizontalAngle = 0.0f;
    private double verticalAngle = 0.0f;
    private double rollAngle = 0.0f;

    //moving target controls
    private double dragX = 0;
    private double dragY = 0;


    //current gesture state
    private final GestureState gestureState = new GestureState();
    private final List<GestureTask> gestureTasks = new ArrayList<>();

    /**
     * Create a right handed orbit camera with default up(0,1,0) and right(1,0,0) axis.
     *
     * @param mover
     * @param target node to focus on
     */
    public GlobeUpdater(SceneNode mover, SceneNode target) {
        this(new Vector3D.Double(0, 1, 0), new Vector3D.Double(1, 0, 0),mover,target,true);
    }

    /**
     * Create a right handed orbit camera.
     *
     * @param up upward direction
     * @param right right direction
     * @param mover
     * @param target node to focus on
     */
    public GlobeUpdater(Vector3D.Double up, Vector3D.Double right, SceneNode mover, SceneNode target) {
        this(up,right,mover,target,true);
    }

    /**
     * Create an orbit camera.
     *
     * @param up upward direction
     * @param right right direction
     * @param target node to focus on
     * @param rightHanded true for right handed coordinate system, false for leftHanded.
     */
    public GlobeUpdater(Vector3D.Double up, Vector3D.Double right, SceneNode mover, SceneNode target, boolean rightHanded) {
        this.up = up;
        this.right = right;
        this.mover = mover;
        this.target = target;
        this.rightHanded = rightHanded;
    }

    private Vector3D.Double getForward() {
        return up.cross(right).normalize();
    }

    public boolean isEnable() {
        return enable;
    }

    public void setEnable(boolean enable) {
        this.enable = enable;
    }

    /**
     * Configure a default orbit controller.
     * @return
     */
    public GlobeUpdater configureDefault() {
        gestureTasks.clear();
        gestureTasks.add(new Move("Drag",GestureTrigger.createInstantMouseTrigger(MouseButton.SECONDARY, MouseEvent.MOUSE_DRAGGED)));
        gestureTasks.add(new RotateHorizontal("Rotate H",GestureTrigger.createInstantMouseTrigger(MouseButton.PRIMARY, MouseEvent.MOUSE_DRAGGED)));
        gestureTasks.add(new RotateVertical("Rotate V",GestureTrigger.createInstantMouseTrigger(MouseButton.PRIMARY, MouseEvent.MOUSE_DRAGGED)));
        gestureTasks.add(new RotateRoll("Roll",GestureTrigger.createInstantMouseTrigger(MouseButton.MIDDLE, MouseEvent.MOUSE_DRAGGED)));
        gestureTasks.add(new Distance("Distance",GestureTrigger.createScrollTrigger(ScrollEvent.SCROLL, true)));
//        gestureTasks.add(new PushPull("Push/Pull",GestureTrigger.createInstantMouseTrigger(MouseButton.SECONDARY, MouseEvent.TYPE_WHEEL)));
        return this;
    }

    public List<GestureTask> getGestureTasks() {
        return gestureTasks;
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
     * Get distance from target.
     * @return float, distance.
     */
    public float getDistance() {
        return distance;
    }

    /**
     * Set distance from target.
     * @param distance
     */
    public void setDistance(float distance) {
        this.distance = distance;
    }

    /**
     * Get horizontal angle.
     * @return horizontal angle in Radians
     */
    public double getHorizontalAngle() {
        return horizontalAngle;
    }

    /**
     * Set horizontal angle.
     * @param horizontalAngle in Radians
     */
    public void setHorizontalAngle(double horizontalAngle) {
        this.horizontalAngle = horizontalAngle;
    }

    /**
     * Get vertical angle.
     * @return horizontal angle in Radians
     */
    public double getVerticalAngle() {
        return verticalAngle;
    }

    /**
     * Set vertical angle.
     * @param verticalAngle in Radians
     */
    public void setVerticalAngle(double verticalAngle) {
        this.verticalAngle = verticalAngle;
    }

    /**
     * Get roll angle.
     * @return roll angle
     */
    public double getRollAngle() {
        return rollAngle;
    }

    /**
     * Set roll angle.
     * @param rollAngle
     */
    public void setRollAngle(double rollAngle) {
        this.rollAngle = rollAngle;
    }

    /**
     * Get minimum camera distance to target.
     * @return minimum camera distance
     */
    public double getMinDistance() {
        return mindistance;
    }

    /**
     * Set minimum camera distance to target
     * @param mindistance minimum camera distance
     */
    public void setMinDistance(double mindistance) {
        this.mindistance = mindistance;
    }

    /**
     * Get maximum camera distance to target.
     * @return maximum camera distance
     */
    public double getMaxDistance() {
        return maxdistance;
    }

    /**
     * Set maximum camera distance to target
     * @param maxdistance maximum camera distance
     */
    public void setMaxDistance(double maxdistance) {
        this.maxdistance = maxdistance;
    }

    /**
     * When zooming In/Out, indicate if the step value
     * is linear or relative to current distance.
     * If not linear, the distance value must be in range [0..1]
     * @return true if linear
     */
    public boolean isLinear() {
        return linear;
    }

    /**
     * Set camera distance calculation type.
     * @param linear true for linear, false for proportional
     */
    public void setLinear(boolean linear) {
        this.linear = linear;
    }

    /**
     * Get step used when zooming In/Out.
     * @return step
     */
    public double getStep() {
        return step;
    }

    /**
     * Set step used when zooming In/Out.
     * @param step
     */
    public void setStep(double step) {
        this.step = step;
    }

    public void update(TimerState context) {
        if (!enable) return;
        if (rightHanded) {
            updateRightHanded(context);
        } else {
            updateLeftHanded(context);
        }
    }

    private void updateRightHanded(TimerState context) {
        checkConstraints();
//
//
//        //rotation with expected 'forward' direction
//        final Matrix3 rot3 = Matrix3.createRotation(new Vector(1, 0, 0), getForward());
//        Matrices.roundZeros(rot3.getValues(), EPSILON);
//        final Matrix4 rotateMatrix = new Matrix4().setToIdentity();
//        rotateMatrix.set(rot3);
//
//        final Matrix4 orbitMatrix = Matrix4.focusedOrbit(verticalAngle,horizontalAngle, rollAngle, distance);
//        orbitMatrix.localMultiply(rotateMatrix);
//
//        //convert to world space
//        orbitMatrix.localInvert();
//        orbitMatrix.localMultiply(target.getRootToNodeSpace());
//        node.setRootToNodeSpace(orbitMatrix);
//
//        //calculate the target x/y move
//        if (dragX != 0 || dragY != 0) {
//            final NodeTransform trs = node.getNodeTransform();
//            final Matrix rot = trs.getRotation();
//            final Vector dx = (Vector) rot.transform(right, new Vector(3));
//            final Vector dy = (Vector) rot.transform(up, new Vector(3));
//            final Vector targetTrs = target.getNodeTransform().getTranslation();
//            targetTrs.localAdd(dx.scale(dragX));
//            targetTrs.localAdd(dy.scale(dragY));
//            target.getNodeTransform().notifyChanged();
//            dragX = 0;
//            dragY = 0;
//        }
//
//


        //calculate rotation matrix
        final Affine3D mh = new Affine3D().setToRotation(-horizontalAngle, up);
        final Affine3D mv = new Affine3D().setToRotation(-verticalAngle, right);
        mh.multiply(mv);


        //calculate translation
        final Vector<?> forward = Affines.transformNormal(mh, up.cross(right).scale(-1)).normalize();
        final Vector<?> translation = forward.scale(distance);

        //calculate roll matrix
        final Affine3D mr = new Affine3D().setToRotation(rollAngle, forward);
        mr.multiply(mh);

        //calculate node to chidl matrix
        final Affine3D nodeToChild = new Affine3D();
        nodeToChild.multiply(mr);
        nodeToChild.setCol(3, translation.toArrayDouble());


        if (target==mover.getParent()) {
            //simplify maths, modify the node transform directly
            mover.getTransform().setRotation(mr.toMatrix());
            mover.getTransform().setTranslation(translation);
        } else {
            //TODO : bugged
            throw new UnsupportedOperationException();
//            final Affine targetrtn = target.getRootToNodeSpace();
//            nodeToChild.localMultiply(targetrtn);
//            mover.setRootToNodeSpace(nodeToChild);
        }


        //calculate the target x/y move
        if (dragX != 0 || dragY != 0) {
            final Affine3D trs = mr;
            final Vector<?> dx = Affines.transformNormal(trs, right);
            final Vector<?> dy = Affines.transformNormal(trs, up);
            final Vector<?> targetTrs = target.getTransform().getTranslation()
                    .add(dx.scale(dragX))
                    .add(dy.scale(dragY));
            target.getTransform().setTranslation(targetTrs);
            dragX = 0;
            dragY = 0;
        }


//        //calculate the target position
//        final Matrix targetwtn = target.getNodeToRootSpace();
//        final Tuple np = targetwtn.transform(new Vector(0,0,0), 1);
//        Tuple v = new Vector(0, 0, distance);
//        v = mh.transform(v);
//        final Vector position = new Vector(v);
//        position.localAdd(np);
//
//        //calculate roll matrix
//        final Vector forward = up.cross(right, null)
//        mh.transform(forward, forward);
//        forward.localNormalize();
//        final Matrix3 mr = new Matrix3();
//        Matrices.createRotation3(rollAngle, forward, mr.getValues());
//        mr.localMultiply(mh);
//
//        //update the node transform
//        final NodeTransform trs = node.getNodeTransform();
//        trs.getTranslation().set(position);
//        trs.getRotation().set(mr);
//        trs.notifyChanged();
//
//
//        //calculate the target x/y move
//        if (dragX != 0 || dragY != 0) {
//            final Matrix rot = trs.getRotation();
//            final Vector dx = (Vector) rot.transform(right, new Vector(3));
//            final Vector dy = (Vector) rot.transform(up, new Vector(3));
//            final Vector targetTrs = target.getNodeTransform().getTranslation();
//            targetTrs.localAdd(dx.scale(dragX));
//            targetTrs.localAdd(dy.scale(dragY));
//            target.getNodeTransform().notifyChanged();
//            dragX = 0;
//            dragY = 0;
//        }
//
//        //calculate the targer push/pull move
//        if (pushpull!=0) {
//            final Vector targetTrs = target.getNodeTransform().getTranslation();
//            targetTrs.localAdd(forward.scale(pushpull));
//            target.getNodeTransform().notifyChanged();
//            pushpull = 0;
//        }



//
//        //calculate rotation matrix
//        final Matrix3 mh = Matrix3.createRotation3(-horizontalAngle, up);
//        final Matrix3 mv = Matrix3.createRotation3(-verticalAngle, right);
//        mh.localMultiply(mv);
//
//        //calculate the target position
//        final Matrix targetwtn = target.getNodeToRootSpace();
//        final Tuple np = targetwtn.transform(new Vector(0,0,0), 1);
//        Tuple v = new Vector(0, 0, distance);
//        v = mh.transform(v);
//        final Vector position = new Vector(v);
//        position.localAdd(np);
//
//        //calculate roll matrix
//        final Vector forward = new Vector(0,0,1);
//        mh.transform(forward, forward);
//        forward.localNormalize();
//        final Matrix3 mr = new Matrix3();
//        Matrices.createRotation3(rollAngle, forward, mr.getValues());
//        mr.localMultiply(mh);
//
//        //update the node transform
//        final NodeTransform trs = node.getNodeTransform();
//        trs.getTranslation().set(position);
//        trs.getRotation().set(mr);
//        trs.notifyChanged();
//
//
//        //calculate the target x/y move
//        if (dragX != 0 || dragY != 0) {
//            final Matrix rot = trs.getRotation();
//            final Vector dx = (Vector) rot.transform(right, new Vector(3));
//            final Vector dy = (Vector) rot.transform(up, new Vector(3));
//            final Vector targetTrs = target.getNodeTransform().getTranslation();
//            targetTrs.localAdd(dx.scale(dragX));
//            targetTrs.localAdd(dy.scale(dragY));
//            target.getNodeTransform().notifyChanged();
//            dragX = 0;
//            dragY = 0;
//        }
//
//        //calculate the targer push/pull move
//        if (pushpull!=0) {
//            final Vector targetTrs = target.getNodeTransform().getTranslation();
//            targetTrs.localAdd(forward.scale(pushpull));
//            target.getNodeTransform().notifyChanged();
//            pushpull = 0;
//        }

    }

    private void updateLeftHanded(TimerState context) {
        checkConstraints();
        //calculate rotation matrix
        final Matrix3D mh = new Matrix3D(Matrices.createRotation3(horizontalAngle, up, null));
        final Matrix3D mv = new Matrix3D(Matrices.createRotation3(verticalAngle, right, null));
        mh.multiply(mv);

        //calculate the camera position
        Affine3D targetwtn = Models.computeRootOtNodeTransform(target).toAffine().invert();
//        final Affine targetwtn = target.getNodeToRootSpace();
        final Vector<?> np = targetwtn.transform(new Vector3D.Double(0,0,0));
        final Vector<?> position = mh.transform(new Vector3D.Double(0, 0, -distance)).add(np);

        //calculate roll matrix
        final Vector<?> forward = mh.transform(new Vector3D.Double(0,0,1)).normalize();
        final Matrix3D mr = new Matrix3D(Matrices.createRotation3(rollAngle, forward, null));
        mr.multiply(mh);

        //update the node transform
        final Similarity3D trs = mover.getTransform();
        trs.setTranslation(position);
        trs.setRotation(mr);


        //calculate the target movement
        if (dragX != 0 || dragY != 0) {
            final ReadOnly.Matrix<?> rot = trs.getRotation();
            final Vector<?> dx = rot.transform(right);
            final Vector<?> dy = rot.transform(up);
            final Vector<?> targetTrs = target.getTransform().getTranslation()
                    .add(dx.scale(dragX))
                    .add(dy.scale(dragY));
            target.getTransform().setTranslation(targetTrs);
            dragX = 0;
            dragY = 0;
        }

    }

    public void receiveEvent(InputEvent event) {
        if (!enable) return;
        if (event.isConsumed()) return;

        gestureState.update(event);

        for (int i = 0, n = gestureTasks.size(); i < n; i++) {
            final GestureTask task = gestureTasks.get(i);
            final GestureTrigger trigger = task.getTrigger();
            if (trigger.evaluate(gestureState)) {
                task.execute(gestureState, this);
            }
        }

        //warp pointer if requested
        if (warpPosition!=null) {
//            if (source instanceof NewtFrame) {
//                ((NewtFrame) source).glWindow.warpPointer((int) warpPosition.getX(), (int) warpPosition.getY());
//                gestureState.mouseWarped(warpPosition.getX(), warpPosition.getY());
//            }
        }

    }

    private void checkConstraints() {
        if (distance < mindistance) {
            distance = (float) mindistance;
        } else if (distance > maxdistance) {
            distance = (float) maxdistance;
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

        public abstract void execute(GestureState state, GlobeUpdater control);

    }

    public static class RotateHorizontal extends GestureTask{
        public RotateHorizontal() {}
        public RotateHorizontal(GestureTrigger trigger) {super(trigger);}
        public RotateHorizontal(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, GlobeUpdater control) {
            control.horizontalAngle += control.mouseSpeed * state.mouseDiffX;
        }
    }

    public static class RotateVertical extends GestureTask{
        public RotateVertical() {}
        public RotateVertical(GestureTrigger trigger) {super(trigger);}
        public RotateVertical(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, GlobeUpdater control) {
            control.verticalAngle += control.mouseSpeed * state.mouseDiffY;
        }
    }

    public static class RotateRoll extends GestureTask{
        public RotateRoll() {}
        public RotateRoll(GestureTrigger trigger) {super(trigger);}
        public RotateRoll(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, GlobeUpdater control) {
            control.rollAngle -= control.mouseSpeed * state.mouseDiffX;
        }
    }

    public static class Move extends GestureTask{
        public Move() {}
        public Move(GestureTrigger trigger) {super(trigger);}
        public Move(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, GlobeUpdater control) {
            control.dragX += control.mouseSpeed * state.mouseDiffX * control.distance;
            control.dragY -= control.mouseSpeed * state.mouseDiffY * control.distance;
        }
    }

    public static class Distance extends GestureTask{
        public Distance() {}
        public Distance(GestureTrigger trigger) {super(trigger);}
        public Distance(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, GlobeUpdater control) {
            double d = state.wheelScroll * control.step;
            if (!control.linear) d *= control.distance;
            //change distance to target
            control.distance -= d;
        }
    }

    public static class PushPull extends GestureTask{
        public PushPull() {}
        public PushPull(GestureTrigger trigger) {super(trigger);}
        public PushPull(String name, GestureTrigger trigger) {super(name,trigger);}
        public void execute(GestureState state, GlobeUpdater control) {
            double d = state.wheelScroll * control.step;
            if (!control.linear) d *= control.distance;
            //push or pull target
            control.pushpull -= d;
        }
    }

}
