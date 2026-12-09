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
 * is split, and its items move to the children whose bounds contain their whole boxes.
 * The queries visit only the nodes whose bounds meet the queried region.
 *
 * <p>The tree is loose by default: the bounds of a node extend beyond its region by a looseness ratio
 * of its size on each side. A box goes to the child containing its center if it fits in the bounds
 * of that child, so a small box crossing the boundary between two regions still goes down the tree.
 * A looseness of 0 makes a strict tree, in which the bounds of a node are its region.</p>
 *
 * <ul>
 *   <li>A node is split when it holds more than the node capacity, unless it is at the maximal depth.</li>
 *   <li>The region grows when a box outside it is inserted: the root becomes a child of a root twice as large,
 *       and the maximal depth increases by one, so the smallest nodes keep the size they had in the initial region.</li>
 *   <li>An item which does not fit in the bounds of a child stays in the node.</li>
 *   <li>The nodes are removed when they become empty; non-empty nodes are not merged back.</li>
 *   <li>The items are compared with {@code equals}: an item is held at most once.</li>
 *   <li>A box is read with {@link Envelope#getMinimum(int)} and {@link Envelope#getMaximum(int)}:
 *       a box crossing the anti-meridian covers the whole range of the axis.</li>
 *   <li>This class is not thread-safe, but queries can run concurrently while the tree is not modified.</li>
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
     * Default ratio of the size of a node by which its bounds extend beyond its region on each side.
     */
    public static final double DEFAULT_LOOSENESS = 0.125;

    /**
     * Number of dimensions of the tree.
     */
    private final int dimension;

    /**
     * Reference system of the region given at construction, or {@code null} if none.
     */
    private final CoordinateReferenceSystem crs;

    /**
     * Maximal depth of the tree, the root having a depth of 0. Increased by one each time the region grows.
     */
    private int maxDepth;

    /**
     * Number of items a node can hold before being split.
     */
    private final int nodeCapacity;

    /**
     * Ratio of the size of a node by which its bounds extend beyond its region on each side, 0 for a strict tree.
     */
    private final double looseness;

    /**
     * The node covering the whole region of this tree.
     */
    private Node<T> root;

    /**
     * The entry of each item, telling where the item is.
     */
    private final Map<T, Entry<T>> locations = new HashMap<>();

    /**
     * Creates an empty tree covering the given region, with the {@linkplain #DEFAULT_MAX_DEPTH default maximal depth},
     * the {@linkplain #DEFAULT_NODE_CAPACITY default node capacity} and the {@linkplain #DEFAULT_LOOSENESS default looseness}.
     *
     * @param  region  the region covered by this tree.
     */
    public Orthtree(final Envelope region) {
        this(region, DEFAULT_MAX_DEPTH, DEFAULT_NODE_CAPACITY, null);
    }

    /**
     * Creates an empty tree covering the given region, with the {@linkplain #DEFAULT_NODE_CAPACITY default node capacity}
     * and the {@linkplain #DEFAULT_LOOSENESS default looseness}.
     *
     * @param  region    the region covered by this tree.
     * @param  maxDepth  maximal depth of the tree in the given region, 0 for a single node.
     */
    public Orthtree(final Envelope region, final int maxDepth) {
        this(region, maxDepth, DEFAULT_NODE_CAPACITY, null);
    }

    /**
     * Creates an empty tree covering the given region, with the {@linkplain #DEFAULT_LOOSENESS default looseness}.
     *
     * @param  region        the region covered by this tree.
     * @param  maxDepth      maximal depth of the tree in the given region, 0 for a single node.
     * @param  nodeCapacity  number of items a node can hold before being split, at least 1.
     */
    public Orthtree(final Envelope region, final int maxDepth, final int nodeCapacity) {
        this(region, maxDepth, nodeCapacity, null);
    }

    /**
     * Creates an empty tree covering the given region.
     *
     * @param  region        the region covered by this tree.
     * @param  maxDepth      maximal depth of the tree in the given region, 0 for a single node.
     * @param  nodeCapacity  number of items a node can hold before being split, at least 1.
     * @param  looseness     ratio of the size of a node by which its bounds extend beyond its region on each side,
     *                       0 for a strict tree, or {@code null} for the {@linkplain #DEFAULT_LOOSENESS default}.
     */
    public Orthtree(final Envelope region, final int maxDepth, final int nodeCapacity, final Double looseness) {
        ArgumentChecks.ensurePositive("maxDepth", maxDepth);
        ArgumentChecks.ensureStrictlyPositive("nodeCapacity", nodeCapacity);
        this.dimension    = region.getDimension();
        this.crs          = region.getCoordinateReferenceSystem();
        this.maxDepth     = maxDepth;
        this.nodeCapacity = nodeCapacity;
        this.looseness    = (looseness != null) ? looseness : DEFAULT_LOOSENESS;
        ArgumentChecks.ensurePositive("looseness", this.looseness);
        ArgumentChecks.ensureFinite("looseness", this.looseness);
        final double[] bounds = bounds(region);
        for (final double value : bounds) {
            ArgumentChecks.ensureFinite("region", value);
        }
        this.root = new Node<>(null, -1, 0, bounds, null, this.looseness);
    }

    /**
     * Returns the minimum of the loose bounds of a region from {@code min} to {@code max}.
     */
    private static double looseMinimum(final double min, final double max, final double looseness) {
        return min - looseness * (max - min);
    }

    /**
     * Returns the maximum of the loose bounds of a region from {@code min} to {@code max}.
     */
    private static double looseMaximum(final double min, final double max, final double looseness) {
        return max + looseness * (max - min);
    }

    /**
     * Returns whether all the bounds of the box starting at the given offset are finite.
     */
    private boolean isFinite(final double[] box, final int offset) {
        for (int i = offset + 2 * dimension; --i >= offset;) {
            if (!Double.isFinite(box[i])) {
                return false;
            }
        }
        return true;
    }

    /**
     * Doubles the region of this tree until it contains the box starting at the given offset.
     * Each time, the root becomes a child of a new root and the maximal depth increases by one.
     * The box must be finite.
     */
    private void grow(final double[] box, final int offset) {
        while (!contains(root.cell, 0, box, offset, dimension)) {
            final double[] old = root.cell;
            final double[] bounds = new double[2 * dimension];
            final double[] center = new double[dimension];
            int index = 0;
            for (int i = 0; i < dimension; i++) {
                final double min = old[i];
                final double max = old[i + dimension];
                double size = max - min;
                if (!(size > 0)) {
                    size = Math.max(Math.max(min - box[offset + i], box[offset + i + dimension] - max), 0);
                }
                if (box[offset + i] < min) {
                    bounds[i] = min - size;         // Grow toward the minimum: the old root is in the upper half.
                    bounds[i + dimension] = max;
                    center[i] = min;
                    index |= (1 << i);
                } else {
                    bounds[i] = min;                // Grow toward the maximum: the old root is in the lower half.
                    bounds[i + dimension] = max + size;
                    center[i] = max;
                }
            }
            final Node<T> grown = new Node<>(null, -1, root.level - 1, bounds, center, looseness);
            if (!root.isEmpty()) {
                grown.createChildren();
                grown.children[index] = root;
                root.parent = grown;
                root.index  = index;
            }
            root = grown;
            maxDepth++;
        }
    }

    /**
     * Returns the depth of the given node, the root having a depth of 0.
     */
    private int depth(final Node<T> node) {
        return node.level - root.level;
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
     * Returns the region covered by this tree. It is the region given at construction,
     * grown if boxes outside it have been inserted.
     *
     * @return a copy of the region covered by this tree.
     */
    public Envelope getRegion() {
        final GeneralEnvelope region = new GeneralEnvelope(dimension);
        region.setEnvelope(root.cell);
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
     * The region of this tree grows if the box is outside.
     *
     * @param  item  the item to insert.
     * @param  box   the box of the item, of the dimension of this tree.
     * @return {@code true} if the item has been inserted, or {@code false} if the box has a NaN or infinite bound.
     */
    public boolean insert(final T item, final Envelope box) {
        ArgumentChecks.ensureDimensionMatches("box", dimension, box);
        final double[] bounds = bounds(box);
        if (!isFinite(bounds, 0)) {
            return false;
        }
        grow(bounds, 0);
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
        if (node.count <= nodeCapacity || depth(node) >= maxDepth) {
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
     * Items already in this tree are moved to their new boxes. The region of this tree grows if boxes are outside.
     *
     * @param  items  the items to insert, each with its box of the dimension of this tree.
     * @return number of items inserted, the items whose boxes have a NaN or infinite bound being ignored.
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
            if (isFinite(boxes, offset)) {
                grow(boxes, offset);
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
            if (node.count + (to - from) <= nodeCapacity || depth(node) >= maxDepth) {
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
            depth = Math.max(depth, depth(node));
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
        if (!intersects(root.bounds, 0, query, 0, dimension)) {
            return result;
        }
        final Deque<Node<T>> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            final Node<T> node = stack.pop();
            for (int slot = 0; slot < node.count; slot++) {
                final int offset = slot * stride;
                if (within ? contains(query, 0, node.boxes, offset, dimension)
                           : intersects(node.boxes, offset, query, 0, dimension))
                {
                    result.add(node.entries[slot].item);
                }
            }
            if (node.children != null) {
                for (final Node<T> child : node.children) {
                    if (child != null && intersects(child.bounds, 0, query, 0, dimension)) {
                        stack.push(child);      // Tested before pushing, for fewer stack operations.
                    }
                }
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
        if (!Intersection.rayBox(origin, direction, root.bounds, 0).isEmpty()) {
            stack.push(root);
        }
        while (!stack.isEmpty()) {
            final Node<T> node = stack.pop();
            for (int slot = 0; slot < node.count; slot++) {
                final Intersection.RayInterval hit = Intersection.rayBox(origin, direction, node.boxes, slot * stride);
                if (!hit.isEmpty()) {
                    hits.add(new Hit<>(node.entries[slot].item, hit.start()));
                }
            }
            if (node.children != null) {
                for (final Node<T> child : node.children) {
                    if (child != null && !Intersection.rayBox(origin, direction, child.bounds, 0).isEmpty()) {
                        stack.push(child);      // Tested before pushing, for fewer stack operations.
                    }
                }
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
        /** The node containing this node, or {@code null} for the root. Changes when the region grows. */
        Node<T> parent;

        /** Index of this node in the children of its parent, or -1 for the root. Changes when the region grows. */
        int index;

        /** Depth of this node below the root of the initial region, negative for the roots added by growing. */
        final int level;

        /** The minimums then the maximums of the region covered by this node. */
        final double[] cell;

        /**
         * The minimums then the maximums of the bounds of this node, containing the boxes of all its items
         * and of the items of its descendants. Same array as {@link #cell} in a strict tree.
         */
        final double[] bounds;

        /** Ratio of the size of this node by which its bounds extend beyond its region on each side. */
        final double looseness;

        /** Where the region is divided between the children on each axis. */
        final double[] center;

        /** The entries of the items held by this node, valid from 0 inclusive to {@link #count} exclusive. */
        Entry<T>[] entries;

        /** The bounds of the boxes of the items, 2<var>n</var> values for each entry at the same index. */
        double[] boxes;

        /** Number of items held by this node. */
        int count;

        /** The 2<sup><var>n</var></sup> children, created when needed, or {@code null} for a leaf. */
        Node<T>[] children;

        /**
         * Creates a node.
         *
         * @param cell       the region of the node.
         * @param center     where the region is divided on each axis, or {@code null} for the middle.
         * @param looseness  ratio of the size of the node by which its bounds extend beyond its region on each side.
         */
        Node(final Node<T> parent, final int index, final int level, final double[] cell, double[] center,
             final double looseness)
        {
            this.parent    = parent;
            this.index     = index;
            this.level     = level;
            this.cell      = cell;
            this.looseness = looseness;
            final int dimension = cell.length >>> 1;
            if (center == null) {
                center = new double[dimension];
                for (int i = 0; i < dimension; i++) {
                    center[i] = (cell[i] + cell[i + dimension]) * 0.5;
                }
            }
            this.center = center;
            if (looseness == 0) {
                bounds = cell;
            } else {
                bounds = new double[cell.length];
                for (int i = 0; i < dimension; i++) {
                    bounds[i] = looseMinimum(cell[i], cell[i + dimension], looseness);
                    bounds[i + dimension] = looseMaximum(cell[i], cell[i + dimension], looseness);
                }
            }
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
         * Returns the index of the child whose bounds contain the whole box starting at the given offset, or -1 if none.
         * In a strict tree, this is the child whose region contains the box. In a loose tree, this is the child whose
         * region contains the center of the box, if its bounds contain the box.
         * Bit <var>i</var> of the index is set for the upper part on axis <var>i</var>.
         */
        int childIndex(final double[] box, final int offset) {
            final int dimension = center.length;
            int index = 0;
            if (looseness == 0) {
                for (int i = 0; i < dimension; i++) {
                    if (box[offset + i] >= center[i]) {
                        index |= (1 << i);
                    } else if (box[offset + i + dimension] > center[i]) {
                        return -1;
                    }
                }
            } else {
                for (int i = 0; i < dimension; i++) {
                    final double lower = box[offset + i];
                    final double upper = box[offset + i + dimension];
                    final boolean high = (lower + upper) * 0.5 >= center[i];
                    final double min = high ? center[i] : cell[i];
                    final double max = high ? cell[i + dimension] : center[i];
                    if (lower < looseMinimum(min, max, looseness) || upper > looseMaximum(min, max, looseness)) {
                        return -1;
                    }
                    if (high) {
                        index |= (1 << i);
                    }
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
                final int dimension = center.length;
                final double[] region = new double[cell.length];
                for (int i = 0; i < dimension; i++) {
                    if ((index & (1 << i)) != 0) {
                        region[i] = center[i];
                        region[i + dimension] = cell[i + dimension];
                    } else {
                        region[i] = cell[i];
                        region[i + dimension] = center[i];
                    }
                }
                child = new Node<>(this, index, level + 1, region, null, looseness);
                children[index] = child;
            }
            return child;
        }
    }
}
