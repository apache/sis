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
package org.apache.sis.image;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.Raster;
import java.awt.image.DataBuffer;
import java.util.function.Consumer;

// Test dependencies
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.apache.sis.test.Assertions.assertMessageContains;
import org.apache.sis.test.TestCase;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.coverage.grid.SequenceType;


/**
 * Tests {@link SpaceFillingCurveIterator} with the Hilbert space-filling curve.
 * The sample values in bands 0 and 1 are the <var>x</var> and <var>y</var> pixel coordinates,
 * which allows to verify that the values read by the iterator are consistent with its position.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
@SuppressWarnings("exports")
public final class SpaceFillingCurveIteratorTest extends TestCase implements Consumer<Raster> {
    /**
     * Size of the image used in the test.
     * For Hilbert space-filling curve, it must be a power of 2.
     */
    private static final int SIZE = 16;

    /**
     * Arbitrary minimum coordinates of the image.
     */
    private static final int XMIN = -3, YMIN = 2;

    /**
     * The iteration order tested.
     */
    private final SequenceType order;

    /**
     * The image on which the test is executed.
     */
    private TiledImageMock image;

    /**
     * The sub-area of the image where the iteration happens.
     */
    private Rectangle domain;

    /**
     * Creates a new test case.
     */
    public SpaceFillingCurveIteratorTest() {
        order = SequenceType.HILBERT;
    }

    /**
     * Returns a builder for iterators using a space-filling curve.
     */
    private PixelIterator.Builder builder() {
        return new PixelIterator.Builder().setIteratorOrder(order);
    }

    /**
     * Creates a tiled image where the sample values in bands 0 and 1 are the pixel coordinates.
     * Band 3 is used for storing whether the pixel has been visited.
     */
    private TiledImageMock image() {
        image = new TiledImageMock(DataBuffer.TYPE_BYTE, 3, XMIN, YMIN, SIZE, SIZE, 4, 8, 5, -2, true);
        image.validate(false);
        for (int y = YMIN; y < YMIN + SIZE; y++) {
            for (int x = XMIN; x < XMIN + SIZE; x++) {
                image.setSample(x, y, 0, x);
                image.setSample(x, y, 1, y);
            }
        }
        return image;
    }

    /**
     * Iterates over all remaining pixels and verifies that positions
     * and sample values have the expected characteristics.
     *
     * @param  it  the iterator to test.
     */
    private void verifyIteration(final WritablePixelIterator it) {
        int previousX = domain.x - 1, previousY = domain.y, count = 0;
        while (it.next()) {
            final Point p = it.getPosition();
            assertTrue(domain.contains(p), () -> p + " is outside the domain.");
            final int dx = Math.abs(p.x - previousX);
            final int dy = Math.abs(p.y - previousY);
            assertEquals(1, dx + dy, () -> "Non adjacent point: dx=" + dx + ", dy=" + dy);
            assertEquals(previousX = p.x, (byte) it.getSample(0));
            assertEquals(previousY = p.y, (byte) it.getSample(1));
            assertEquals(0, it.getSample(2), () -> "Already visited " + p);
            it.setSample(2, 1);     // Mark as visited.
            count++;
        }
        assertEquals(domain.width, domain.height, count);
        assertMessageContains(assertThrows(IllegalStateException.class, it::next));
        assertMessageContains(assertThrows(IllegalStateException.class, it::getPosition));
        image.getTiles().forEach(this);     // Verify which pixels have been visited.

        // Test rewind.
        it.rewind();
        while (it.next()) {
            final Point p = it.getPosition();
            assertTrue(domain.contains(p), () -> p + " is outside the domain.");
            assertEquals(p.x, (byte) it.getSample(0));
            assertEquals(p.y, (byte) it.getSample(1));
            assertEquals(1, it.getSample(2), () -> "Should have been visited " + p);
            count--;
        }
        assertEquals(0, count);
    }

    /**
     * Verifies that pixels inside the iteration domain are flagged as visited.
     * This method is public for implementation convenience.
     *
     * @param  tile  one of the image tiles.
     */
    @Override
    public void accept(final Raster tile) {
        final int xmin = tile.getMinX();
        final int ymin = tile.getMinY();
        for (int y = tile.getHeight() + ymin; --y >= ymin;) {
            for (int x = tile.getWidth() + xmin; --x >= xmin;) {
                assertEquals(domain.contains(x, y), tile.getSample(x, y, 2) != 0);
            }
        }
    }

    /**
     * Tests the iteration over the full image.
     */
    public void testOnImage() {
        domain = new Rectangle(XMIN, YMIN, SIZE, SIZE);
        verifyIteration(builder().createWritable(image()));
    }

    /**
     * Tests the iteration over a sub-region of a tiled image.
     * The region spans many tiles, with tile boundaries not aligned on the region.
     */
    @Test
    public void testOnImageSubArea() {
        domain = new Rectangle(XMIN + 3, YMIN + 5, SIZE / 2, SIZE / 2);
        verifyIteration(builder().setRegionOfInterest(domain).createWritable(image()));
    }
}
