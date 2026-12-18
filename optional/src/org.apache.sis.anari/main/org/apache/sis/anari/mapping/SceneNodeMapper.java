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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.sis.maths.Matrix4D;
import org.apache.sis.maths.Similarity3D;
import org.apache.sis.scene.Model;
import org.apache.sis.scene.SceneNode;
import org.apache.sis.anari.api.Instance;
import org.apache.sis.anari.api.Light;
import org.apache.sis.anari.api.Surface;
import org.apache.sis.anari.api.World;

/**
 * Top-level orchestrator converting a SIS {@link SceneNode} tree into an
 * ANARI {@link World}.
 *
 * Each node with a non-null {@link SceneNode#getModel() } becomes its own
 * ANARI Group (one per node, containing that node's surfaces) wrapped in an
 * {@link Instance.Transform} carrying the node's accumulated root-to-node
 * transform (via {@code Models.computeRootOtNodeTransform}, the same helper
 * already used by the existing {@code AnariRenderer} prototype). Each node
 * with a non-null {@link SceneNode#getLight() } is converted via
 * {@link LightMapper} using that same transform for placement. Callers may
 * additionally pass already-built ANARI {@link Light} objects (e.g. to add
 * lighting on top of a scene that defines none of its own).
 *
 * @author Johann Sorel
 */
public final class SceneNodeMapper {

    private SceneNodeMapper() {
    }

    /**
     * Convert the given scene tree into the given (uncommitted) world.
     *
     * @param state conversion state, tracks every created ANARI object
     * @param root root of the scene node tree
     * @param world target world, not committed by this method
     * @param externalLights additional already-built ANARI lights to add to
     * the world, on top of any {@link SceneNode#getLight() } found in the
     * tree. May be empty.
     */
    public static void map(AnariState state, SceneNode root, World world, List<Light> externalLights) throws Throwable {
        state.lights.addAll(externalLights);
        final List<Instance> worldInstances = new ArrayList<>();
        mapNode(state, root, worldInstances);
        state.toWorld(world, Collections.emptyList(), worldInstances, Collections.emptyList());
    }

    private static void mapNode(AnariState state, SceneNode node, List<Instance> worldInstances) throws Throwable {
        final Model model = node.getModel();
        if (model != null) {
            final List<Surface> nodeSurfaces = new ArrayList<>();
            for (org.apache.sis.scene.Surface surf : model.getComponents()) {
                nodeSurfaces.add(SurfaceMapper.map(state, surf));
            }

            final org.apache.sis.anari.api.Group group = state.toGroup(nodeSurfaces, Collections.emptyList());

            final Similarity3D rootToNode = Models.computeRootOtNodeTransform(node);
            final Instance.Transform instance = state.device.newInstance(Instance.SubType.TRANSFORM);
            instance.setTransform(TransformConversion.toColumnMajorMat4(rootToNode));
            instance.setGroup(group);
            instance.commit();

            state.track(state.instances, instance);
            worldInstances.add(instance);
        }

        final org.apache.sis.scene.light.Light light = node.getLight();
        if (light != null) {
            final Similarity3D rootToNode = Models.computeRootOtNodeTransform(node);
            LightMapper.map(state, light, rootToNode.toMatrix());
        }

        for (SceneNode child : node.getChildren()) {
            mapNode(state, child, worldInstances);
        }
    }

    /**
     * Find the first node in the tree carrying a non-null
     * {@link SceneNode#getCamera() } and convert it to a positioned ANARI
     * camera (projection via {@link CameraMapper} plus position/direction/up
     * derived from that node's world transform). Returns null if the tree
     * has no camera node.
     */
    public static org.apache.sis.anari.api.Camera findAndMapCamera(AnariState state, SceneNode root) throws Throwable {
        final SceneNode cameraNode = findCameraNode(root);
        if (cameraNode == null) {
            return null;
        }

        final org.apache.sis.anari.api.Camera camera = CameraMapper.map(state, cameraNode.getCamera());

        final Similarity3D rootToNode = Models.computeRootOtNodeTransform(cameraNode);
        final Matrix4D matrix = rootToNode.toMatrix();
        final float[] position = TransformConversion.transformPoint(matrix, 0, 0, 0);
        //glTF/ANARI camera convention: looks down local -Z, up is local +Y
        final float[] direction = TransformConversion.transformDirection(matrix, 0, 0, -1);
        final float[] up = TransformConversion.transformDirection(matrix, 0, 1, 0);

        camera.setPosition(position[0], position[1], position[2]);
        camera.setDirection(direction[0], direction[1], direction[2]);
        camera.setUp(up[0], up[1], up[2]);
        camera.commit();

        return camera;
    }

    private static SceneNode findCameraNode(SceneNode node) {
        if (node.getCamera() != null) {
            return node;
        }
        for (SceneNode child : node.getChildren()) {
            final SceneNode found = findCameraNode(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
