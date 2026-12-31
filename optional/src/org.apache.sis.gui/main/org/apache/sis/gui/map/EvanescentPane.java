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
package org.apache.sis.gui.map;

import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.transform.Affine;
import javafx.collections.ListChangeListener;
import org.opengis.referencing.operation.Matrix;
import org.apache.sis.referencing.operation.matrix.Matrices;


/**
 * A pane for evanescent shapes shown in a {@link MapCanvas}. The nodes in this pane should use
 * an animation such as {@link javafx.animation.FadeTransition} and be removed after a few seconds.
 *
 * <p>This pane is used when it is not worth to update the shapes coordinates after user's navigation
 * (zooms, pans, rotations) because those shapes will disappear soon anyway. Instead, a transform will
 * be set on the whole pane. That transform is recomputed by {@link MapCanvas} every time that this pane
 * is added in the canvas and every time that the coordinates of the canvas content change.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
final class EvanescentPane extends Pane implements ListChangeListener<Node> {
    /**
     * The object that created this pane.
     */
    final MapCanvas.StaticGraphics owner;

    /**
     * The transform for converting the coordinates of children of this pane to the coordinates
     * of children of {@link MapCanvas#floatingPane}. The children of this pane have coordinates
     * computed with the <i>objective to display</i> snapshot of the pane {@linkplain #owner},
     * while the {@link MapCanvas#floatingPane} children have coordinates computed with the
     * snapshot of the last {@link MapCanvas.Renderer} which have completed its rendering.
     */
    private final Affine transform;

    /**
     * Creates an initially empty pane with no shape and no transform.
     *
     * @param  owner  the object that created this pane.
     */
    private EvanescentPane(final MapCanvas.StaticGraphics owner) {
        this.owner = owner;
        setManaged(false);
        transform = new Affine();
        getTransforms().add(transform);
    }

    /**
     * Creates an initially empty pane with no shape.
     * The transform will be computed when the pane will be added in the canvas.
     *
     * @param  owner  the object that created this pane.
     * @return a new pane for the given owner.
     */
    static EvanescentPane create(final MapCanvas.StaticGraphics owner) {
        final var pane = new EvanescentPane(owner);
        pane.getChildren().addListener(pane);
        return pane;
    }

    /**
     * Invoked after the list of evanescent children changed.
     * If the first child has been added, adds this pane in the map canvas.
     * If the last child has been removed, removes this pane from the map canvas.
     */
    @Override
    public void onChanged(Change<? extends Node> change) {
        final boolean attached = (getParent() != null);
        if (getChildren().isEmpty() == attached) {
            owner.emptinessChanged(attached);
        }
    }

    /**
     * Sets the transform from this pane to the {@link MapCanvas#floatingPane} after the last successful rendering.
     *
     * @param  m  the transform to set.
     * @return whether given transform has been accepted.
     */
    final boolean setTransform(final Matrix m) {
        if (Matrices.isAffine(m)) {
            transform.setToTransform(m.getElement(0, 0), m.getElement(0, 1), m.getElement(0, 2),
                                     m.getElement(1, 0), m.getElement(1, 1), m.getElement(1, 2));
            return true;
        }
        return false;
    }
}
