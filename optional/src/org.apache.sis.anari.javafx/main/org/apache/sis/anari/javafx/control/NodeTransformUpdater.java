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

import org.apache.sis.maths.Matrices;
import org.apache.sis.maths.Matrix3D;
import org.apache.sis.maths.ReadOnly;
import org.apache.sis.maths.Similarity3D;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.Vector3D;
import org.apache.sis.scene.SceneNode;
import org.apache.sis.anari.javafx.TimerState;


/**
 * Utility class to control a node movements.
 * For example once attached to a camera node it can be linked to mouse
 * and keyboard events to control navigation.
 *
 * @author Johann Sorel
 */
public class NodeTransformUpdater implements Updater {

    private final SceneNode node;
    private final Vector3D.Double up;
    private final Vector3D.Double right;
    private final boolean rightHanded;

    //diff
    private Vector3D.Double translation = new Vector3D.Double();
    private final Matrix3D rotation = new Matrix3D();

    public NodeTransformUpdater(SceneNode node, Vector3D.Double up, Vector3D.Double right) {
        this(node, up, right, true);
    }

    public NodeTransformUpdater(SceneNode node, Vector3D.Double up, Vector3D.Double right, boolean rightHanded) {
        this.node = node;
        this.up = up;
        this.right = right;
        this.rightHanded = rightHanded;
    }

    public Vector3D.Double getUp() {
        return up;
    }

    public Vector3D.Double getRight() {
        return right;
    }

    public Vector3D.Double getForward() {
        return getUp().cross(getRight()).normalize();
    }

    public void moveForward(float scale) {
        final Vector3D.Double forward = getForward();
        move(forward, scale);
    }

    public void moveBackward(float scale) {
        move(getForward().negate(), scale);
    }

    public void moveLeft(float scale) {
        move(getRight(), -scale);
    }

    public void moveRight(float scale) {
        move(getRight(), scale);
    }

    public void moveUp(float scale) {
        move(getUp(), scale);
    }

    public void moveDown(float scale) {
        move(getUp(), -scale);
    }

    public void move(Vector<?> direction, float scale) {
        translation = translation.add(direction.scale(scale));
    }

    public void rotate(Vector axis, float angle) {
        final double[][] rotMatrice = Matrices.createRotation3(angle, axis, null);
        final Matrix3D r = new Matrix3D(rotMatrice);

        r.multiply(rotation);
        rotation.set(r);
    }

    @Override
    public void update(TimerState context) {

        if (translation.isAll(0.0) && rotation.isIdentity()) return;

        final Similarity3D trs = node.getTransform();
        final ReadOnly.Matrix nodeRotation = trs.getRotation();

        double[] translation = nodeRotation.transform(this.translation.toArrayDouble(), null);

        trs.setRotation(nodeRotation.copy().multiply(this.rotation));
        trs.setTranslation(trs.getTranslation().add(new Vector3D.Double(translation)));

        //reset our diffs
        this.translation = new Vector3D.Double();
        this.rotation.setToIdentity();
    }

}
