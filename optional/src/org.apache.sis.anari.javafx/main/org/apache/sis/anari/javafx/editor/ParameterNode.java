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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.sis.anari.introspection.AnariParameter;

/**
 * Parameters of the same name, or a group of the parameters whose names start with the same prefix.
 * The parameters are arranged in a tree by splitting their names in parts :
 *
 * <ul>
 *   <li>If a name contains {@value #SEPARATOR}, the names are split at this separator only,
 *       {@code parent:child} is a child of {@code parent}.</li>
 *   <li>Otherwise the names are split before the upper case letters, {@code fogColor} is a child of
 *       {@code fog}. A group of a single item is merged with it : {@code baseColor} alone stays one node.</li>
 *   <li>A missing parent is a group without parameter.</li>
 *   <li>The nodes are in the order of the first parameter of each node, a parameter or one of its children.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
final class ParameterNode {

    /** Separator between the name of a parent parameter and the name of a child parameter. */
    static final char SEPARATOR = ':';

    /** Full name of the parameter, or prefix shared by the children of a group. */
    final String name;
    /** Parts of the name added by this node to the name of its parent, as written in the name. */
    private String part;
    /** Number of parents. */
    private int depth;
    /** Whether the names are split at upper case letters instead of the separator. */
    private final boolean words;
    /** Parameter with each type accepted by the device, in the device order. Empty for a group. */
    final List<AnariParameter> variants = new ArrayList<>();
    final List<ParameterNode> children = new ArrayList<>();
    /** Node containing this node, the hidden root node for the nodes without parent. */
    private ParameterNode parent;

    private ParameterNode(String name, String part, boolean words) {
        this.name = name;
        this.part = part;
        this.words = words;
    }

    /**
     * Arrange the parameters in a tree.
     *
     * @return the nodes without parent
     */
    static List<ParameterNode> roots(List<AnariParameter> parameters) {
        final boolean words = parameters.stream().noneMatch(p -> p.name().indexOf(SEPARATOR) >= 0);
        final ParameterNode root = new ParameterNode("", "", words);
        final Map<List<String>, ParameterNode> nodes = new HashMap<>();
        for (AnariParameter p : parameters) {
            final List<String> parts = words ? splitWords(p.name()) : splitParts(p.name());
            ParameterNode node = root;
            for (int i = 1; i <= parts.size(); i++) {
                final ParameterNode parent = node;
                final String part = parts.get(i - 1);
                node = nodes.computeIfAbsent(List.copyOf(parts.subList(0, i)), path -> {
                    final String prefix = parent.name.isEmpty() ? part : parent.name + (words ? "" : SEPARATOR) + part;
                    final ParameterNode child = new ParameterNode(prefix, part, words);
                    child.parent = parent;
                    parent.children.add(child);
                    return child;
                });
            }
            node.variants.add(p);
        }
        if (words) root.merge();
        root.setDepth(-1);
        return root.children;
    }

    /**
     * Split a name at the separator, or nowhere if a part would be empty.
     */
    private static List<String> splitParts(String name) {
        final List<String> parts = List.of(name.split(String.valueOf(SEPARATOR), -1));
        return parts.contains("") ? List.of(name) : parts;
    }

    /**
     * Split a name before each upper case letter which starts a word :
     * after a lower case letter or a digit, or at the end of a sequence of upper case letters.
     */
    static List<String> splitWords(String name) {
        final List<String> parts = new ArrayList<>();
        int start = 0;
        for (int i = 1; i < name.length(); i++) {
            final char c = name.charAt(i);
            if (!Character.isUpperCase(c)) continue;
            final char previous = name.charAt(i - 1);
            final boolean acronymEnd = Character.isUpperCase(previous)
                    && i + 1 < name.length() && Character.isLowerCase(name.charAt(i + 1));
            if (Character.isLowerCase(previous) || Character.isDigit(previous) || acronymEnd) {
                parts.add(name.substring(start, i));
                start = i;
            }
        }
        parts.add(name.substring(start));
        return parts;
    }

    /**
     * Merge the children which are groups of a single node with that node, at all depths.
     */
    private void merge() {
        for (int i = 0; i < children.size(); i++) {
            ParameterNode child = children.get(i);
            while (child.variants.isEmpty() && child.children.size() == 1) {
                final ParameterNode single = child.children.getFirst();
                single.part = child.part + single.part;
                child = single;
            }
            child.parent = this;
            children.set(i, child);
            child.merge();
        }
    }

    private void setDepth(int depth) {
        this.depth = depth;
        for (ParameterNode child : children) {
            child.setDepth(depth + 1);
        }
    }

    /**
     * @return number of parents
     */
    int depth() {
        return depth;
    }

    /**
     * @return node containing this node, null for the nodes without parent
     */
    ParameterNode parent() {
        return (parent == null || parent.depth < 0) ? null : parent;
    }

    /**
     * @return whether this node is the last child of its parent
     */
    boolean isLast() {
        return parent == null || parent.children.getLast() == this;
    }

    /**
     * Text shown for this node : the part of the name added to the name of the parent, with an upper case first letter.
     */
    String label() {
        return part.isEmpty() ? part : Character.toUpperCase(part.charAt(0)) + part.substring(1);
    }

    /**
     * @return text describing the parameters of a group
     */
    String groupDescription() {
        return "Parameters starting with " + name + (words ? "" : String.valueOf(SEPARATOR));
    }
}
