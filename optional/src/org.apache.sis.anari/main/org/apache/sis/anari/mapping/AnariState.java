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

import java.lang.foreign.Arena;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.api.Array1D;
import org.apache.sis.anari.api.Camera;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Group;
import org.apache.sis.anari.api.Instance;
import org.apache.sis.anari.api.Light;
import org.apache.sis.anari.api.Material;
import org.apache.sis.anari.api.Sampler;
import org.apache.sis.anari.api.Surface;
import org.apache.sis.anari.api.Volume;
import org.apache.sis.anari.api.World;

/**
 * Tracks every long-lived ANARI object created while converting a SIS scene
 * model, so that {@link #unload()} can release all of them at once.
 *
 * Geometries and the raw Array1D/Array2D buffers backing them are considered
 * transient: they are created, committed into their parent object and
 * released immediately by the mapper that builds them (the device keeps an
 * internal reference once committed), so they are not tracked here.
 * Materials and samplers however are cached by source-object identity (a
 * {@link org.apache.sis.scene.Material}/
 * {@link org.apache.sis.scene.Texture} may be referenced by
 * several surfaces) and therefore must stay alive until {@link #unload()}.
 *
 * @author Johann Sorel
 */
public final class AnariState {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.mapping");

    public final Device device;

    /**
     * Backs any raw pixel buffer shared with ANARI (texture images), since
     * shared arrays are created with no deleter and the application arena
     * must outlive them. Closed by {@link #unload()}.
     */
    public final Arena arena = Arena.ofShared();

    /*
     * These lists are pure release-tracking bookkeeping: every surface,
     * instance and group created anywhere in the scene tree is appended here
     * so unload() can release it, regardless of which Group/World it was
     * actually wired into. They are never read back to build an ANARI
     * Array1D - toGroup()/toWorld() below take the *actual* per-group/
     * per-world member lists as explicit parameters, since a single
     * conversion creates many groups (one per SceneNode with a Model), each
     * with its own distinct surface subset.
     */
    public final List<Material> materials = new ArrayList<>();
    public final List<Sampler> samplers = new ArrayList<>();
    public final List<Surface> surfaces = new ArrayList<>();
    public final List<Camera> cameras = new ArrayList<>();
    public final List<Instance> instances = new ArrayList<>();
    public final List<Group> groups = new ArrayList<>();
    public final List<Volume> volumes = new ArrayList<>();

    /**
     * Caller-supplied ANARI lights to merge into the world (see
     * {@link #toWorld(World, List, List, List) }) - the SIS scene model has
     * no light concept to convert from, so lights only ever come from here.
     * Tracked for release like everything else.
     */
    public final List<Light> lights = new ArrayList<>();

    final Map<org.apache.sis.scene.material.Material, Material> materialCache = new IdentityHashMap<>();
    /** Samplers of the color textures, sRGB encoded. */
    final Map<org.apache.sis.scene.Texture, Sampler> textureCache = new IdentityHashMap<>();
    /** Samplers of the data textures (normals, occlusion...), linear values. */
    final Map<org.apache.sis.scene.Texture, Sampler> linearTextureCache = new IdentityHashMap<>();
    /** Samplers of the color textures multiplied by a color factor, by texture then by factor (r,g,b). */
    final Map<org.apache.sis.scene.Texture, Map<List<Float>, Sampler>> tintedTextureCache = new IdentityHashMap<>();
    /** Samplers of the data textures with transformed values, by texture then by transform and offset. */
    final Map<org.apache.sis.scene.Texture, Map<List<Float>, Sampler>> transformedTextureCache = new IdentityHashMap<>();

    /** What the device can render, queried on first use. */
    private DeviceCapabilities capabilities;

    public AnariState(Device device) {
        this.device = device;
    }

    /**
     * @param device the device
     * @param capabilities what the device can render, queried from the device on first use if null
     */
    public AnariState(Device device, DeviceCapabilities capabilities) {
        this.device = device;
        this.capabilities = capabilities;
    }

    /**
     * What the device can render : the mappers adapt the materials and geometries to it.
     * Queried on first use, must be called from the thread using the device.
     */
    public synchronized DeviceCapabilities capabilities() {
        if (capabilities == null) {
            capabilities = (device == null) ? DeviceCapabilities.all() : DeviceCapabilities.query(device);
        }
        return capabilities;
    }

    /**
     * Add given object in given list and return it, for one-line
     * create-and-track call sites.
     */
    public <T> T track(List<T> list, T obj) {
        list.add(obj);
        return obj;
    }

    /**
     * Remove given object from given list and return it. The caller becomes
     * responsible for releasing it, this is used by objects with a shorter
     * life than this state, like streamed tiles.
     */
    public <T> T untrack(List<T> list, T obj) {
        list.remove(obj);
        return obj;
    }

    /**
     * Release the ANARI material mapped from given SIS material, if any.
     * Used by objects with a shorter life than this state, like streamed tiles.
     * Textures used by the material are not released, see {@link #release(org.apache.sis.scene.Texture)}.
     */
    public void release(org.apache.sis.scene.material.Material material) {
        final Material mapped = materialCache.remove(material);
        if (mapped != null) {
            materials.remove(mapped);
            release(mapped);
        }
    }

    /**
     * Release the ANARI sampler mapped from given SIS texture, if any.
     */
    public void release(org.apache.sis.scene.Texture texture) {
        for (Map<org.apache.sis.scene.Texture, Sampler> cache : List.of(textureCache, linearTextureCache)) {
            final Sampler mapped = cache.remove(texture);
            if (mapped != null) {
                samplers.remove(mapped);
                release(mapped);
            }
        }
        for (Map<org.apache.sis.scene.Texture, Map<List<Float>, Sampler>> cache : List.of(tintedTextureCache, transformedTextureCache)) {
            final Map<List<Float>, Sampler> variants = cache.remove(texture);
            if (variants != null) {
                for (Sampler mapped : variants.values()) {
                    samplers.remove(mapped);
                    release(mapped);
                }
            }
        }
    }

    private static void release(org.apache.sis.anari.api.Object<?> obj) {
        try {
            obj.release();
        } catch (Throwable ex) {
            LOGGER.log(Level.WARNING, "Failed to release ANARI object " + obj, ex);
        }
    }

    /**
     * Build a new group containing exactly the given surfaces/volumes
     * (groups cannot hold instances or lights directly, only worlds can),
     * commit it, and track it for release.
     */
    public Group toGroup(List<Surface> groupSurfaces, List<Volume> groupVolumes) throws Throwable {
        final Group group = device.newGroup();
        setArray(group, "surface", groupSurfaces, DataType.SURFACE);
        setArray(group, "volume", groupVolumes, DataType.VOLUME);
        group.commit();
        return track(groups, group);
    }

    /**
     * Set the given surfaces/instances/volumes plus this state's
     * caller-supplied {@link #lights} on the given world.
     */
    public void toWorld(World world, List<Surface> worldSurfaces, List<Instance> worldInstances, List<Volume> worldVolumes) throws Throwable {
        setArray(world, "surface", worldSurfaces, DataType.SURFACE);
        setArray(world, "light", lights, DataType.LIGHT);
        setArray(world, "instance", worldInstances, DataType.INSTANCE);
        setArray(world, "volume", worldVolumes, DataType.VOLUME);
    }

    /**
     * Set an array of object handles on a parameter, or unset the parameter when the list is empty :
     * an ANARI array can not be empty.
     *
     * @param target object receiving the parameter
     * @param name parameter name
     * @param objects objects of the array
     * @param type handle type of the array elements
     */
    private void setArray(org.apache.sis.anari.api.Object<?> target, String name,
            List<? extends org.apache.sis.anari.api.Object> objects, DataType type) throws Throwable {
        if (objects.isEmpty()) {
            target.unset(name);
            return;
        }
        final Array1D array = device.newArray1D(objects, type);
        try {
            target.setObject(name, DataType.ARRAY1D, array);
        } finally {
            array.release();
        }
    }

    /**
     * Release every ANARI object tracked by this state. Safe to call more
     * than once (subsequent calls are no-ops, lists are cleared after release).
     * A failure releasing one object does not prevent the others from being
     * released.
     */
    public void unload() {
        release(instances);
        release(groups);
        release(surfaces);
        release(volumes);
        release(lights);
        release(cameras);
        release(materials);
        release(samplers);
        materialCache.clear();
        textureCache.clear();
        linearTextureCache.clear();
        tintedTextureCache.clear();
        transformedTextureCache.clear();
        //safe to call more than once
        if (arena.scope().isAlive()) {
            arena.close();
        }
    }

    private void release(List<? extends org.apache.sis.anari.api.Object> list) {
        for (org.apache.sis.anari.api.Object obj : list) {
            try {
                obj.release();
            } catch (Throwable ex) {
                LOGGER.log(Level.WARNING, "Failed to release ANARI object " + obj, ex);
            }
        }
        list.clear();
    }
}
