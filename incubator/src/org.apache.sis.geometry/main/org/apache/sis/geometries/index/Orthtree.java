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
package org.apache.sis.geometries.index;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.opengis.geometry.Envelope;
import org.apache.sis.geometries.operation.Intersection;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.Vector;
import org.apache.sis.util.ArgumentChecks;


/**
 * A tree dividing a box in 2<sup><var>n</var></sup> equal boxes at each level, in <var>n</var> dimensions:
 * a quadtree in 2 dimensions, an octree in 3 dimensions. A node holding more than a given number of items
 * is split, and its items move to the children whose regions contain their whole boxes.
 * The queries visit only the nodes whose regions meet the queried region.
 *
 * <ul>
 *   <li>A node is split when it holds more than the node capacity, unless it is at the maximal depth.</li>
 *   <li>An item crossing the boundary between two regions stays in the node containing both.</li>
 *   <li>The nodes are removed when they become empty; non-empty nodes are not merged back.</li>
 *   <li>The items are compared with {@code equals}: an item is held at most once.</li>
 *   <li>This class is not thread-safe.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 * @param <T> type of the items.
 *
 * @see <a href="https://en.wikipedia.org/wiki/Quadtree">Quadtree</a>
 * @see <a href="https://en.wikipedia.org/wiki/Octree">Octree</a>
 */
public final class Orthtree<T> {

    /**
     * Default maximal depth of the tree, the root having a depth of 0.
     */
    public static final int DEFAULT_MAX_DEPTH = 16;

    /**
     * Default number of items a node can hold before being split.
     */
    public static final int DEFAULT_NODE_CAPACITY = 8;

    /**
     * Maximal depth of the tree, the root having a depth of 0.
     */
    private final int maxDepth;

    /**
     * Number of items a node can hold before being split.
     */
    private final int nodeCapacity;

    /**
     * The node covering the whole region of this tree.
     */
    private final Node<T> root;

    /**
     * The node holding each item.
     */
    private final Map<T, Node<T>> locations = new HashMap<>();

    /**
     * Creates an empty tree covering the given region, with the {@linkplain #DEFAULT_MAX_DEPTH default maximal depth}
     * and the {@linkplain #DEFAULT_NODE_CAPACITY default node capacity}.
     *
     * @param  region  the region covered by this tree.
     */
    public Orthtree(final Envelope region) {
        this(region, DEFAULT_MAX_DEPTH, DEFAULT_NODE_CAPACITY);
    }

    /**
     * Creates an empty tree covering the given region, with the {@linkplain #DEFAULT_NODE_CAPACITY default node capacity}.
     *
     * @param  region    the region covered by this tree.
     * @param  maxDepth  maximal depth of the tree, 0 for a single node.
     */
    public Orthtree(final Envelope region, final int maxDepth) {
        this(region, maxDepth, DEFAULT_NODE_CAPACITY);
    }

    /**
     * Creates an empty tree covering the given region.
     *
     * @param  region        the region covered by this tree.
     * @param  maxDepth      maximal depth of the tree, 0 for a single node.
     * @param  nodeCapacity  number of items a node can hold before being split, at least 1.
     */
    public Orthtree(final Envelope region, final int maxDepth, final int nodeCapacity) {
        ArgumentChecks.ensurePositive("maxDepth", maxDepth);
        ArgumentChecks.ensureStrictlyPositive("nodeCapacity", nodeCapacity);
        this.maxDepth     = maxDepth;
        this.nodeCapacity = nodeCapacity;
        this.root = new Node<>(null, -1, new GeneralEnvelope(region));
    }

    /**
     * Returns the region covered by this tree.
     *
     * @return a copy of the region covered by this tree.
     */
    public Envelope getRegion() {
        return new GeneralEnvelope(root.region);
    }

    /**
     * Returns the number of items in this tree.
     *
     * @return number of items.
     */
    public int size() {
        return locations.size();
    }

    /**
     * Returns whether this tree has no item.
     *
     * @return whether this tree is empty.
     */
    public boolean isEmpty() {
        return locations.isEmpty();
    }

    /**
     * Inserts an item with its box. An item already in this tree is moved to the new box.
     *
     * @param  item  the item to insert.
     * @param  box   the box of the item, of the dimension of this tree.
     * @return {@code true} if the item has been inserted, or {@code false} if the box is outside the region of this tree.
     */
    public boolean insert(final T item, final Envelope box) {
        ArgumentChecks.ensureDimensionMatches("box", root.region.getDimension(), box);
        if (!root.region.contains(box, true)) {
            return false;
        }
        remove(item);
        Node<T> node = root;
        while (node.children != null) {
            final int index = node.childIndex(box);
            if (index < 0) {
                break;          // The box crosses the boundaries of the children.
            }
            node = node.child(index);
        }
        node.items.put(item, new GeneralEnvelope(box));
        locations.put(item, node);
        if (node.children == null) {
            split(node);
        }
        return true;
    }

    /**
     * Moves the items of the given leaf to its children if it holds more than the node capacity,
     * then splits the children the same way.
     */
    private void split(final Node<T> node) {
        if (node.items.size() <= nodeCapacity || node.depth >= maxDepth) {
            return;
        }
        node.createChildren();
        final Iterator<Map.Entry<T, GeneralEnvelope>> it = node.items.entrySet().iterator();
        while (it.hasNext()) {
            final Map.Entry<T, GeneralEnvelope> entry = it.next();
            final int index = node.childIndex(entry.getValue());
            if (index >= 0) {
                final Node<T> child = node.child(index);
                child.items.put(entry.getKey(), entry.getValue());
                locations.put(entry.getKey(), child);
                it.remove();
            }
        }
        for (final Node<T> child : node.children) {
            if (child != null) split(child);
        }
    }

    /**
     * Removes an item.
     *
     * @param  item  the item to remove.
     * @return whether the item was in this tree.
     */
    public boolean remove(final T item) {
        Node<T> node = locations.remove(item);
        if (node == null) {
            return false;
        }
        node.items.remove(item);
        while (node.parent != null && node.isEmpty()) {
            final Node<T> parent = node.parent;
            parent.children[node.index] = null;
            if (!parent.hasChildren()) {
                parent.children = null;         // The parent becomes a leaf again.
            }
            node = parent;
        }
        return true;
    }

    /**
     * Returns the depth of the deepest node, the root having a depth of 0.
     */
    final int depth() {
        int depth = 0;
        final Deque<Node<T>> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            final Node<T> node = stack.pop();
            depth = Math.max(depth, node.depth);
            if (node.children != null) {
                for (final Node<T> child : node.children) {
                    if (child != null) stack.push(child);
                }
            }
        }
        return depth;
    }

    /**
     * Returns the items whose boxes intersect the given region, boundaries included.
     *
     * @param  region  the region to query, of the dimension of this tree.
     * @return the items whose boxes intersect the region.
     */
    public List<T> intersecting(final Envelope region) {
        final List<T> result = new ArrayList<>();
        visit((node) -> node.region.intersects(region, true), (item, box) -> {
            if (box.intersects(region, true)) result.add(item);
        });
        return result;
    }

    /**
     * Returns the items whose boxes are inside the given region, boundaries included.
     *
     * @param  region  the region to query, of the dimension of this tree.
     * @return the items whose boxes are inside the region.
     */
    public List<T> within(final Envelope region) {
        final GeneralEnvelope query = new GeneralEnvelope(region);
        final List<T> result = new ArrayList<>();
        visit((node) -> node.region.intersects(region, true), (item, box) -> {
            if (query.contains(box, true)) result.add(item);
        });
        return result;
    }

    /**
     * Returns the items whose boxes are crossed by the given ray, the nearest first.
     *
     * @param  origin     start of the ray.
     * @param  direction  direction of the ray, not zero.
     * @return the items whose boxes are crossed by the ray, by increasing distance from the origin.
     *
     * @see Intersection#rayBox(Vector, Vector, Envelope)
     */
    public List<T> raycast(final Vector<?> origin, final Vector<?> direction) {
        final Map<T, Double> hits = new LinkedHashMap<>();
        visit((node) -> !Intersection.rayBox(origin, direction, node.region).isEmpty(), (item, box) -> {
            final Intersection.RayInterval hit = Intersection.rayBox(origin, direction, box);
            if (!hit.isEmpty()) hits.put(item, hit.start());
        });
        final List<T> result = new ArrayList<>(hits.keySet());
        result.sort(Comparator.comparingDouble(hits::get));
        return result;
    }

    /**
     * Visits the items of the nodes accepted by the given filter, the children of a node being visited
     * only if that node is accepted.
     */
    private void visit(final Predicate<Node<T>> filter,
                       final BiConsumer<T, GeneralEnvelope> action)
    {
        final Deque<Node<T>> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            final Node<T> node = stack.pop();
            if (filter.test(node)) {
                node.items.forEach(action);
                if (node.children != null) {
                    for (final Node<T> child : node.children) {
                        if (child != null) stack.push(child);
                    }
                }
            }
        }
    }

    /**
     * A node of the tree: a region, the items held in this region but in none of its children, and the children.
     */
    private static final class Node<T> {
        /** The node containing this node, or {@code null} for the root. */
        final Node<T> parent;

        /** Index of this node in the children of its parent, or -1 for the root. */
        final int index;

        /** Depth of this node, the root having a depth of 0. */
        final int depth;

        /** The region covered by this node. */
        final GeneralEnvelope region;

        /** The items of this node with their boxes, in insertion order. */
        final Map<T, GeneralEnvelope> items = new LinkedHashMap<>();

        /** The 2<sup><var>n</var></sup> children, created when needed, or {@code null} for a leaf. */
        Node<T>[] children;

        Node(final Node<T> parent, final int index, final GeneralEnvelope region) {
            this.parent = parent;
            this.index  = index;
            this.depth  = (parent != null) ? parent.depth + 1 : 0;
            this.region = region;
        }

        /**
         * Returns whether this node has no item and no child.
         */
        boolean isEmpty() {
            return items.isEmpty() && !hasChildren();
        }

        /**
         * Returns whether this node has at least one child.
         */
        boolean hasChildren() {
            if (children != null) {
                for (final Node<T> child : children) {
                    if (child != null) return true;
                }
            }
            return false;
        }

        /**
         * Makes this leaf a node with children, none of them created yet.
         */
        @SuppressWarnings("unchecked")
        void createChildren() {
            children = new Node[1 << region.getDimension()];
        }

        /**
         * Returns the index of the child whose region contains the whole box, or -1 if the box crosses
         * the middle of this region on an axis. Bit <var>i</var> of the index is set for the upper half on axis <var>i</var>.
         */
        int childIndex(final Envelope box) {
            int index = 0;
            for (int i = 0; i < region.getDimension(); i++) {
                final double median = region.getMedian(i);
                if (box.getMinimum(i) >= median) {
                    index |= (1 << i);
                } else if (box.getMaximum(i) > median) {
                    return -1;
                }
            }
            return index;
        }

        /**
         * Returns the child at the given index, created if it does not exist yet.
         */
        Node<T> child(final int index) {
            final int dimension = region.getDimension();
            if (children == null) {
                createChildren();
            }
            Node<T> child = children[index];
            if (child == null) {
                final GeneralEnvelope bounds = new GeneralEnvelope(region);
                for (int i = 0; i < dimension; i++) {
                    final double median = region.getMedian(i);
                    if ((index & (1 << i)) != 0) {
                        bounds.setRange(i, median, region.getMaximum(i));
                    } else {
                        bounds.setRange(i, region.getMinimum(i), median);
                    }
                }
                child = new Node<>(this, index, bounds);
                children[index] = child;
            }
            return child;
        }
    }
}
