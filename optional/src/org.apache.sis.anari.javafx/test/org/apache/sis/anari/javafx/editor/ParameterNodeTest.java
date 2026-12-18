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
package org.apache.sis.anari.javafx.editor;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.introspection.AnariParameter;

/**
 * Tests {@link ParameterNode}.
 *
 * @author Johann Sorel
 */
public class ParameterNodeTest {

    private static AnariParameter parameter(String name, DataType type) {
        return new AnariParameter(name, type, "", null, null, null, List.of(), false);
    }

    private static List<String> labels(List<ParameterNode> nodes) {
        return nodes.stream().map(ParameterNode::label).toList();
    }

    /**
     * Names containing the separator are split at the separator only, a missing parent is a group.
     */
    @Test
    public void testSeparator() {
        final List<ParameterNode> roots = ParameterNode.roots(List.of(
                parameter("pixelSamples", DataType.INT32),
                parameter("denoise:mode", DataType.STRING),
                parameter("denoise", DataType.BOOL),
                parameter("ao:samples", DataType.INT32),
                parameter("denoise:strength", DataType.FLOAT32),
                parameter("debug:view:normals", DataType.BOOL),
                parameter("denoise", DataType.STRING),
                parameter(":odd", DataType.BOOL),
                parameter("odd:", DataType.BOOL)));
        assertEquals(List.of("PixelSamples", "Denoise", "Ao", "Debug", ":odd", "Odd:"), labels(roots));
        final ParameterNode denoise = roots.get(1);
        assertEquals(List.of(DataType.BOOL, DataType.STRING), denoise.variants.stream().map(AnariParameter::type).toList());
        assertEquals(List.of("Mode", "Strength"), labels(denoise.children));
        assertSame(denoise, denoise.children.getFirst().parent());
        assertNull(denoise.parent());
        assertFalse(denoise.children.getFirst().isLast());
        assertTrue(denoise.children.getLast().isLast());
        assertFalse(denoise.isLast());
        assertTrue(roots.getLast().isLast());
        assertEquals("denoise:mode", denoise.children.getFirst().name);
        assertEquals(1, denoise.children.getFirst().depth());

        final ParameterNode ao = roots.get(2);
        assertTrue(ao.variants.isEmpty());
        assertEquals("Parameters starting with ao:", ao.groupDescription());
        assertEquals(List.of("Samples"), labels(ao.children));

        final ParameterNode view = roots.get(3).children.getFirst();
        assertEquals("debug:view", view.name);
        assertEquals("View", view.label());
        assertTrue(view.variants.isEmpty());
        final ParameterNode normals = view.children.getFirst();
        assertEquals("Normals", normals.label());
        assertSame(view, normals.parent());
        assertEquals(2, normals.depth());
        assertEquals(0, roots.get(4).depth());
        assertEquals(0, roots.get(5).depth());
    }

    /**
     * Without separator, names are split at upper case letters and groups of a single node are merged with it.
     * Labels start with an upper case letter.
     */
    @Test
    public void testWords() {
        final List<ParameterNode> roots = ParameterNode.roots(List.of(
                parameter("ambientColor", DataType.FLOAT32_VEC3),
                parameter("background", DataType.FLOAT32_VEC4),
                parameter("fogMode", DataType.STRING),
                parameter("ambientRadiance", DataType.FLOAT32),
                parameter("fogColorSource", DataType.STRING),
                parameter("fogColor", DataType.FLOAT32_VEC3),
                parameter("baseColor", DataType.FLOAT32_VEC3),
                parameter("clearcoatRoughness", DataType.FLOAT32),
                parameter("clearcoat", DataType.FLOAT32),
                parameter("taskGrainSizeWidth", DataType.INT32),
                parameter("taskGrainSizeHeight", DataType.INT32),
                parameter("iridescenceIOR", DataType.FLOAT32),
                parameter("iridescence", DataType.FLOAT32)));
        assertEquals(List.of("Ambient", "Background", "Fog", "BaseColor", "Clearcoat", "TaskGrainSize", "Iridescence"), labels(roots));
        final ParameterNode ambient = roots.get(0);
        assertTrue(ambient.variants.isEmpty());
        assertEquals("Parameters starting with ambient", ambient.groupDescription());
        assertEquals(List.of("Color", "Radiance"), labels(ambient.children));
        assertEquals("ambientRadiance", ambient.children.get(1).name);

        final ParameterNode fog = roots.get(2);
        assertEquals(List.of("Mode", "Color"), labels(fog.children));
        final ParameterNode color = fog.children.get(1);
        assertEquals("fogColor", color.name);
        assertEquals(1, color.variants.size());
        assertEquals(List.of("Source"), labels(color.children));
        assertEquals(2, color.children.getFirst().depth());

        assertEquals("baseColor", roots.get(3).name);
        assertEquals(1, roots.get(3).variants.size());
        assertTrue(roots.get(3).children.isEmpty());
        assertEquals(List.of("Roughness"), labels(roots.get(4).children));

        final ParameterNode task = roots.get(5);
        assertEquals("taskGrainSize", task.name);
        assertTrue(task.variants.isEmpty());
        assertEquals(List.of("Width", "Height"), labels(task.children));
        assertSame(task, task.children.getFirst().parent());
        assertEquals(1, task.children.getFirst().depth());
        assertEquals(List.of("IOR"), labels(roots.get(6).children));
    }

    /**
     * Words start at an upper case letter after a lower case letter or a digit, or at the end of an acronym.
     */
    @Test
    public void testSplitWords() {
        assertEquals(List.of("max", "IOR", "Scale"), ParameterNode.splitWords("maxIORScale"));
        assertEquals(List.of("attribute0"), ParameterNode.splitWords("attribute0"));
        assertEquals(List.of("ray2", "Dir"), ParameterNode.splitWords("ray2Dir"));
        assertEquals(List.of("Name"), ParameterNode.splitWords("Name"));
        assertEquals(List.of("ior"), ParameterNode.splitWords("ior"));
    }

    /**
     * Type names are shortened for the toggle buttons.
     */
    @Test
    public void testShortTypeName() {
        assertEquals("f32", TypeSelector.shortName(DataType.FLOAT32));
        assertEquals("f32x3", TypeSelector.shortName(DataType.FLOAT32_VEC3));
        assertEquals("u32", TypeSelector.shortName(DataType.UINT32));
        assertEquals("i32", TypeSelector.shortName(DataType.INT32));
        assertEquals("str", TypeSelector.shortName(DataType.STRING));
        assertEquals("bool", TypeSelector.shortName(DataType.BOOL));
    }
}
