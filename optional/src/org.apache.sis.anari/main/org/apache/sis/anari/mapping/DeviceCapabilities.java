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

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Extension;

/**
 * What a device can render, from the Khronos extensions it declares, completed by the object
 * subtypes it lists : some devices declare few extensions, or none, but list their subtypes.
 * <ul>
 *   <li>An object subtype is supported if its extension is declared or if the device lists it.</li>
 *   <li>Nothing known about an object type (no extension declared at all, no subtype listed for
 *       that type) : every subtype is assumed supported, the device is used as before.</li>
 *   <li>A feature without subtype, like {@link Extension#RENDERER_BACKGROUND_IMAGE}, is supported
 *       if declared, or if the device declares no Khronos extension at all.</li>
 *   <li>Triangle geometries are always assumed : the other geometries are converted to triangles.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
public final class DeviceCapabilities {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.mapping");

    /** Object types whose listed subtypes complete the declared extensions. */
    private static final List<DataType> OBJECT_TYPES = List.of(DataType.CAMERA, DataType.GEOMETRY, DataType.MATERIAL,
            DataType.LIGHT, DataType.SAMPLER, DataType.SPATIAL_FIELD, DataType.VOLUME, DataType.INSTANCE);

    private static final DeviceCapabilities ALL = new DeviceCapabilities(Set.of(), Map.of());

    /** Khronos extensions declared by the device. */
    private final Set<Extension> extensions;

    /** Subtypes listed by the device, by object type, only the types for which it lists some. */
    private final Map<DataType, List<String>> subtypes;

    /**
     * @param declaredExtensions extension names declared by the device, Khronos and vendor ones
     * @param listedSubtypes subtypes listed by the device for each object type, may miss types
     */
    public DeviceCapabilities(Set<String> declaredExtensions, Map<DataType, List<String>> listedSubtypes) {
        final Set<Extension> khr = EnumSet.noneOf(Extension.class);
        for (String name : declaredExtensions) {
            Extension.parse(name).ifPresent(khr::add);
        }
        this.extensions = Collections.unmodifiableSet(khr);
        final Map<DataType, List<String>> map = new HashMap<>();
        listedSubtypes.forEach((type, list) -> {
            if (list != null && !list.isEmpty()) map.put(type, List.copyOf(list));
        });
        this.subtypes = Collections.unmodifiableMap(map);
    }

    /**
     * Capabilities of a device knowing nothing about it : everything is assumed supported.
     */
    public static DeviceCapabilities all() {
        return ALL;
    }

    /**
     * Query the extensions and the subtypes of a device. Must be called from the thread using the device.
     */
    public static DeviceCapabilities query(Device device) {
        final Map<DataType, List<String>> listed = new HashMap<>();
        for (DataType type : OBJECT_TYPES) {
            try {
                final List<String> list = device.getObjectSubtypes(type);
                if (list != null) listed.put(type, list);
            } catch (Throwable ex) {
                LOGGER.log(Level.FINE, "Failed to query the subtypes of " + type, ex);
            }
        }
        final DeviceCapabilities caps = new DeviceCapabilities(device.getDeclaredExtensions(), listed);
        LOGGER.fine(() -> "ANARI device capabilities : " + caps);
        return caps;
    }

    /**
     * @return Khronos extensions declared by the device
     */
    public Set<Extension> extensions() {
        return extensions;
    }

    /**
     * @param objectType object type, for example {@link DataType#GEOMETRY}
     * @param subtype object subtype, for example {@code "sphere"}
     * @return whether the device can create and render this object subtype
     */
    public boolean supports(DataType objectType, String subtype) {
        if (objectType == DataType.GEOMETRY && "triangle".equals(subtype)) return true;
        if (Extension.forSubtype(objectType, subtype).map(extensions::contains).orElse(false)) return true;
        final List<String> listed = subtypes.getOrDefault(objectType, List.of());
        if (listed.contains(subtype)) return true;
        //no information about this object type
        return extensions.isEmpty() && listed.isEmpty();
    }

    /**
     * @param extension a Khronos extension, an object subtype or a feature like {@link Extension#RENDERER_BACKGROUND_IMAGE}
     * @return whether the device supports it
     */
    public boolean supports(Extension extension) {
        if (extension.objectType() != null) {
            return supports(extension.objectType(), extension.subtype());
        }
        return extensions.isEmpty() || extensions.contains(extension);
    }

    @Override
    public String toString() {
        return "DeviceCapabilities" + extensions + subtypes;
    }
}
