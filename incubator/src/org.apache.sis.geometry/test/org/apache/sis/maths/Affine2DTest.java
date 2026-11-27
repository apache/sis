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
package org.apache.sis.maths;

// Test dependencies
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link Affine2D}.
 *
 * @author Johann Sorel (Geomatys)
 */
public class Affine2DTest {

    private static final double TOLERANCE = 1E-12;

    private static void assertTransform(final Affine2D affine, final double x, final double y, final double ex, final double ey) {
        assertArrayEquals(new double[] {ex, ey}, affine.transform(Vector.of(x, y)).toArrayDouble(), TOLERANCE);
    }

    /**
     * The scale keeps the given center fixed and is applied after the existing transform.
     */
    @Test
    public void testScaleAt() {
        final Affine2D affine = new Affine2D();
        assertSame(affine, affine.scaleAt(2, Vector.of(1, 1)));
        assertTransform(affine, 1, 1,  1, 1);
        assertTransform(affine, 3, 1,  5, 1);

        final Affine2D translated = new Affine2D(1, 0, 10, 0, 1, 0).scaleAt(2, Vector.of(0, 0));
        assertTransform(translated, 1, 0,  22, 0);
    }

    /**
     * The rotation keeps the given center fixed and is applied after the existing transform.
     */
    @Test
    public void testRotateAt() {
        final Affine2D affine = new Affine2D().rotateAt(Math.PI / 2, Vector.of(1, 0));
        assertTransform(affine, 1, 0,  1, 0);
        assertTransform(affine, 2, 0,  1, 1);

        final Affine2D scaled = new Affine2D(2, 0, 0, 0, 2, 0).rotateAt(Math.PI / 2, Vector.of(0, 0));
        assertTransform(scaled, 1, 0,  0, 2);
    }

    /**
     * The translation is applied after the existing transform.
     */
    @Test
    public void testTranslate() {
        final Affine2D affine = new Affine2D(2, 0, 0, 0, 2, 0).translate(Vector.of(3, 4));
        assertTransform(affine, 1, 1,  5, 6);
    }
}
