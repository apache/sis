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
package org.apache.sis.anari.introspection;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;

/**
 * What a device tells about itself through introspection : its extensions, the subtypes of each
 * object type, and the parameters of each of them.
 * The lists come from the device, so they include what it adds to the specification.
 *
 * @param extensions extensions of the device, empty if not given
 * @param subtypes subtypes of each object type having subtypes, in the device order
 * @param parameters parameters of each subtype of each object type, the subtype is an empty text
 *        for the types without subtypes like the device
 *
 * @author Johann Sorel
 */
public record DeviceDescription(List<String> extensions, Map<DataType, List<String>> subtypes,
        Map<DataType, Map<String, List<AnariParameter>>> parameters) {

    /** Object types listed with their subtypes. */
    public static final List<DataType> OBJECT_TYPES = List.of(DataType.RENDERER, DataType.CAMERA,
            DataType.GEOMETRY, DataType.MATERIAL, DataType.LIGHT, DataType.SAMPLER,
            DataType.SPATIAL_FIELD, DataType.VOLUME, DataType.INSTANCE);

    /** Renderer subtype accepted by every device. */
    public static final String DEFAULT_RENDERER = "default";

    /** Camera subtype used by default. */
    public static final String PERSPECTIVE = "perspective";

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.introspection");

    /** Object types without subtypes. */
    private static final List<DataType> SINGLE_TYPES = List.of(DataType.DEVICE, DataType.FRAME,
            DataType.WORLD, DataType.GROUP, DataType.SURFACE);

    /**
     * Subtypes of the ANARI 1.0 specification and its KHR extensions,
     * from the ANARI SDK code_gen/api definitions.
     */
    private static final Map<DataType, Set<String>> STANDARD_SUBTYPES = Map.of(
            DataType.RENDERER,      Set.of("default"),
            DataType.CAMERA,        Set.of("default", "omnidirectional", "orthographic", "perspective"),
            DataType.GEOMETRY,      Set.of("cone", "curve", "cylinder", "isosurface", "quad", "sphere", "triangle"),
            DataType.MATERIAL,      Set.of("matte", "physicallyBased"),
            DataType.LIGHT,         Set.of("directional", "hdri", "point", "quad", "ring", "spot"),
            DataType.SAMPLER,       Set.of("image1D", "image2D", "image3D", "primitive", "transform"),
            DataType.SPATIAL_FIELD, Set.of("nanovdb", "structuredRegular", "unstructured"),
            DataType.VOLUME,        Set.of("transferFunction1D"),
            DataType.INSTANCE,      Set.of("motionScaleRotationTranslation", "motionTransform", "transform"));

    /** Parameters of the specification, keyed by type or type.subtype, loaded on first use. */
    private static Map<String, Set<String>> standardParameters;

    /** Ranges of the specification, keyed by type.name or type.subtype.name, loaded on first use. */
    private static Map<String, String[]> standardRanges;

    /**
     * Query the description of a device, must be called on the rendering thread.
     */
    public static DeviceDescription query(Device device) {
        List<String> extensions = List.of();
        try {
            final List<String> list = device.getExtensions();
            if (list != null) extensions = list.stream().sorted().toList();
        } catch (Throwable ex) {
            LOGGER.log(Level.FINE, "Failed to query the device extensions", ex);
        }
        final Map<DataType, List<String>> subtypes = new LinkedHashMap<>();
        final Map<DataType, Map<String, List<AnariParameter>>> parameters = new LinkedHashMap<>();
        for (DataType type : OBJECT_TYPES) {
            final List<String> list = querySubtypes(device, type);
            if (!list.isEmpty()) subtypes.put(type, list);
            final Map<String, List<AnariParameter>> map = new LinkedHashMap<>();
            for (String subtype : choices(type, list)) {
                map.put(subtype, withStandardRanges(type, subtype, AnariParameter.query(device, type, subtype)));
            }
            parameters.put(type, map);
        }
        for (DataType type : SINGLE_TYPES) {
            parameters.put(type, Map.of("", AnariParameter.query(device, type, null)));
        }
        return new DeviceDescription(extensions, subtypes, parameters);
    }

    /**
     * Query the subtypes of an object type, must be called on the rendering thread.
     *
     * @return subtypes in the device order, empty if the device does not list them
     */
    static List<String> querySubtypes(Device device, DataType type) {
        try {
            final List<String> list = device.getObjectSubtypes(type);
            if (list != null) return List.copyOf(list);
        } catch (Throwable ex) {
            LOGGER.log(Level.FINE, "Failed to query the subtypes of " + type, ex);
        }
        return List.of();
    }

    /**
     * Subtypes which can be created. The default renderer and the perspective camera are first,
     * even when the device does not list them.
     *
     * @param type object type
     * @return subtypes of the type, empty if it has none
     */
    public List<String> choices(DataType type) {
        return choices(type, subtypes.getOrDefault(type, List.of()));
    }

    private static List<String> choices(DataType type, List<String> subtypes) {
        final Set<String> result = new LinkedHashSet<>();
        if (type == DataType.RENDERER) result.add(DEFAULT_RENDERER);
        if (type == DataType.CAMERA) result.add(PERSPECTIVE);
        result.addAll(subtypes);
        return List.copyOf(result);
    }

    /**
     * @param type object type
     * @param subtype object subtype, null for types without subtypes like the device
     * @return parameters in the device order, empty if the device does not describe them
     */
    public List<AnariParameter> parameters(DataType type, String subtype) {
        return parameters.getOrDefault(type, Map.of()).getOrDefault(subtype == null ? "" : subtype, List.of());
    }

    /**
     * @return true if the subtype is defined by the specification or its KHR extensions
     */
    public static boolean isStandard(DataType type, String subtype) {
        return STANDARD_SUBTYPES.getOrDefault(type, Set.of()).contains(subtype);
    }

    /**
     * Whether a parameter is defined by the specification or its KHR extensions. For a subtype the
     * specification does not define, the parameters of every subtype of the type are accepted.
     *
     * @param type object type, for example {@link DataType#CAMERA}
     * @param subtype object subtype, null for types without subtypes like the device
     * @param name parameter name
     * @return true if the parameter is in the specification
     */
    public static boolean isStandardParameter(DataType type, String subtype, String name) {
        final Map<String, Set<String>> all = standardParameters();
        final String prefix = type.name();
        if (all.getOrDefault(prefix, Set.of()).contains(name)) return true;
        //parameters added by the KHR extensions to every subtype
        if (all.getOrDefault(prefix + ".default", Set.of()).contains(name)) return true;
        if (subtype != null && !subtype.isEmpty()) {
            if (all.containsKey(prefix + '.' + subtype) || isStandard(type, subtype)) {
                return all.getOrDefault(prefix + '.' + subtype, Set.of()).contains(name);
            }
            for (Map.Entry<String, Set<String>> entry : all.entrySet()) {
                if (entry.getKey().startsWith(prefix + '.') && entry.getValue().contains(name)) return true;
            }
        }
        return false;
    }

    /**
     * Complete the ranges not given by the device with the ranges of the specification.
     *
     * @param type object type
     * @param subtype object subtype
     * @param parameters parameters given by the device
     * @return the parameters with the missing ranges added when the specification gives them
     */
    static List<AnariParameter> withStandardRanges(DataType type, String subtype, List<AnariParameter> parameters) {
        final Map<String, String[]> ranges = standardRanges();
        return parameters.stream().map(p -> {
            String[] range = ranges.get(type.name() + '.' + subtype + '.' + p.name());
            if (range == null) range = ranges.get(type.name() + '.' + p.name());
            return (range == null) ? p : p.withRange(range[0], range[1]);
        }).toList();
    }

    /**
     * @return minimum and maximum, null if missing, keyed by type.name or type.subtype.name
     */
    private static synchronized Map<String, String[]> standardRanges() {
        if (standardRanges == null) {
            final Map<String, String[]> map = new HashMap<>();
            for (Map.Entry<String, String> entry : load("anari-ranges.properties").entrySet()) {
                final String[] bounds = entry.getValue().split(";", -1);
                if (bounds.length != 2) {
                    LOGGER.warning("Invalid range of " + entry.getKey() + " : " + entry.getValue());
                    continue;
                }
                map.put(entry.getKey(), new String[] {bound(bounds[0]), bound(bounds[1])});
            }
            standardRanges = Map.copyOf(map);
        }
        return standardRanges;
    }

    /**
     * @return the bound without spaces around it, null if empty
     */
    private static String bound(String text) {
        final String bound = text.strip();
        return bound.isEmpty() ? null : bound;
    }

    /**
     * Read a properties file of the specification.
     *
     * @return the properties, empty if the file can not be read
     */
    private static Map<String, String> load(String file) {
        final Properties properties = new Properties();
        try (InputStream in = DeviceDescription.class.getResourceAsStream(file)) {
            if (in != null) properties.load(in);
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Failed to read the ANARI specification file " + file, ex);
        }
        final Map<String, String> map = new HashMap<>();
        for (String key : properties.stringPropertyNames()) {
            map.put(key, properties.getProperty(key));
        }
        return map;
    }

    private static synchronized Map<String, Set<String>> standardParameters() {
        if (standardParameters == null) {
            final Map<String, Set<String>> map = new HashMap<>();
            for (Map.Entry<String, String> entry : load("anari-parameters.properties").entrySet()) {
                map.put(entry.getKey(), Set.of(entry.getValue().trim().split("\\s+")));
            }
            standardParameters = Map.copyOf(map);
        }
        return standardParameters;
    }

    /**
     * @return true if the extension is a Khronos ratified one
     */
    public static boolean isStandard(String extension) {
        return extension.startsWith("KHR_") || extension.startsWith("ANARI_KHR_");
    }
}
