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

import java.awt.image.RenderedImage;
import java.lang.foreign.MemorySegment;
import org.apache.sis.maths.Matrix4D;
import org.apache.sis.scene.light.Directional;
import org.apache.sis.scene.light.HDRI;
import org.apache.sis.scene.light.Point;
import org.apache.sis.scene.light.Quad;
import org.apache.sis.scene.light.Ring;
import org.apache.sis.scene.light.Spot;
import org.apache.sis.anari.api.Array2D;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Light;

/**
 * Converts a SIS {@link org.apache.sis.scene.Light} into an
 * ANARI {@link Light}.
 *
 * Placement (position/direction/up) is not carried by the SIS light itself
 * but derived from the owning {@link org.apache.sis.scene.SceneNode}'s
 * world transform, the same convention used for cameras: translation is the
 * position, local -Z is the emission direction, local +Y is up.
 *
 * {@code Directional}/{@code Point}/{@code Spot} intensities are carried
 * over directly from their glTF {@code KHR_lights_punctual} units (lux/candela)
 * into the analogous ANARI parameter (irradiance/intensity) - the units are
 * not physically identical, but play the same role. glTF's {@code range}
 * attenuation hint has no ANARI equivalent (physically based falloff is
 * inherent) and is intentionally not mapped.
 *
 * @author Johann Sorel
 */
public final class LightMapper {

    private LightMapper() {
    }

    public static Light map(AnariState state, org.apache.sis.scene.light.Light light, Matrix4D worldTransform) throws Throwable {
        final Light anariLight;
        if (light instanceof Directional directional) {
            anariLight = mapDirectional(state, directional, worldTransform);
        } else if (light instanceof Point point) {
            anariLight = mapPoint(state, point, worldTransform);
        } else if (light instanceof Spot spot) {
            anariLight = mapSpot(state, spot, worldTransform);
        } else if (light instanceof Quad quad) {
            anariLight = mapQuad(state, quad, worldTransform);
        } else if (light instanceof Ring ring) {
            anariLight = mapRing(state, ring, worldTransform);
        } else if (light instanceof HDRI hdri) {
            anariLight = mapHDRI(state, hdri, worldTransform);
        } else {
            throw new UnsupportedOperationException("Unsupported light type " + light.getClass());
        }
        return state.track(state.lights, anariLight);
    }

    private static Light.Directional mapDirectional(AnariState state, Directional light, Matrix4D transform) throws Throwable {
        final Light.Directional anariLight = state.device.newLight(Light.SubType.DIRECTIONAL);
        final float[] rgb = ColorConversion.toFloat3(light.getColor());
        anariLight.setColor(rgb[0], rgb[1], rgb[2]);
        anariLight.setVisible(light.isVisible());

        final float[] direction = TransformConversion.transformDirection(transform, 0, 0, -1);
        anariLight.setDirection(direction[0], direction[1], direction[2]);
        anariLight.setIrradiance((float) light.getIntensity());
        anariLight.setAngularDiameter((float) light.getAngularDiameter());
        anariLight.commit();
        return anariLight;
    }

    private static Light.Point mapPoint(AnariState state, Point light, Matrix4D transform) throws Throwable {
        final Light.Point anariLight = state.device.newLight(Light.SubType.POINT);
        final float[] rgb = ColorConversion.toFloat3(light.getColor());
        anariLight.setColor(rgb[0], rgb[1], rgb[2]);
        anariLight.setVisible(light.isVisible());

        final float[] position = TransformConversion.transformPoint(transform, 0, 0, 0);
        anariLight.setPosition(position[0], position[1], position[2]);
        anariLight.setRadius((float) light.getRadius());
        anariLight.setIntensity((float) light.getIntensity());
        anariLight.commit();
        return anariLight;
    }

    private static Light.Spot mapSpot(AnariState state, Spot light, Matrix4D transform) throws Throwable {
        final Light.Spot anariLight = state.device.newLight(Light.SubType.SPOT);
        final float[] rgb = ColorConversion.toFloat3(light.getColor());
        anariLight.setColor(rgb[0], rgb[1], rgb[2]);
        anariLight.setVisible(light.isVisible());

        final float[] position = TransformConversion.transformPoint(transform, 0, 0, 0);
        anariLight.setPosition(position[0], position[1], position[2]);
        final float[] direction = TransformConversion.transformDirection(transform, 0, 0, -1);
        anariLight.setDirection(direction[0], direction[1], direction[2]);
        anariLight.setIntensity((float) light.getIntensity());
        anariLight.setOpeningAngle((float) (2.0 * light.getOuterConeAngle()));
        anariLight.setFalloffAngle((float) (light.getOuterConeAngle() - light.getInnerConeAngle()));
        anariLight.commit();
        return anariLight;
    }

    private static Light.Quad mapQuad(AnariState state, Quad light, Matrix4D transform) throws Throwable {
        final Light.Quad anariLight = state.device.newLight(Light.SubType.QUAD);
        final float[] rgb = ColorConversion.toFloat3(light.getColor());
        anariLight.setColor(rgb[0], rgb[1], rgb[2]);
        anariLight.setVisible(light.isVisible());

        final float[] center = TransformConversion.transformPoint(transform, 0, 0, 0);
        final float[] edge1 = TransformConversion.transformDirection(transform, light.getWidth(), 0, 0);
        final float[] edge2 = TransformConversion.transformDirection(transform, 0, light.getHeight(), 0);
        //ANARI position is one vertex of the quad, not its center: shift back
        //by half of each edge so the node origin represents the quad center.
        final float px = center[0] - 0.5f * edge1[0] - 0.5f * edge2[0];
        final float py = center[1] - 0.5f * edge1[1] - 0.5f * edge2[1];
        final float pz = center[2] - 0.5f * edge1[2] - 0.5f * edge2[2];

        anariLight.setPosition(px, py, pz);
        anariLight.setEdge1(edge1[0], edge1[1], edge1[2]);
        anariLight.setEdge2(edge2[0], edge2[1], edge2[2]);
        anariLight.setIntensity((float) light.getIntensity());
        anariLight.setSide(light.getSide().name().toLowerCase());
        anariLight.commit();
        return anariLight;
    }

    private static Light.Ring mapRing(AnariState state, Ring light, Matrix4D transform) throws Throwable {
        final Light.Ring anariLight = state.device.newLight(Light.SubType.RING);
        final float[] rgb = ColorConversion.toFloat3(light.getColor());
        anariLight.setColor(rgb[0], rgb[1], rgb[2]);
        anariLight.setVisible(light.isVisible());

        final float[] position = TransformConversion.transformPoint(transform, 0, 0, 0);
        anariLight.setPosition(position[0], position[1], position[2]);
        final float[] direction = TransformConversion.transformDirection(transform, 0, 0, -1);
        anariLight.setDirection(direction[0], direction[1], direction[2]);
        anariLight.setOpeningAngle((float) light.getOpeningAngle());
        anariLight.setFalloffAngle((float) light.getFalloffAngle());
        anariLight.setRadius((float) light.getRadius());
        anariLight.setInnerRadius((float) light.getInnerRadius());
        anariLight.setIntensity((float) light.getIntensity());
        anariLight.commit();
        return anariLight;
    }

    private static Light.HDRI mapHDRI(AnariState state, HDRI light, Matrix4D transform) throws Throwable {
        final Light.HDRI anariLight = state.device.newLight(Light.SubType.HDRI);
        final float[] rgb = ColorConversion.toFloat3(light.getColor());
        anariLight.setColor(rgb[0], rgb[1], rgb[2]);
        anariLight.setVisible(light.isVisible());

        final float[] up = TransformConversion.transformDirection(transform, 0, 1, 0);
        anariLight.setUp(up[0], up[1], up[2]);
        final float[] direction = TransformConversion.transformDirection(transform, 1, 0, 0);
        anariLight.setDirection(direction[0], direction[1], direction[2]);
        anariLight.setLayout(light.getLayout());
        anariLight.setScale((float) light.getScale());

        final RenderedImage image = light.getRadiance();
        if (image != null) {
            final Array2D radiance = toRadianceArray(state, image);
            anariLight.setRadiance(radiance);
            radiance.release();
        }

        anariLight.commit();
        return anariLight;
    }

    /**
     * Extract an equirectangular environment map into a FLOAT32_VEC3 array.
     * {@link RenderedImage} is inherently LDR (8 bit per channel), so this
     * cannot reproduce true HDR values above 1.0 - only the [0,1] range is
     * populated. The pixels are sRGB encoded like the image files, the radiance is linear.
     * The array memory is managed by the device and released with the light.
     */
    private static Array2D toRadianceArray(AnariState state, RenderedImage image) throws Throwable {
        final int width = image.getWidth();
        final int height = image.getHeight();
        final byte[] rgba = TextureMapper.toRgba(image);

        final float[] rgb = new float[width * height * 3];
        for (int i = 0, p = 0; i < rgba.length; i += 4) {
            rgb[p++] = srgbToLinear(rgba[i]);
            rgb[p++] = srgbToLinear(rgba[i + 1]);
            rgb[p++] = srgbToLinear(rgba[i + 2]);
        }
        return state.device.newArray2D(MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL, DataType.FLOAT32_VEC3, width, height)
                .set(true, rgb)
                .commit();
    }

    /**
     * @param value sRGB encoded byte
     * @return linear value in [0,1]
     */
    private static float srgbToLinear(byte value) {
        final double c = (value & 0xFF) / 255.0;
        return (float) ((c <= 0.04045) ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
    }
}
