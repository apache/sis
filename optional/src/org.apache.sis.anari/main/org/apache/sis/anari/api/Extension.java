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
package org.apache.sis.anari.api;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Khronos extensions of the ANARI specification, as declared by the devices
 * (see {@link Device#getDeclaredExtensions()}). The list is the one of the
 * ANARI SDK API definitions (code_gen/api/khr_*.json). Vendor extensions, like
 * {@code ANARI_VISRTX_RENDERER_FAST}, are not listed here.
 *
 * Extensions adding an object subtype, for example {@link #GEOMETRY_SPHERE}
 * for the {@code sphere} geometry, give that subtype.
 *
 * @author Johann Sorel
 */
public enum Extension {
    ARRAY1D_REGION,
    CAMERA_DEPTH_OF_FIELD,
    CAMERA_MOTION_TRANSFORMATION,
    CAMERA_OMNIDIRECTIONAL(DataType.CAMERA, "omnidirectional"),
    CAMERA_ORTHOGRAPHIC(DataType.CAMERA, "orthographic"),
    CAMERA_PERSPECTIVE(DataType.CAMERA, "perspective"),
    CAMERA_ROLLING_SHUTTER,
    CAMERA_SHUTTER,
    CAMERA_STEREO,
    DATA_PARALLEL_MPI,
    DEVICE_SYNCHRONIZATION,
    FRAME_ACCUMULATION,
    FRAME_CHANNEL_ALBEDO,
    FRAME_CHANNEL_INSTANCE_ID,
    FRAME_CHANNEL_NORMAL,
    FRAME_CHANNEL_OBJECT_ID,
    FRAME_CHANNEL_PRIMITIVE_ID,
    FRAME_COMPLETION_CALLBACK,
    GEOMETRY_CONE(DataType.GEOMETRY, "cone"),
    GEOMETRY_CURVE(DataType.GEOMETRY, "curve"),
    GEOMETRY_CYLINDER(DataType.GEOMETRY, "cylinder"),
    GEOMETRY_ISOSURFACE(DataType.GEOMETRY, "isosurface"),
    GEOMETRY_QUAD(DataType.GEOMETRY, "quad"),
    GEOMETRY_QUAD_MOTION_DEFORMATION,
    GEOMETRY_SPHERE(DataType.GEOMETRY, "sphere"),
    GEOMETRY_TRIANGLE(DataType.GEOMETRY, "triangle"),
    GEOMETRY_TRIANGLE_MOTION_DEFORMATION,
    INSTANCE_MOTION_SCALE_ROTATION_TRANSLATION(DataType.INSTANCE, "motionScaleRotationTranslation"),
    INSTANCE_MOTION_TRANSFORM(DataType.INSTANCE, "motionTransform"),
    INSTANCE_TRANSFORM(DataType.INSTANCE, "transform"),
    INSTANCE_TRANSFORM_ARRAY,
    LIGHT_DIRECTIONAL(DataType.LIGHT, "directional"),
    LIGHT_HDRI(DataType.LIGHT, "hdri"),
    LIGHT_POINT(DataType.LIGHT, "point"),
    LIGHT_PRIMARY_VISIBILITY,
    LIGHT_QUAD(DataType.LIGHT, "quad"),
    LIGHT_RING(DataType.LIGHT, "ring"),
    LIGHT_SPOT(DataType.LIGHT, "spot"),
    MATERIAL_MATTE(DataType.MATERIAL, "matte"),
    MATERIAL_PHYSICALLY_BASED(DataType.MATERIAL, "physicallyBased"),
    RENDERER_AMBIENT_LIGHT,
    RENDERER_BACKGROUND_COLOR,
    RENDERER_BACKGROUND_IMAGE,
    RENDERER_DENOISE,
    SAMPLER_IMAGE1D(DataType.SAMPLER, "image1D"),
    SAMPLER_IMAGE2D(DataType.SAMPLER, "image2D"),
    SAMPLER_IMAGE3D(DataType.SAMPLER, "image3D"),
    /** Declared by the devices as {@code ANARI_KHR_SAMPLER_IMAGExD_CLAMP_TO_BORDER}. */
    SAMPLER_IMAGEXD_CLAMP_TO_BORDER,
    SAMPLER_PRIMITIVE(DataType.SAMPLER, "primitive"),
    SAMPLER_TRANSFORM(DataType.SAMPLER, "transform"),
    SPATIAL_FIELD_NANOVDB(DataType.SPATIAL_FIELD, "nanovdb"),
    SPATIAL_FIELD_STRUCTURED_REGULAR(DataType.SPATIAL_FIELD, "structuredRegular"),
    SPATIAL_FIELD_STRUCTURED_REGULAR_FILTER_CUBIC,
    SPATIAL_FIELD_UNSTRUCTURED(DataType.SPATIAL_FIELD, "unstructured"),
    VOLUME_TRANSFER_FUNCTION1D(DataType.VOLUME, "transferFunction1D");

    /** Prefix of the names of the Khronos extensions. */
    private static final String PREFIX = "ANARI_KHR_";

    /** Extensions by upper case identifier. */
    private static final Map<String, Extension> BY_IDENTIFIER = new HashMap<>();
    static {
        for (Extension extension : values()) {
            BY_IDENTIFIER.put(extension.identifier().toUpperCase(Locale.ROOT), extension);
        }
    }

    private final DataType objectType;
    private final String subtype;

    private Extension() {
        this(null, null);
    }

    private Extension(DataType objectType, String subtype) {
        this.objectType = objectType;
        this.subtype = subtype;
    }

    /**
     * @return name declared by the devices, for example {@code ANARI_KHR_GEOMETRY_TRIANGLE}
     */
    public String identifier() {
        return this == SAMPLER_IMAGEXD_CLAMP_TO_BORDER ? PREFIX + "SAMPLER_IMAGExD_CLAMP_TO_BORDER" : PREFIX + name();
    }

    /**
     * @return type of the object subtype added by this extension, null if it adds no subtype
     */
    public DataType objectType() {
        return objectType;
    }

    /**
     * @return object subtype added by this extension, for example {@code "sphere"}, null if none
     */
    public String subtype() {
        return subtype;
    }

    /**
     * @param declared extension name declared by a device, for example {@code ANARI_KHR_GEOMETRY_TRIANGLE}
     * @return the Khronos extension, empty for vendor extensions or unknown names
     */
    public static Optional<Extension> parse(String declared) {
        if (declared == null) return Optional.empty();
        return Optional.ofNullable(BY_IDENTIFIER.get(declared.trim().toUpperCase(Locale.ROOT)));
    }

    /**
     * @param objectType object type, for example {@link DataType#GEOMETRY}
     * @param subtype subtype name of the specification, for example {@code "sphere"}
     * @return the extension adding this subtype, empty if it is not one of the specification
     */
    public static Optional<Extension> forSubtype(DataType objectType, String subtype) {
        for (Extension extension : values()) {
            if (extension.objectType != null && extension.objectType == objectType && Objects.equals(extension.subtype, subtype)) {
                return Optional.of(extension);
            }
        }
        return Optional.empty();
    }
}
