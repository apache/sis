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

import org.apache.sis.scene.material.BlinnPhong;
import org.apache.sis.scene.material.PBR;
import org.apache.sis.scene.material.PBRSG;
import org.apache.sis.scene.Texture;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Material;
import org.apache.sis.anari.api.Sampler;

/**
 * Converts a SIS {@link org.apache.sis.scene.Material}
 * (BlinnPhong/PBR/PBRSG) into an ANARI {@link Material} (Matte/PhysicallyBased).
 *
 * ANARI only supports the metallic-roughness workflow, so both PBR and
 * PBRSG map to {@code physicallyBased}; PBRSG's specular-glossiness
 * parameters are converted with a lossy, documented heuristic. BlinnPhong
 * maps to {@code matte}, which has no ambient/specular/emissive/occlusion/
 * normal parameters at all, so those SIS properties are dropped for that path.
 * {@code doubleSided} and {@code unlit} have no ANARI equivalent and are
 * intentionally never mapped. The packed metallic-roughness texture of glTF
 * becomes one sampler for each property, and {@code normalScale} is applied
 * by the sampler of the normal texture.
 *
 * Materials are adapted to the {@linkplain AnariState#capabilities() device capabilities},
 * without trying hard : on a device without {@code physicallyBased}, PBR and PBRSG become
 * {@code matte} with their base color and opacity; on a device without {@code matte},
 * BlinnPhong becomes a rough, non metallic {@code physicallyBased}. On a device without
 * {@code image2D} samplers, a color texture is replaced by its average color times the
 * color factor, the other textures are dropped. With a color texture, the alpha of the color factor
 * becomes the opacity, which the devices multiply by the alpha of the texture; the color components
 * of the factor are dropped.
 *
 * @author Johann Sorel
 */
public final class MaterialMapper {

    /** Material used for surfaces which do not define one. */
    private static final PBR DEFAULT_MATERIAL = new PBR();

    private MaterialMapper() {
    }

    public static Material map(AnariState state, org.apache.sis.scene.material.Material material) throws Throwable {
        if (material == null) {
            material = DEFAULT_MATERIAL;
        }
        final Material cached = state.materialCache.get(material);
        if (cached != null) {
            return cached;
        }

        final Material anariMaterial;
        if (subtypeFor(state.capabilities(), material) == Material.SubType.MATTE) {
            if (material instanceof BlinnPhong bp) {
                anariMaterial = mapBlinnPhong(state, bp);
            } else if (material instanceof PBR pbr) {
                anariMaterial = mapAsMatte(state, pbr, pbr.getBaseColorFactor(), pbr.getBaseColorTexture());
            } else if (material instanceof PBRSG pbrsg) {
                anariMaterial = mapAsMatte(state, pbrsg, pbrsg.getDiffuseFactor(), pbrsg.getDiffuseTexture());
            } else {
                throw new UnsupportedOperationException("Unsupported material type " + material.getClass());
            }
        } else if (material instanceof PBR pbr) {
            anariMaterial = mapPBR(state, pbr);
        } else if (material instanceof PBRSG pbrsg) {
            anariMaterial = mapPBRSG(state, pbrsg);
        } else if (material instanceof BlinnPhong bp) {
            anariMaterial = mapBlinnPhongAsPBR(state, bp);
        } else {
            throw new UnsupportedOperationException("Unsupported material type " + material.getClass());
        }

        state.track(state.materials, anariMaterial);
        state.materialCache.put(material, anariMaterial);
        return anariMaterial;
    }

    /**
     * The ANARI material subtype of a material on a device : its own one when supported, the other one otherwise.
     */
    static Material.SubType<?> subtypeFor(DeviceCapabilities capabilities, org.apache.sis.scene.material.Material material) {
        final boolean matte = capabilities.supports(DataType.MATERIAL, Material.SubType.MATTE.name);
        final boolean pbr = capabilities.supports(DataType.MATERIAL, Material.SubType.PHYSICALLYBASED.name);
        if (material instanceof BlinnPhong) {
            return (matte || !pbr) ? Material.SubType.MATTE : Material.SubType.PHYSICALLYBASED;
        }
        return (pbr || !matte) ? Material.SubType.PHYSICALLYBASED : Material.SubType.MATTE;
    }

    /**
     * The ANARI alpha mode of a SIS material : SIS values are upper case, ANARI ones lower case.
     * The devices render any value they do not know as opaque, ignoring the alpha of the colors and textures.
     *
     * @param alphaMode {@code OPAQUE}, {@code BLEND} or {@code MASK}, null for opaque
     * @return {@code opaque}, {@code blend} or {@code mask}
     */
    static String toAlphaMode(String alphaMode) {
        if (org.apache.sis.scene.material.Material.ALPHA_MODE_BLEND.equalsIgnoreCase(alphaMode)) return "blend";
        if (org.apache.sis.scene.material.Material.ALPHA_MODE_MASK.equalsIgnoreCase(alphaMode)) return "mask";
        return "opaque";
    }

    /**
     * Color used instead of a texture by devices without texture support.
     *
     * @param factor color factor (r,g,b,a)
     * @param texture color texture, may be null
     * @return the factor times the average color of the texture
     */
    static float[] fallbackColor(float[] factor, Texture texture) {
        final float[] rgba = factor.clone();
        if (texture != null && texture.getImage() != null) {
            final float[] average = TextureMapper.averageColor(texture.getImage());
            for (int i = 0; i < 4; i++) rgba[i] *= average[i];
        }
        return rgba;
    }

    /**
     * @return the sampler of the texture, null if there is no texture or if the device has no {@code image2D} sampler
     */
    private static Sampler texture(AnariState state, Texture texture) throws Throwable {
        return texture(state, texture, true);
    }

    /**
     * @param color true for a color texture with sRGB encoded values, false for linear values (normals...)
     * @return the sampler of the texture, null if there is no texture or if the device has no {@code image2D} sampler
     */
    private static Sampler texture(AnariState state, Texture texture, boolean color) throws Throwable {
        if (texture == null || !state.capabilities().supports(DataType.SAMPLER, "image2D")) return null;
        return TextureMapper.map(state, texture, color);
    }

    /**
     * @param factor the (r,g,b,a) color factor multiplied with the texture colors
     * @return the sampler of the color texture multiplied by the factor, null if there is no texture or no {@code image2D} sampler
     */
    private static Sampler texture(AnariState state, Texture texture, float[] factor) throws Throwable {
        if (texture == null || !state.capabilities().supports(DataType.SAMPLER, "image2D")) return null;
        return TextureMapper.map(state, texture, factor);
    }

    private static Material.Matte mapBlinnPhong(AnariState state, BlinnPhong material) throws Throwable {
        return mapAsMatte(state, material, material.getDiffuseFactor(), material.getDiffuseTexture());
    }

    /**
     * Matte material with the color of a material, for BlinnPhong or for devices without {@code physicallyBased}.
     */
    private static Material.Matte mapAsMatte(AnariState state, org.apache.sis.scene.material.Material material,
            java.awt.Color colorFactor, Texture colorTexture) throws Throwable {
        final Material.Matte matte = state.device.newMaterial(Material.SubType.MATTE);
        final float[] factor = ColorConversion.toFloat4(colorFactor);
        final Sampler sampler = texture(state, colorTexture, factor);
        if (sampler != null) {
            //the sampler multiplies the colors by the factor, the devices multiply the alpha of the sampler by the opacity
            matte.setColor(sampler);
            matte.setOpacity(factor[3]);
        } else {
            final float[] rgba = fallbackColor(factor, colorTexture);
            matte.setColor(rgba[0], rgba[1], rgba[2]);
            matte.setOpacity(rgba[3]);
        }
        matte.setAlphaMode(toAlphaMode(material.getAlphaMode()));
        matte.setAlphaCutOff((float) material.getAlphaCutoff());
        matte.commit();
        return matte;
    }

    /**
     * Physically based material looking like a matte one, for devices without {@code matte}.
     */
    private static Material.PhysicallyBased mapBlinnPhongAsPBR(AnariState state, BlinnPhong material) throws Throwable {
        final Material.PhysicallyBased pb = state.device.newMaterial(Material.SubType.PHYSICALLYBASED);
        setBaseColor(state, pb, material.getDiffuseFactor(), material.getDiffuseTexture());
        pb.setMetallic(0f);
        pb.setRoughness(1f);
        pb.setAlphaMode(toAlphaMode(material.getAlphaMode()));
        pb.setAlphaCutOff((float) material.getAlphaCutoff());
        pb.commit();
        return pb;
    }

    private static void setBaseColor(AnariState state, Material.PhysicallyBased pb, java.awt.Color colorFactor, Texture colorTexture) throws Throwable {
        final float[] factor = ColorConversion.toFloat4(colorFactor);
        final Sampler sampler = texture(state, colorTexture, factor);
        if (sampler != null) {
            //the sampler multiplies the colors by the factor, the devices multiply the alpha of the sampler by the opacity
            pb.setBaseColor(sampler);
            pb.setOpacity(factor[3]);
        } else {
            final float[] rgba = fallbackColor(factor, colorTexture);
            pb.setBaseColor(rgba[0], rgba[1], rgba[2]);
            pb.setOpacity(rgba[3]);
        }
    }

    private static Material.PhysicallyBased mapPBR(AnariState state, PBR material) throws Throwable {
        final Material.PhysicallyBased pb = state.device.newMaterial(Material.SubType.PHYSICALLYBASED);

        setBaseColor(state, pb, material.getBaseColorFactor(), material.getBaseColorTexture());

        pb.setMetallic((float) material.getMetallicFactor());
        pb.setRoughness((float) material.getRoughnessFactor());
        final Texture metallicRoughnessTexture = material.getMetallicRoughnessTexture();
        if (metallicRoughnessTexture != null && state.capabilities().supports(DataType.SAMPLER, "image2D")) {
            //ANARI has no combined metallic/roughness parameter, one sampler for each channel
            //of the glTF packing : roughness in the green, metallic in the blue
            pb.setRoughness(TextureMapper.mapChannel(state, metallicRoughnessTexture, 1, (float) material.getRoughnessFactor()));
            pb.setMetallic(TextureMapper.mapChannel(state, metallicRoughnessTexture, 2, (float) material.getMetallicFactor()));
        }

        pb.setIor((float) material.getIOR());
        pb.setTransmission((float) material.getTransmissionFactor());
        final Sampler transmissionTexture = texture(state, material.getTransmissionTexture(), false);
        if (transmissionTexture != null) {
            pb.setTransmission(transmissionTexture);
        }
        pb.setThickness((float) material.getThicknessFactor());
        final Sampler thicknessTexture = texture(state, material.getThicknessTexture(), false);
        if (thicknessTexture != null) {
            pb.setThickness(thicknessTexture);
        }
        pb.setAttenuationDistance((float) material.getAttenuationDistance());
        final float[] attenuationColor = ColorConversion.toFloat3(material.getAttenuationColor());
        pb.setAttenuationColor(attenuationColor[0], attenuationColor[1], attenuationColor[2]);

        mapCommonPhysicallyBased(state, material, pb);
        return pb;
    }

    private static Material.PhysicallyBased mapPBRSG(AnariState state, PBRSG material) throws Throwable {
        final Material.PhysicallyBased pb = state.device.newMaterial(Material.SubType.PHYSICALLYBASED);

        setBaseColor(state, pb, material.getDiffuseFactor(), material.getDiffuseTexture());

        //specular-glossiness has no metalness concept: assume dielectric
        pb.setMetallic(0f);
        pb.setRoughness((float) (1.0 - material.getGlossinessFactor()));

        final float[] specular = ColorConversion.toFloat3(material.getSpecularFactor());
        pb.setSpecular(1.0f);
        pb.setSpecularColor(specular[0], specular[1], specular[2]);

        mapCommonPhysicallyBased(state, material, pb);
        return pb;
    }

    private static void mapCommonPhysicallyBased(AnariState state, org.apache.sis.scene.material.Material material, Material.PhysicallyBased pb) throws Throwable {
        final Sampler emissiveTexture = texture(state, material.getEmissiveTexture());
        if (emissiveTexture != null) {
            pb.setEmissive(emissiveTexture);
        } else {
            final float[] emissive = ColorConversion.toFloat3(material.getEmissiveFactor());
            pb.setEmissive(emissive[0], emissive[1], emissive[2]);
        }

        final Sampler occlusionTexture = texture(state, material.getOcclusionTexture(), false);
        if (occlusionTexture != null) {
            pb.setOcclusion(occlusionTexture);
        }

        final Texture normalTexture = material.getNormalTexture();
        if (normalTexture != null && state.capabilities().supports(DataType.SAMPLER, "image2D")) {
            pb.setNormal(TextureMapper.mapNormal(state, normalTexture, (float) material.getNormalScale()));
        }

        pb.setAlphaMode(toAlphaMode(material.getAlphaMode()));
        pb.setAlphaCutOff((float) material.getAlphaCutoff());
        pb.commit();
    }
}
