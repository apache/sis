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

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.Vector;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link Orthtree} as a quadtree and as an octree.
 *
 * @author Johann Sorel (Geomatys)
 */
public class OrthtreeTest {

    private static GeneralEnvelope box(final double... corners) {
        final GeneralEnvelope box = new GeneralEnvelope(corners.length / 2);
        box.setEnvelope(corners);
        return box;
    }

    /**
     * A quadtree over the square from (0 0) to (16 16) holding a box crossing the center,
     * which stays in the root node, and three boxes in the corners. The node capacity of 1
     * makes the tree split when the second box is inserted.
     */
    private static Orthtree<String> quadtree() {
        final Orthtree<String> tree = new Orthtree<>(box(0, 0, 16, 16), 4, 1);
        assertTrue(tree.insert("a", box( 1, 1,  2,  2)));
        assertTrue(tree.insert("b", box( 9, 9, 10, 10)));
        assertTrue(tree.insert("c", box( 7, 7,  9,  9)));
        assertTrue(tree.insert("d", box(15, 1, 16,  2)));
        return tree;
    }

    @Test
    public void testInsert() {
        final Orthtree<String> tree = quadtree();
        assertEquals(4, tree.size());
        assertEquals(box(0, 0, 16, 16), tree.getRegion());
        assertFalse(tree.insert("e", box(1, 1, Double.NaN, 2)), "NaN bound.");
        assertEquals(4, tree.size());
    }

    @Test
    public void testIntersecting() {
        final Orthtree<String> tree = quadtree();
        assertEquals(List.of("a"), tree.intersecting(box(0, 0, 3, 3)));
        assertEquals(Set.of("b", "c"), Set.copyOf(tree.intersecting(box(8, 8, 9.5, 9.5))));
        assertEquals(Set.of("a", "b", "c", "d"), Set.copyOf(tree.intersecting(box(0, 0, 16, 16))));
    }

    @Test
    public void testWithin() {
        final Orthtree<String> tree = quadtree();
        assertEquals(List.of("a"), tree.within(box(0, 0, 8, 8)));
        assertEquals(Set.of("b", "c"), Set.copyOf(tree.within(box(6, 6, 12, 12))));
    }

    /**
     * The items crossed by a ray are sorted from the nearest to the farthest.
     */
    @Test
    public void testRaycast() {
        final Orthtree<String> tree = quadtree();
        assertEquals(List.of("a", "d"), tree.raycast(Vector.of(0, 1.5), Vector.of(1, 0)));
        assertEquals(List.of("d", "a"), tree.raycast(Vector.of(17, 1.5), Vector.of(-1, 0)));
        assertEquals(List.of("a", "c", "b"), tree.raycast(Vector.of(0, 0), Vector.of(1, 1)));
    }

    /**
     * A node is split when it holds more items than the node capacity, and empty nodes are removed.
     */
    @Test
    public void testSplit() {
        final Orthtree<String> tree = new Orthtree<>(box(0, 0, 16, 16), 4, 2);
        assertTrue(tree.insert("p1", box(1, 1, 1, 1)));
        assertTrue(tree.insert("p2", box(3, 3, 3, 3)));
        assertEquals(0, tree.depth());
        assertTrue(tree.insert("p3", box(9, 9, 9, 9)));
        assertEquals(1, tree.depth());
        assertTrue(tree.insert("p4", box(1, 3, 1, 3)));
        assertEquals(3, tree.depth());
        assertEquals(Set.of("p1", "p2", "p4"), Set.copyOf(tree.intersecting(box(0, 0, 4, 4))));

        assertTrue(tree.remove("p4"));
        assertEquals(3, tree.depth());
        assertTrue(tree.remove("p1"));
        assertTrue(tree.remove("p2"));
        assertEquals(1, tree.depth());
        assertEquals(List.of("p3"), tree.intersecting(box(0, 0, 16, 16)));
    }

    /**
     * Bulk loading in an empty tree gives the same tree as {@link #testSplit()},
     * then bulk loading in that tree moves an item and ignores a box with a NaN bound.
     */
    @Test
    public void testInsertAll() {
        final Orthtree<String> tree = new Orthtree<>(box(0, 0, 16, 16), 4, 2);
        assertEquals(4, tree.insertAll(Map.of("p1", box(1, 1, 1, 1), "p2", box(3, 3, 3, 3),
                                              "p3", box(9, 9, 9, 9), "p4", box(1, 3, 1, 3))));
        assertEquals(4, tree.size());
        assertEquals(3, tree.depth());
        assertEquals(Set.of("p1", "p2", "p4"), Set.copyOf(tree.intersecting(box(0, 0, 4, 4))));

        assertEquals(2, tree.insertAll(Map.of("p1", box(9, 1, 9, 1), "p5", box(10, 10, 10, 10),
                                              "p6", box(2, 2, Double.NaN, 2))));
        assertEquals(5, tree.size());
        assertEquals(Set.of("p2", "p4"), Set.copyOf(tree.intersecting(box(0, 0, 4, 4))));
        assertEquals(Set.of("p3", "p5"), Set.copyOf(tree.intersecting(box(8, 8, 16, 16))));
        assertEquals(List.of("p1"), tree.intersecting(box(8, 0, 16, 8)));
    }

    /**
     * Inserting boxes outside the region makes it grow, keeping the items already inserted.
     */
    @Test
    public void testGrow() {
        final Orthtree<String> tree = quadtree();
        assertTrue(tree.insert("e", box(20, 20, 21, 21)));
        assertEquals(box(0, 0, 32, 32), tree.getRegion());
        assertTrue(tree.insert("f", box(-5, 3, -4, 4)));
        assertEquals(box(-32, 0, 32, 64), tree.getRegion());
        assertEquals(6, tree.size());
        assertEquals(List.of("a"), tree.intersecting(box(0, 0, 3, 3)));
        assertEquals(Set.of("b", "c", "e"), Set.copyOf(tree.within(box(6, 6, 22, 22))));
        assertEquals(List.of("f", "a"), tree.raycast(Vector.of(-10.5, 5.5), Vector.of(3, -1)));
        assertEquals(List.of("f"), tree.nearest(Vector.of(-8, 0), 1));
        assertTrue(tree.remove("f"));
        assertEquals(List.of("a"), tree.intersecting(box(-8, 0, 3, 3)));
        assertFalse(tree.insert("g", box(0, 0, Double.POSITIVE_INFINITY, 1)), "Infinite box.");
        assertFalse(tree.insert("g", box(0, 0, Double.NaN, 1)), "NaN box.");
    }

    /**
     * The maximal depth increases with the region, so the smallest nodes keep the size they had in the initial region.
     */
    @Test
    public void testGrowMaxDepth() {
        final Orthtree<String> tree = new Orthtree<>(box(0, 0, 16, 16), 1, 1);
        assertTrue(tree.insert("far", box(40, 40, 40, 40)));
        assertEquals(box(0, 0, 64, 64), tree.getRegion());
        assertTrue(tree.insert("p", box(50, 50, 50, 50)));
        assertTrue(tree.insert("q", box(50, 50, 50, 50)));
        assertEquals(3, tree.depth());
        assertEquals(Set.of("p", "q"), Set.copyOf(tree.intersecting(box(49, 49, 51, 51))));
    }

    /**
     * Boxes crossing the center of the region stay in the root of a strict tree,
     * but go down to the children containing their centers in a loose tree.
     */
    @Test
    public void testLoose() {
        final Orthtree<String> strict = new Orthtree<>(box(0, 0, 16, 16), 4, 1, 0.0);
        final Orthtree<String> loose  = new Orthtree<>(box(0, 0, 16, 16), 4, 1, null);
        for (final Orthtree<String> tree : List.of(strict, loose)) {
            assertTrue(tree.insert("a", box(1, 1,  2,  2)));
            assertTrue(tree.insert("c", box(7, 7,  9,  9)));
            assertTrue(tree.insert("b", box(9, 9, 10, 10)));
        }
        assertEquals(1, strict.depth());
        assertEquals(2, loose.depth());
        for (final Orthtree<String> tree : List.of(strict, loose)) {
            assertEquals(List.of("c"), tree.intersecting(box(6, 6, 7.5, 7.5)));
            assertEquals(Set.of("b", "c"), Set.copyOf(tree.intersecting(box(8.5, 8.5, 9.5, 9.5))));
            assertEquals(List.of("b", "c", "a"), tree.raycast(Vector.of(16, 16), Vector.of(-1, -1)));
            assertEquals(List.of("c"), tree.nearest(Vector.of(6, 6), 1));
            assertEquals(Set.of("a", "c"), Set.copyOf(tree.within(box(0, 0, 9, 9))));
        }
        assertThrows(IllegalArgumentException.class, () -> new Orthtree<String>(box(0, 0, 16, 16), 4, 1, -1.0));
    }

    /**
     * Items at the same position cannot be separated: the split stops at the maximal depth.
     */
    @Test
    public void testSplitAtMaxDepth() {
        final Orthtree<Integer> tree = new Orthtree<>(box(0, 0, 16, 16), 4, 2);
        for (int i = 0; i < 5; i++) {
            assertTrue(tree.insert(i, box(5, 5, 5, 5)));
        }
        assertEquals(4, tree.depth());
        assertEquals(Set.of(0, 1, 2, 3, 4), Set.copyOf(tree.intersecting(box(5, 5, 5, 5))));
    }

    /**
     * The items nearest to a point are sorted from the nearest to the farthest.
     */
    @Test
    public void testNearest() {
        final Orthtree<String> tree = quadtree();
        assertEquals(List.of("a", "c"), tree.nearest(Vector.of(0, 0), 2));
        assertEquals(List.of("c"), tree.nearest(Vector.of(8, 8), 1));
        assertEquals(List.of("d", "c", "b", "a"), tree.nearest(Vector.of(16, 0), 10));
        assertTrue(tree.nearest(Vector.of(0, 0), 0).isEmpty());
    }

    /**
     * Removing an item, then moving an item by inserting it again with another box.
     */
    @Test
    public void testRemove() {
        final Orthtree<String> tree = quadtree();
        assertTrue (tree.remove("a"));
        assertFalse(tree.remove("a"));
        assertEquals(3, tree.size());
        assertTrue(tree.intersecting(box(0, 0, 3, 3)).isEmpty());

        assertTrue(tree.insert("b", box(1, 1, 2, 2)));
        assertEquals(3, tree.size());
        assertEquals(List.of("b"), tree.intersecting(box(0, 0, 3, 3)));
        assertTrue(tree.intersecting(box(9.5, 9.5, 10, 10)).isEmpty());
    }

    /**
     * Many items in the same node of a strict tree, all crossing the center, then removed in an order
     * moving the last item of the node in the place of the removed one.
     */
    @Test
    public void testManyItemsInNode() {
        final Orthtree<Integer> tree = new Orthtree<>(box(0, 0, 16, 16), 4, 1, 0.0);
        for (int i = 0; i < 6; i++) {
            assertTrue(tree.insert(i, box(7 - i, 7, 9, 9)));
        }
        assertEquals(0, tree.depth());
        assertEquals(Set.of(4, 5), Set.copyOf(tree.intersecting(box(2, 7, 3, 8))));
        assertTrue(tree.remove(1));
        assertTrue(tree.remove(5));
        assertTrue(tree.insert(0, box(1, 1, 2, 2)));
        assertEquals(4, tree.size());
        assertEquals(List.of(4), tree.intersecting(box(2, 7, 3, 8)));
        assertEquals(Set.of(2, 3, 4), Set.copyOf(tree.within(box(0, 6, 16, 10))));
        assertEquals(List.of(0), tree.intersecting(box(0, 0, 3, 3)));
    }

    /**
     * An octree over the cube from (0 0 0) to (8 8 8).
     */
    @Test
    public void testOctree() {
        final Orthtree<Integer> tree = new Orthtree<>(box(0, 0, 0, 8, 8, 8));
        assertTrue(tree.insert(1, box(1, 1, 1, 2, 2, 2)));
        assertTrue(tree.insert(2, box(5, 1, 1, 6, 2, 2)));
        assertTrue(tree.insert(3, box(5, 5, 5, 6, 6, 6)));
        assertEquals(List.of(1, 2), tree.raycast(Vector.of(-1, 1.5, 1.5), Vector.of(1, 0, 0)));
        assertEquals(List.of(3), tree.intersecting(box(4, 4, 4, 8, 8, 8)));
        assertEquals(List.of(3, 2, 1), tree.nearest(Vector.of(4, 4, 4), 3));
    }
}
