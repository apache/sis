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
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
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
 *   <li>A box is read with {@link Envelope#getMinimum(int)} and {@link Envelope#getMaximum(int)}:
 *       a box crossing the anti-meridian covers the whole range of the axis.</li>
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
     * Number of dimensions of the tree.
     */
    private final int dimension;

    /**
     * Reference system of the region given at construction, or {@code null} if none.
     */
    private final CoordinateReferenceSystem crs;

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
     * The entry of each item, telling where the item is.
     */
    private final Map<T, Entry<T>> locations = new HashMap<>();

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
        this.dimension    = region.getDimension();
        this.crs          = region.getCoordinateReferenceSystem();
        this.maxDepth     = maxDepth;
        this.nodeCapacity = nodeCapacity;
        this.root = new Node<>(null, -1, bounds(region));
    }

    /**
     * Returns the minimums then the maximums of the given box.
     */
    private static double[] bounds(final Envelope box) {
        final int dimension = box.getDimension();
        final double[] bounds = new double[2 * dimension];
        for (int i = 0; i < dimension; i++) {
            bounds[i] = box.getMinimum(i);
            bounds[i + dimension] = box.getMaximum(i);
        }
        return bounds;
    }

    /**
     * Returns whether two boxes given by their bounds intersect, boundaries included.
     * Each box starts at the given offset in its array.
     */
    private static boolean intersects(final double[] a, final int ia, final double[] b, final int ib, final int dimension) {
        for (int i = 0; i < dimension; i++) {
            if (!(a[ia + i] <= b[ib + i + dimension] && a[ia + i + dimension] >= b[ib + i])) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns whether the outer box contains the inner box, boundaries included.
     * Each box starts at the given offset in its array.
     */
    private static boolean contains(final double[] outer, final int io, final double[] inner, final int ii, final int dimension) {
        for (int i = 0; i < dimension; i++) {
            if (!(inner[ii + i] >= outer[io + i] && inner[ii + i + dimension] <= outer[io + i + dimension])) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns the square of the distance from a point to the nearest point of a box, 0 if the point is inside.
     * The box starts at the given offset in its array.
     */
    private static double distanceSquared(final double[] point, final double[] box, final int offset, final int dimension) {
        double sum = 0;
        for (int i = 0; i < dimension; i++) {
            final double p = point[i];
            final double d = Math.max(Math.max(box[offset + i] - p, p - box[offset + i + dimension]), 0);
            sum += d * d;
        }
        return sum;
    }

    /**
     * Returns the region covered by this tree.
     *
     * @return a copy of the region covered by this tree.
     */
    public Envelope getRegion() {
        final GeneralEnvelope region = new GeneralEnvelope(dimension);
        region.setEnvelope(root.bounds);
        region.setCoordinateReferenceSystem(crs);
        return region;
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
        ArgumentChecks.ensureDimensionMatches("box", dimension, box);
        final double[] bounds = bounds(box);
        if (!contains(root.bounds, 0, bounds, 0, dimension)) {
            return false;
        }
        Entry<T> entry = locations.get(item);
        if (entry != null) {
            detach(entry);
        } else {
            entry = new Entry<>(item);
            locations.put(item, entry);
        }
        Node<T> node = root;
        while (node.children != null) {
            final int index = node.childIndex(bounds, 0);
            if (index < 0) {
                break;          // The box crosses the boundaries of the children.
            }
            node = node.child(index);
        }
        node.add(entry, bounds, 0);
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
        if (node.count <= nodeCapacity || node.depth >= maxDepth) {
            return;
        }
        node.moveToChildren();
        for (final Node<T> child : node.children) {
            if (child != null) split(child);
        }
    }

    /**
     * Inserts many items with their boxes. This is faster than inserting the items one by one:
     * the items are distributed from the root to the leaves, each node being split at most once.
     * Items already in this tree are moved to their new boxes.
     *
     * @param  items  the items to insert, each with its box of the dimension of this tree.
     * @return number of items inserted, the items whose boxes are outside the region of this tree being ignored.
     */
    public int insertAll(final Map<? extends T, ? extends Envelope> items) {
        final int stride = 2 * dimension;
        @SuppressWarnings("unchecked")
        final Entry<T>[] entries = new Entry[items.size()];
        final double[] boxes = new double[entries.length * stride];
        int count = 0;
        for (final Map.Entry<? extends T, ? extends Envelope> e : items.entrySet()) {
            final T item = e.getKey();
            final Envelope box = e.getValue();
            ArgumentChecks.ensureDimensionMatches("box", dimension, box);
            final int offset = count * stride;
            for (int i = 0; i < dimension; i++) {
                boxes[offset + i] = box.getMinimum(i);
                boxes[offset + i + dimension] = box.getMaximum(i);
            }
            if (contains(root.bounds, 0, boxes, offset, dimension)) {
                Entry<T> entry = locations.get(item);
                if (entry != null) {
                    detach(entry);
                } else {
                    entry = new Entry<>(item);
                    locations.put(item, entry);
                }
                entries[count++] = entry;
            }
        }
        @SuppressWarnings("unchecked")
        final Entry<T>[] buffer = new Entry[count];
        load(root, entries, boxes, 0, count, buffer, new double[count * stride]);
        return count;
    }

    /**
     * Adds the entries from {@code from} inclusive to {@code to} exclusive in the given node or its descendants.
     * The entries and their boxes are reordered by child, using the buffers for the reordering.
     */
    private void load(final Node<T> node, final Entry<T>[] entries, final double[] boxes, final int from, final int to,
                      final Entry<T>[] bufferEntries, final double[] bufferBoxes)
    {
        final int stride = 2 * dimension;
        if (node.children == null) {
            if (node.count + (to - from) <= nodeCapacity || node.depth >= maxDepth) {
                for (int i = from; i < to; i++) {
                    node.add(entries[i], boxes, i * stride);
                }
                return;
            }
            node.moveToChildren();
        }
        /*
         * Keep in this node the boxes crossing the boundaries of the children,
         * and count the boxes going in each child.
         */
        final int[] indexes = new int[to - from];
        final int[] starts = new int[node.children.length + 1];
        for (int i = from; i < to; i++) {
            final int index = node.childIndex(boxes, i * stride);
            indexes[i - from] = index;
            if (index < 0) {
                node.add(entries[i], boxes, i * stride);
            } else {
                starts[index + 1]++;
            }
        }
        for (int k = 1; k < starts.length; k++) {
            starts[k] += starts[k - 1];
        }
        /*
         * Group the other boxes by child at the beginning of the range, then load each group in its child.
         */
        final int[] next = Arrays.copyOf(starts, node.children.length);
        for (int i = from; i < to; i++) {
            final int index = indexes[i - from];
            if (index >= 0) {
                final int target = next[index]++;
                bufferEntries[target] = entries[i];
                System.arraycopy(boxes, i * stride, bufferBoxes, target * stride, stride);
            }
        }
        final int moved = starts[node.children.length];
        System.arraycopy(bufferEntries, 0, entries, from, moved);
        System.arraycopy(bufferBoxes, 0, boxes, from * stride, moved * stride);
        for (int k = 0; k < node.children.length; k++) {
            if (starts[k + 1] > starts[k]) {
                load(node.child(k), entries, boxes, from + starts[k], from + starts[k + 1], bufferEntries, bufferBoxes);
            }
        }
    }

    /**
     * Removes an item.
     *
     * @param  item  the item to remove.
     * @return whether the item was in this tree.
     */
    public boolean remove(final T item) {
        final Entry<T> entry = locations.remove(item);
        if (entry == null) {
            return false;
        }
        detach(entry);
        return true;
    }

    /**
     * Removes the given entry from its node, and removes the nodes which become empty.
     */
    private void detach(final Entry<T> entry) {
        Node<T> node = entry.node;
        node.removeAt(entry.slot);
        while (node.parent != null && node.isEmpty()) {
            final Node<T> parent = node.parent;
            parent.children[node.index] = null;
            if (!parent.hasChildren()) {
                parent.children = null;         // The parent becomes a leaf again.
            }
            node = parent;
        }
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
            node.pushChildren(stack);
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
        ArgumentChecks.ensureDimensionMatches("region", dimension, region);
        return search(bounds(region), false);
    }

    /**
     * Returns the items whose boxes are inside the given region, boundaries included.
     *
     * @param  region  the region to query, of the dimension of this tree.
     * @return the items whose boxes are inside the region.
     */
    public List<T> within(final Envelope region) {
        ArgumentChecks.ensureDimensionMatches("region", dimension, region);
        return search(bounds(region), true);
    }

    /**
     * Returns the items whose boxes are inside the query if {@code within} is true,
     * or intersect the query otherwise.
     */
    private List<T> search(final double[] query, final boolean within) {
        final int stride = 2 * dimension;
        final List<T> result = new ArrayList<>();
        final Deque<Node<T>> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            final Node<T> node = stack.pop();
            if (intersects(node.bounds, 0, query, 0, dimension)) {
                for (int slot = 0; slot < node.count; slot++) {
                    final int offset = slot * stride;
                    if (within ? contains(query, 0, node.boxes, offset, dimension)
                               : intersects(node.boxes, offset, query, 0, dimension))
                    {
                        result.add(node.entries[slot].item);
                    }
                }
                node.pushChildren(stack);
            }
        }
        return result;
    }

    /**
     * Returns the items whose boxes are crossed by the given ray, the nearest first.
     *
     * @param  origin     start of the ray.
     * @param  direction  direction of the ray, not zero.
     * @return the items whose boxes are crossed by the ray, by increasing distance from the origin.
     *
     * @see Intersection#rayBox(Vector, Vector, double[], int)
     */
    public List<T> raycast(final Vector<?> origin, final Vector<?> direction) {
        final int stride = 2 * dimension;
        final List<Hit<T>> hits = new ArrayList<>();
        final Deque<Node<T>> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            final Node<T> node = stack.pop();
            if (!Intersection.rayBox(origin, direction, node.bounds, 0).isEmpty()) {
                for (int slot = 0; slot < node.count; slot++) {
                    final Intersection.RayInterval hit = Intersection.rayBox(origin, direction, node.boxes, slot * stride);
                    if (!hit.isEmpty()) {
                        hits.add(new Hit<>(node.entries[slot].item, hit.start()));
                    }
                }
                node.pushChildren(stack);
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::distance));
        final List<T> result = new ArrayList<>(hits.size());
        for (final Hit<T> hit : hits) {
            result.add(hit.item());
        }
        return result;
    }

    /**
     * Returns the items whose boxes are the nearest to the given point, the nearest first.
     * The distance to a box is the Euclidean distance to its nearest point, 0 if the point is inside.
     *
     * <ul>
     *   <li>Items at the same distance are in no particular order.</li>
     *   <li>All the items are returned if this tree holds fewer than {@code count} items.</li>
     * </ul>
     *
     * @param  point  the point, of the dimension of this tree.
     * @param  count  maximal number of items to return.
     * @return at most {@code count} items, by increasing distance from the point.
     */
    public List<T> nearest(final Vector<?> point, final int count) {
        final double[] position = point.toArrayDouble();
        ArgumentChecks.ensureDimensionMatches("point", dimension, position);
        ArgumentChecks.ensurePositive("count", count);
        if (count == 0) {
            return new ArrayList<>();
        }
        final int stride = 2 * dimension;
        /*
         * The nodes to visit, nearest first, and the best items found so far, farthest first.
         * A node or an item is ignored if it is not nearer than the farthest of `count` best items.
         */
        final PriorityQueue<Candidate<T>> nodes = new PriorityQueue<>(Comparator.comparingDouble(Candidate::distance));
        final PriorityQueue<Hit<T>> best = new PriorityQueue<>(Comparator.comparingDouble((Hit<T> hit) -> hit.distance()).reversed());
        nodes.add(new Candidate<>(distanceSquared(position, root.bounds, 0, dimension), root));
        double limit = Double.POSITIVE_INFINITY;
        while (!nodes.isEmpty()) {
            final Candidate<T> candidate = nodes.poll();
            if (candidate.distance() >= limit) {
                break;          // No remaining node can contain a nearer item.
            }
            final Node<T> node = candidate.node();
            for (int slot = 0; slot < node.count; slot++) {
                final double distance = distanceSquared(position, node.boxes, slot * stride, dimension);
                if (distance < limit) {
                    if (best.size() == count) {
                        best.poll();
                    }
                    best.add(new Hit<>(node.entries[slot].item, distance));
                    if (best.size() == count) {
                        limit = best.peek().distance();
                    }
                }
            }
            if (node.children != null) {
                for (final Node<T> child : node.children) {
                    if (child != null) {
                        final double distance = distanceSquared(position, child.bounds, 0, dimension);
                        if (distance < limit) {
                            nodes.add(new Candidate<>(distance, child));
                        }
                    }
                }
            }
        }
        @SuppressWarnings("unchecked")
        final T[] items = (T[]) new Object[best.size()];
        for (int i = items.length; --i >= 0;) {
            items[i] = best.poll().item();
        }
        return new ArrayList<>(Arrays.asList(items));
    }

    /**
     * A node waiting in the queue of the nearest neighbor search.
     * The distance to a node is never greater than the distance to anything it contains.
     *
     * @param distance  square of the distance from the searched point.
     * @param node      the node.
     */
    private record Candidate<T>(double distance, Node<T> node) {
    }

    /**
     * An item found by a query, with its distance.
     */
    private record Hit<T>(T item, double distance) {
    }

    /**
     * An item with its place in the tree.
     */
    private static final class Entry<T> {
        /** The item. */
        final T item;

        /** The node holding the item. */
        Node<T> node;

        /** Index of the item in the arrays of its node. */
        int slot;

        Entry(final T item) {
            this.item = item;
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

        /** The minimums then the maximums of the region covered by this node. */
        final double[] bounds;

        /** The entries of the items held by this node, valid from 0 inclusive to {@link #count} exclusive. */
        Entry<T>[] entries;

        /** The bounds of the boxes of the items, 2<var>n</var> values for each entry at the same index. */
        double[] boxes;

        /** Number of items held by this node. */
        int count;

        /** The 2<sup><var>n</var></sup> children, created when needed, or {@code null} for a leaf. */
        Node<T>[] children;

        Node(final Node<T> parent, final int index, final double[] bounds) {
            this.parent = parent;
            this.index  = index;
            this.depth  = (parent != null) ? parent.depth + 1 : 0;
            this.bounds = bounds;
        }

        /**
         * Returns whether this node has no item and no child.
         */
        boolean isEmpty() {
            return count == 0 && !hasChildren();
        }

        /**
         * Adds an entry, with the box starting at the given offset in the given array.
         */
        @SuppressWarnings("unchecked")
        void add(final Entry<T> entry, final double[] box, final int offset) {
            final int stride = bounds.length;
            if (entries == null) {
                entries = new Entry[4];
                boxes = new double[4 * stride];
            } else if (count == entries.length) {
                entries = Arrays.copyOf(entries, count * 2);
                boxes = Arrays.copyOf(boxes, count * 2 * stride);
            }
            System.arraycopy(box, offset, boxes, count * stride, stride);
            entries[count] = entry;
            entry.node = this;
            entry.slot = count++;
        }

        /**
         * Removes the entry at the given index by moving the last entry there.
         */
        void removeAt(final int slot) {
            final int last = --count;
            if (slot != last) {
                final Entry<T> moved = entries[last];
                entries[slot] = moved;
                moved.slot = slot;
                System.arraycopy(boxes, last * bounds.length, boxes, slot * bounds.length, bounds.length);
            }
            entries[last] = null;
            if (last == 0) {
                entries = null;             // Release the arrays of a node which became empty.
                boxes = null;
            }
        }

        /**
         * Makes this leaf a node with children, and moves to the children the items whose boxes fit in one of them.
         * The children are not split.
         */
        void moveToChildren() {
            createChildren();
            for (int slot = count; --slot >= 0;) {          // Backward because removing moves the last entry.
                final int index = childIndex(boxes, slot * bounds.length);
                if (index >= 0) {
                    child(index).add(entries[slot], boxes, slot * bounds.length);
                    removeAt(slot);
                }
            }
        }

        /**
         * Pushes the existing children of this node on the given stack.
         */
        void pushChildren(final Deque<Node<T>> stack) {
            if (children != null) {
                for (final Node<T> child : children) {
                    if (child != null) stack.push(child);
                }
            }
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
            children = new Node[1 << (bounds.length >>> 1)];
        }

        /**
         * Returns the index of the child whose region contains the whole box starting at the given offset,
         * or -1 if the box crosses
         * the middle of this region on an axis. Bit <var>i</var> of the index is set for the upper half on axis <var>i</var>.
         */
        int childIndex(final double[] box, final int offset) {
            final int dimension = bounds.length >>> 1;
            int index = 0;
            for (int i = 0; i < dimension; i++) {
                final double median = (bounds[i] + bounds[i + dimension]) * 0.5;
                if (box[offset + i] >= median) {
                    index |= (1 << i);
                } else if (box[offset + i + dimension] > median) {
                    return -1;
                }
            }
            return index;
        }

        /**
         * Returns the child at the given index, created if it does not exist yet.
         */
        Node<T> child(final int index) {
            if (children == null) {
                createChildren();
            }
            Node<T> child = children[index];
            if (child == null) {
                final int dimension = bounds.length >>> 1;
                final double[] region = new double[bounds.length];
                for (int i = 0; i < dimension; i++) {
                    final double median = (bounds[i] + bounds[i + dimension]) * 0.5;
                    if ((index & (1 << i)) != 0) {
                        region[i] = median;
                        region[i + dimension] = bounds[i + dimension];
                    } else {
                        region[i] = bounds[i];
                        region[i + dimension] = median;
                    }
                }
                child = new Node<>(this, index, region);
                children[index] = child;
            }
            return child;
        }
    }
}
