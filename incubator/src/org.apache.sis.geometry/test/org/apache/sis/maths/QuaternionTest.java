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
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 *
 * Original code from Unlicense.science
 *
 * @author Johann Sorel
 */
public class QuaternionTest {

    public static final double DELTA = 0.00000001;

    @Test
    public void testToMatrix3(){

        //test identity
        Quaternion qt = new Quaternion();
        Matrix3D result = qt.toMatrix3();
        assertEquals(new Matrix3D( 1,  0,  0,
                             0,  1,  0,
                             0,  0,  1),
                result);


        qt = new Quaternion(1, 0, 0, 0);
        result = qt.toMatrix3();
        assertEquals(new Matrix3D( 1,  0,  0,
                             0, -1,  0,
                             0,  0, -1),
                result);

        qt = new Quaternion(0, 1, 0, 0);
        result = qt.toMatrix3();
        assertEquals(new Matrix3D(-1,  0,  0,
                             0,  1,  0,
                             0,  0, -1),
                result);

        qt = new Quaternion(0, 0, 1, 0);
        result = qt.toMatrix3();
        assertEquals(new Matrix3D(-1,  0,  0,
                             0, -1,  0,
                             0,  0,  1),
                result);
    }

    @Test
    public void testFromMatrix(){
        final double angle = 12.37;

        final Matrix4D m = new Matrix4D(new double[][]{
            {1,    0,                  0,                  0},
            {0,    Math.cos(angle),    -Math.sin(angle),   0},
            {0,    Math.sin(angle),    Math.cos(angle),    0},
            {0,    0,                  0,                  1}
            });

        Quaternion q = new Quaternion();
        q.setFromMatrix(m);

        assertArrayEquals(m.toArrayDouble(Matrix.COL_ORDER),q.toMatrix4().toArrayDouble(Matrix.COL_ORDER), DELTA);
    }

    /**
     * Tests {@link Quaternion#angle}.
     */
    @Test
    public void testAngle() {
        final Quaternion identity = new Quaternion();
        final Quaternion quarterZ = new Quaternion(0, 0, 0.7071067811865476, 0.7071067811865476);
        assertEquals(0, identity.angle(identity), 1E-15);
        assertEquals(1.5707963267948966, identity.angle(quarterZ), 1E-15);
        assertEquals(1.5707963267948966, quarterZ.angle(identity), 1E-15);
        // Opposite quaternions are the same rotation.
        assertEquals(0, quarterZ.angle(new Quaternion(0, 0, -0.7071067811865476, -0.7071067811865476)), 1E-15);
        // Half turn, and a quaternion of length 2.
        assertEquals(3.141592653589793, identity.angle(new Quaternion(2, 0, 0, 0)), 1E-15);
        // The product of the quarter turns around Z and X differs from the quarter turn around Z by a quarter turn.
        assertEquals(1.5707963267948966, quarterZ.angle(new Quaternion(0.5, 0.5, 0.5, 0.5)), 1E-15);
    }

    /**
     * Tests {@link Quaternion#alignHemisphere}.
     */
    @Test
    public void testAlignHemisphere() {
        final Quaternion reference = new Quaternion(0, 0, 0.7071067811865476, 0.7071067811865476);
        assertArrayEquals(new double[] {0.5, 0.5, 0.5, 0.5},
                new Quaternion(-0.5, -0.5, -0.5, -0.5).alignHemisphere(reference).values, 1E-15);
        // A quaternion perpendicular to the reference is kept.
        assertArrayEquals(new double[] {-0.5, 0.5, 0.5, -0.5},
                new Quaternion(-0.5, 0.5, 0.5, -0.5).alignHemisphere(reference).values, 1E-15);
        assertArrayEquals(new double[] {0.5, 0.5, 0.5, 0.5},
                new Quaternion(0.5, 0.5, 0.5, 0.5).alignHemisphere(reference).values, 1E-15);
    }

    /**
     * Tests {@link Quaternion#swingTwist}.
     */
    @Test
    public void testSwingTwist() {
        // A third of a turn around (1,1,1): quarter turn around Y after a quarter turn around Z.
        final Quaternion rotation = new Quaternion(0.5, 0.5, 0.5, 0.5);
        Quaternion[] parts = rotation.swingTwist(Vector.of(0.0, 0.0, 2.0));
        assertArrayEquals(new double[] {0, 0.7071067811865476, 0, 0.7071067811865476}, parts[0].values, 1E-15);
        assertArrayEquals(new double[] {0, 0, 0.7071067811865476, 0.7071067811865476}, parts[1].values, 1E-15);
        assertArrayEquals(new double[] {0.5, 0.5, 0.5, 0.5}, rotation.values, 0);

        // Half turn around X: no twist around Z.
        parts = new Quaternion(1, 0, 0, 0).swingTwist(Vector.of(0.0, 0.0, 1.0));
        assertArrayEquals(new double[] {1, 0, 0, 0}, parts[0].values, 1E-15);
        assertArrayEquals(new double[] {0, 0, 0, 1}, parts[1].values, 1E-15);

        assertThrows(IllegalArgumentException.class, () -> rotation.swingTwist(Vector.of(0.0, 0.0, 0.0)));
    }

    /**
     * Tests {@link Quaternion#mirror}.
     */
    @Test
    public void testMirror() {
        // A quarter turn around Z becomes a quarter turn in the opposite direction.
        assertArrayEquals(new double[] {0, 0, -0.7071067811865476, 0.7071067811865476},
                new Quaternion(0, 0, 0.7071067811865476, 0.7071067811865476).mirror(Vector.of(1.0, 0.0, 0.0)).values, 1E-15);
        // A rotation around the normal is unchanged.
        assertArrayEquals(new double[] {0.7071067811865476, 0, 0, 0.7071067811865476},
                new Quaternion(0.7071067811865476, 0, 0, 0.7071067811865476).mirror(Vector.of(3.0, 0.0, 0.0)).values, 1E-15);
        // Plane of normal (1,1,0): a quarter turn around X becomes a quarter turn around Y.
        assertArrayEquals(new double[] {0, 0.7071067811865476, 0, 0.7071067811865476},
                new Quaternion(0.7071067811865476, 0, 0, 0.7071067811865476).mirror(Vector.of(1.0, 1.0, 0.0)).values, 1E-15);

        assertThrows(IllegalArgumentException.class, () -> new Quaternion().mirror(Vector.of(0.0, 0.0, 0.0)));
    }

    /**
     * Tests {@link Quaternion#setFromFrames}.
     */
    @Test
    public void testFromFrames() {
        // Quarter turn around Z: X goes to Y and Y goes to -X.
        assertArrayEquals(new double[] {0, 0, 0.7071067811865476, 0.7071067811865476},
                new Quaternion().setFromFrames(Vector.of(1.0, 0.0, 0.0), Vector.of(0.0, 1.0, 0.0),
                                               Vector.of(0.0, 1.0, 0.0), Vector.of(-1.0, 0.0, 0.0)).values, 1E-15);
        // Same rotation with axes of any length and up directions not perpendicular to them.
        assertArrayEquals(new double[] {0, 0, 0.7071067811865476, 0.7071067811865476},
                new Quaternion().setFromFrames(Vector.of(2.0, 0.0, 0.0), Vector.of(1.0, 1.0, 0.0),
                                               Vector.of(0.0, 3.0, 0.0), Vector.of(-1.0, 5.0, 0.0)).values, 1E-15);
        // Half turn around Y: X goes to -X and Y stays.
        assertArrayEquals(new double[] {0, 1, 0, 0},
                new Quaternion().setFromFrames(Vector.of(1.0, 0.0, 0.0), Vector.of(0.0, 1.0, 0.0),
                                               Vector.of(-1.0, 0.0, 0.0), Vector.of(0.0, 1.0, 0.0)).values, 1E-15);

        assertThrows(IllegalArgumentException.class, () -> new Quaternion().setFromFrames(
                Vector.of(0.0, 0.0, 0.0), Vector.of(0.0, 1.0, 0.0), Vector.of(1.0, 0.0, 0.0), Vector.of(0.0, 1.0, 0.0)));
        assertThrows(IllegalArgumentException.class, () -> new Quaternion().setFromFrames(
                Vector.of(1.0, 0.0, 0.0), Vector.of(2.0, 0.0, 0.0), Vector.of(1.0, 0.0, 0.0), Vector.of(0.0, 1.0, 0.0)));
    }

    /**
     * Tests {@link Quaternion#setFromMatrix} on rotations close to a half turn around each axis,
     * where the trace of the matrix is close to -1.
     */
    @Test
    public void testFromMatrixNearHalfTurn() {
        final double t1 = Math.PI - 1E-6;
        final double c1 = Math.cos(t1);
        final double s1 = Math.sin(t1);
        assertArrayEquals(new double[] {0.999999999999875, 0, 0, 5.000000001311005E-7},
                new Quaternion().setFromMatrix(new Matrix3D(1, 0, 0,  0, c1, -s1,  0, s1, c1)).values, 1E-15);
        assertArrayEquals(new double[] {0, 0.999999999999875, 0, 5.000000001311005E-7},
                new Quaternion().setFromMatrix(new Matrix3D(c1, 0, s1,  0, 1, 0,  -s1, 0, c1)).values, 1E-15);
        assertArrayEquals(new double[] {0, 0, 0.999999999999875, 5.000000001311005E-7},
                new Quaternion().setFromMatrix(new Matrix3D(c1, -s1, 0,  s1, c1, 0,  0, 0, 1)).values, 1E-15);

        final double t2 = Math.PI - 1E-8;
        final double c2 = Math.cos(t2);
        final double s2 = Math.sin(t2);
        assertArrayEquals(new double[] {1, 0, 0, 5.000000030844985E-9},
                new Quaternion().setFromMatrix(new Matrix3D(1, 0, 0,  0, c2, -s2,  0, s2, c2)).values, 1E-15);
        assertArrayEquals(new double[] {0, 1, 0, 5.000000030844985E-9},
                new Quaternion().setFromMatrix(new Matrix3D(c2, 0, s2,  0, 1, 0,  -s2, 0, c2)).values, 1E-15);
        assertArrayEquals(new double[] {0, 0, 1, 5.000000030844985E-9},
                new Quaternion().setFromMatrix(new Matrix3D(c2, -s2, 0,  s2, c2, 0,  0, 0, 1)).values, 1E-15);
    }

    @Test
    public void testFromEuler(){

        Vector euler = Vector.of(0.0, 0.0, 0.0);
        Quaternion q = new Quaternion().setFromEuler(euler);
        assertArrayEquals(new double[]{0, 0, 0, 1}, q.values, DELTA);

        euler = Vector.of(Math.PI, 0.0, 0.0);
        q = new Quaternion().setFromEuler(euler);
        assertArrayEquals(new double[]{0, 0, 1, 0}, q.values, DELTA);

        euler = Vector.of(0.0, Math.PI / 2.0, 0.0);
        q = new Quaternion().setFromEuler(euler);
        assertArrayEquals(new double[]{0, Math.cos(Math.PI / 4.0), 0, Math.cos(Math.PI / 4.0)}, q.values, DELTA);
        euler = q.toEuler();
        assertArrayEquals(new double[]{0, Math.PI / 2.0, 0}, euler.toArrayDouble(), DELTA);

        euler = Vector.of(0.0, 0.0, Math.PI);
        q = new Quaternion().setFromEuler(euler);
        assertArrayEquals(new double[]{1, 0, 0, 0}, q.values, DELTA);

    }

    @Test
    public void testToEuler(){

        Quaternion q = new Quaternion(0, 0, 0, 1);
        Vector<?> euler = q.toEuler();
        assertArrayEquals(new double[]{0, 0, 0}, euler.toArrayDouble(), DELTA);

        q = new Quaternion(0, 0, 1, 0);
        euler = q.toEuler();
        assertArrayEquals(new double[]{Math.PI, 0, 0}, euler.toArrayDouble(), DELTA);

        q = new Quaternion(1, 0, 0, 0);
        euler = q.toEuler();
        assertArrayEquals(new double[]{0, 0, Math.PI}, euler.toArrayDouble(), DELTA);
    }


}
