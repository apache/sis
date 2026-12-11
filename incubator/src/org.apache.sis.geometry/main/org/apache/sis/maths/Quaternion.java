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

import java.util.Arrays;
import static org.apache.sis.maths.Matrix.ROW_ORDER;


/**
 * Quaternion object.
 * Quaternions are modifiable, operations store the result in this quaternion.
 *
 * Definition : http://en.wikipedia.org/wiki/Quaternion
 *
 * Original code from Unlicense.science
 */
public class Quaternion {

    private static final Vector3D.Double UNIT_X = Vector.of(1.0,0.0,0.0);
    private static final Vector3D.Double UNIT_Y = Vector.of(0.0,1.0,0.0);

    /**
     * Quaternion values x, y, z, w.
     */
    public final double[] values;

    /**
     * Default quaternion with values [0,0,0,1] .
     */
    public Quaternion() {
        this.values = new double[]{0,0,0,1};
    }

    /**
     * Quaternion from 4 values.
     * @param x quaternion first value
     * @param y quaternion second value
     * @param z quaternion third value
     * @param w quaternion fourth value
     */
    public Quaternion(double x, double y, double z, double w) {
        this.values = new double[]{x,y,z,w};
    }

    /**
     * Expected an array of size 4.
     * Warning : no copy of the array is made.
     * @param values no copy of the array is made.
     */
    public Quaternion(double[] values) {
        if (values.length != 4) {
            throw new IllegalArgumentException("Array must be of size 4");
        }
        this.values = values;
    }

    /**
     * Expect an array of size 4.
     * Warning : a copy of the array is made.
     * @param values a copy of the array is made.
     */
    public Quaternion(float[] values) {
        if (values.length != 4) {
            throw new IllegalArgumentException("Array must be of size 4");
        }
        this.values = new double[]{values[0], values[1], values[2], values[3]};
    }

    /**
     * Expect an tuple of size 4.
     * @param v quaternion values to copy from
     */
    public Quaternion(Vector<?> v) {
        if (v.getDimension()!= 4){
            throw new IllegalArgumentException("Tuple must be of size 4");
        }
        this.values = v.toArrayDouble();
    }

    /**
     * Copy constructor.
     * @param q quaternion values to copy from
     */
    public Quaternion(Quaternion q) {
        this.values = q.values.clone();
    }

    /**
     * Get value at ordinate.
     *
     * @param indice ordinate index, from 0 to 3
     * @throws IndexOutOfBoundsException if indice is out of range
     * @return double
     */
    public double get(int indice) throws IndexOutOfBoundsException {
        return values[indice];
    }

    /**
     * Set value at ordinate.
     *
     * @param indice ordinate index, from 0 to 3
     * @param value ordinate value
     * @throws IndexOutOfBoundsException if indice is out of range
     */
    public void set(int indice, double value) throws IndexOutOfBoundsException {
        values[indice] = value;
    }

    /**
     * Copy values from given quaternion.
     *
     * @param q quaternion to copy values from
     * @return this quaternion
     */
    public Quaternion set(Quaternion q) {
        System.arraycopy(q.values, 0, values, 0, 4);
        return this;
    }

    /**
     * Convenient method to get value at ordinate 0.
     *
     * @throws IndexOutOfBoundsException if indice is out of range
     * @return double
     */
    public double getX() throws IndexOutOfBoundsException {
        return values[0];
    }

    /**
     * Convenient method to get value at ordinate 1.
     *
     * @throws IndexOutOfBoundsException if indice is out of range
     * @return double
     */
    public double getY() throws IndexOutOfBoundsException {
        return values[1];
    }

    /**
     * Convenient method to get value at ordinate 2.
     *
     * @throws IndexOutOfBoundsException if indice is out of range
     * @return double
     */
    public double getZ() throws IndexOutOfBoundsException {
        return values[2];
    }

    /**
     * Convenient method to get value at ordinate 3.
     *
     * @throws IndexOutOfBoundsException if indice is out of range
     * @return double
     */
    public double getW() throws IndexOutOfBoundsException {
        return values[3];
    }

    /**
     * Convenient method to set value at ordinate 0.
     *
     * @param x first ordinate value
     * @throws IndexOutOfBoundsException if indice is out of range
     */
    public void setX(double x) throws IndexOutOfBoundsException {
        values[0] = x;
    }

    /**
     * Convenient method to set value at ordinate 1.
     *
     * @param y second ordinate value
     * @throws IndexOutOfBoundsException if indice is out of range
     */
    public void setY(double y) throws IndexOutOfBoundsException {
        values[1] = y;
    }

    /**
     * Convenient method to set value at ordinate 2.
     *
     * @param z third ordinate value
     * @throws IndexOutOfBoundsException if indice is out of range
     */
    public void setZ(double z) throws IndexOutOfBoundsException {
        values[2] = z;
    }

    /**
     * Convenient method to set value at ordinate 3.
     *
     * @param w fourth ordinate value
     * @throws IndexOutOfBoundsException if indice is out of range
     */
    public void setW(double w) throws IndexOutOfBoundsException {
        values[3] = w;
    }

    /**
     * @return copy of the quaternion values x, y, z, w
     */
    public double[] toArrayDouble() {
        return values.clone();
    }

    /**
     * @return quaternion values x, y, z, w as a new vector
     */
    public Vector4D.Double toVector() {
        return Vector.of(values[0], values[1], values[2], values[3]);
    }

    /**
     * Normalize this quaternion.
     * @return this quaternion
     */
    public Quaternion normalize(){
        Quaternions.normalize(values, values);
        return this;
    }

    /**
     * Calculate quaternion norm.
     * @return norm
     */
    public double norm() {
        return Quaternions.length(values);
    }

    /**
     * Calculate quaternion conjugate.
     * @return this quaternion
     */
    public Quaternion conjugate() {
        Quaternions.conjugate(values, values);
        return this;
    }

    /**
     * Add two quaternions.
     * @param other
     * @return this quaternion
     */
    public Quaternion add(Quaternion other) {
        Quaternions.add(values, other.values, values);
        return this;
    }

    /**
     * Multiply two quaternions. store result in this quaternion.
     * @param other
     * @return this Quaternion
     */
    public Quaternion multiply(Quaternion other) {
        Quaternions.multiplyQuaternion(values, other.values, values);
        return this;
    }

    /**
     * Calculate inverse quaternion.
     * @return this quaternion
     */
    public Quaternion inverse() {
        System.arraycopy(Quaternions.inverse(values, null), 0, values, 0, 4);
        return this;
    }

    /**
     * Create a copy of this quaternion.
     * @return Quaternion, never null
     */
    public Quaternion copy() {
        return new Quaternion(this);
    }

    /**
     * Rotate the given vector.
     * @param v vector to rotate
     * @return new rotated vector
     */
    public Vector<?> rotate(Vector<?> v){
        return toMatrix3().transform(v);
    }

    /**
     * Rotate the given vector.
     * @param v vector to rotate
     * @return new rotated vector
     */
    public Vector3D.Double rotate(Vector3D.Double v) {
        double qx = values[0];
        double qy = values[1];
        double qz = values[2];
        double qw = values[3];
        // var qvec = [qx, qy, qz];
        // var uv = vec3.cross([], qvec, a);
        double uvx = qy * v.z - qz * v.y;
        double uvy = qz * v.x - qx * v.z;
        double uvz = qx * v.y - qy * v.x;
        // var uuv = vec3.cross([], qvec, uv);
        double uuvx = qy * uvz - qz * uvy;
        double uuvy = qz * uvx - qx * uvz;
        double uuvz = qx * uvy - qy * uvx;
        // vec3.scale(uv, uv, 2 * w);
        double w2 = qw * 2;
        uvx *= w2;
        uvy *= w2;
        uvz *= w2;
        // vec3.scale(uuv, uuv, 2);
        uuvx *= 2;
        uuvy *= 2;
        uuvz *= 2;
        // return vec3.add(out, a, vec3.add(out, uv, uuv));
        return Vector.of(
                v.x + uvx + uuvx,
                v.y + uvy + uuvy,
                v.z + uvz + uuvz);
    }

    /**
     * Create an linear interpolated quaternion.
     * A ratio of 0 while return the same values as this quaternion
     * A ratio of 1 while return the same values as other quaternion
     *
     * @param other not null
     * @param ratio range [0...1]
     * @return this interpolated quaternion
     */
    public Quaternion lerp(final Quaternion other, final double ratio){
        System.arraycopy(Quaternions.lerp(values, other.values, ratio, new double[4]), 0, values, 0, 4);
        return this;
    }

    /**
     * Create a spherical interpolated quaternion.
     * A ratio of 0 while return the same values as this quaternion
     * A ratio of 1 while return the same values as other quaternion
     *
     * @param other not null
     * @param ratio range [0...1]
     * @return this interpolated quaternion
     */
    public Quaternion slerp(final Quaternion other, final double ratio){
        System.arraycopy(Quaternions.slerp(values, other.values, ratio, new double[4]), 0, values, 0, 4);
        return this;
    }

    /**
     * Returns the angle of the rotation turning this rotation to the given one.
     * The quaternions do not need to be of unit length, and {@code q} and {@code -q} give the same angle.
     *
     * @param other the other rotation, not null
     * @return the angle in radians, from 0 to π
     */
    public double angle(final Quaternion other) {
        final double[] d = Quaternions.multiplyQuaternion(Quaternions.inverse(values, null), other.values, null);
        return 2 * Math.atan2(Math.sqrt(d[0]*d[0] + d[1]*d[1] + d[2]*d[2]), Math.abs(d[3]));
    }

    /**
     * Negates this quaternion if it is not in the hemisphere of the given one.
     * The quaternions {@code q} and {@code -q} are the same rotation, but an interpolation
     * between quaternions of the same hemisphere follows the shortest path.
     *
     * @param reference the quaternion giving the hemisphere, not null
     * @return this quaternion
     */
    public Quaternion alignHemisphere(final Quaternion reference) {
        if (Quaternions.dot(values, reference.values) < 0) {
            Quaternions.scale(values, -1, values);
        }
        return this;
    }

    /**
     * Splits this rotation in a swing, turning the given axis, and a twist around the given axis.
     * The product {@code swing.multiply(twist)} is this quaternion. This quaternion is unchanged.
     *
     * <ul>
     *   <li>The axis is a direction in three dimensions and does not need to be of unit length.</li>
     *   <li>The twist is the identity if this rotation is a half turn around an axis perpendicular to the given one.</li>
     * </ul>
     *
     * @param axis the twist axis, not null
     * @return new quaternions: the swing at index 0 and the twist at index 1
     * @throws IllegalArgumentException if the axis has a zero length
     */
    public Quaternion[] swingTwist(final Vector<?> axis) {
        final double length = axis.length();
        if (!(length > 0) || !Double.isFinite(length)) {
            throw new IllegalArgumentException("Axis has no direction: " + axis);
        }
        final double ax = axis.get(0) / length;
        final double ay = axis.get(1) / length;
        final double az = axis.get(2) / length;
        final double projection = values[0]*ax + values[1]*ay + values[2]*az;
        final Quaternion twist = new Quaternion(ax*projection, ay*projection, az*projection, values[3]);
        if (twist.norm() > 1E-12 * norm()) {
            twist.normalize();
        } else {
            twist.set(new Quaternion());
        }
        final Quaternion swing = copy().multiply(twist.copy().inverse());
        return new Quaternion[] {swing, twist};
    }

    /**
     * Mirrors this rotation by a plane through the origin.
     * The result is the rotation of the mirror image of an object rotated by this quaternion.
     * For example the mirror by the YZ plane (normal X) changes the sign of y and z.
     *
     * @param normal normal of the plane, in three dimensions, not necessarily of unit length
     * @return this quaternion
     * @throws IllegalArgumentException if the normal has a zero length
     */
    public Quaternion mirror(final Vector<?> normal) {
        final double length = normal.length();
        if (!(length > 0) || !Double.isFinite(length)) {
            throw new IllegalArgumentException("Normal has no direction: " + normal);
        }
        final double nx = normal.get(0) / length;
        final double ny = normal.get(1) / length;
        final double nz = normal.get(2) / length;
        // The axis is a pseudovector: its mirror image is the opposite of the reflected vector.
        final double twice = 2 * (values[0]*nx + values[1]*ny + values[2]*nz);
        values[0] = twice * nx - values[0];
        values[1] = twice * ny - values[1];
        values[2] = twice * nz - values[2];
        return this;
    }

    /**
     * Transform quaternion in a rotation matrix 3x3.
     * Source : http://jeux.developpez.com/faq/math/?page=quaternions#Q54
     *
     * @return Matrix3
     */
    public Matrix3D toMatrix3() {
        return new Matrix3D(Quaternions.toMatrix(values, null));
    }

    /**
     * Transform quaternion in a rotation matrix 4x4.
     * @return Matrix4
     */
    public Matrix4D toMatrix4() {
        final double[][] matrix = new double[4][4];
        Quaternions.toMatrix(values, matrix);
        matrix[3][3] = 1;
        return new Matrix4D(matrix);
    }

    /**
     * Convert to euler angles.
     * @return euler angle in radians (heading/yaw , elevation/pitch , bank/roll)
     */
    public Vector<?> toEuler(){
        return toMatrix3().toEuler();
    }

    /**
     * Convert quaternion to axis angle.
     * @return rotation axis x, y, z values followed by the rotation angle in radians
     */
    public double[] toAxisAngle(){
        final double[] values = Vectors.normalize(this.values);
        final double[] array = new double[4];
        array[3] = Quaternions.toAxisAngle(values, array);
        return array;
    }

    /**
     * Extract rotation from matrix.
     * The component computed from the square root is the largest one (w, x, y or z),
     * so that the result stays accurate for rotations close to a half turn.
     * http://jeux.developpez.com/faq/math/?page=quaternions#Q55
     *
     * @param matrix
     * @return this Quaternion
     */
    public Quaternion setFromMatrix(final ReadOnly.Matrix<?> matrix){
        final double[][] m = matrix.toArray2Double(ROW_ORDER);
        final double trace = m[0][0] + m[1][1] + m[2][2];

        final double s,x,y,z,w;
        if (trace>0){
            s = 0.5 / Math.sqrt(trace + 1);
            x = ( m[2][1] - m[1][2] ) * s;
            y = ( m[0][2] - m[2][0] ) * s;
            z = ( m[1][0] - m[0][1] ) * s;
            w = 0.25 / s;
        } else if ((m[0][0] >= m[1][1]) && (m[0][0] >= m[2][2])) {
            s = Math.sqrt(1.0 + m[0][0] - m[1][1] - m[2][2]) * 2.0;
            x = 0.25 * s;
            y = (m[0][1] + m[1][0]) / s;
            z = (m[0][2] + m[2][0]) / s;
            w = (m[2][1] - m[1][2]) / s;
        } else if (m[1][1] >= m[2][2]) {
            s = Math.sqrt(1.0 - m[0][0] + m[1][1] - m[2][2]) * 2;
            x = (m[0][1] + m[1][0]) / s;
            y = 0.25 * s;
            z = (m[1][2] + m[2][1]) / s;
            w = (m[0][2] - m[2][0]) / s;
        } else {
            s = Math.sqrt(1.0 - m[0][0] - m[1][1] + m[2][2]) * 2;
            x = (m[0][2] + m[2][0]) / s;
            y = (m[1][2] + m[2][1]) / s;
            z = 0.25 * s;
            w = (m[1][0] - m[0][1]) / s;
        }
        values[0] = x;
        values[1] = y;
        values[2] = z;
        values[3] = w;
        return this;
    }

    /**
     * Set quaternion values from rotation axis and angle.
     * @param axis rotation axis, not null
     * @param angle rotation angle, in radians
     * @return this quaternion
     */
    public Quaternion setFromAngle(Vector<?> axis, double angle) {
        Quaternions.fromAngle(axis, angle, values);
        return this;
    }

    /**
     * Set quaternion values from euler angles.
     *
     * @param euler angles in radians (heading/yaw , elevation/pitch , bank/roll)
     * @return this quaternion
     */
    public Quaternion setFromEuler(Vector<?> euler) {
        return setFromMatrix(new Matrix3D().setFromEuler(euler));
    }

    /**
     * Set quaternion values to shortest rotation between the two unit vectors.
     *
     * @param base starting vector of unit length
     * @param target target vector of unit length
     * @return this quaternion
     */
    public Quaternion setFromUnitVectors(Vector<?> base, Vector<?> target) {
        final double dot = base.dot(target);
        if (dot < -0.999999) {
            //try to find a better value on other axis
            Vector<?> tmpvec3 = UNIT_X.cross(base);
            if (tmpvec3.length() < 0.000001) {
                tmpvec3 = UNIT_Y.cross(base);
            }
            setFromAngle(tmpvec3.normalize(), Math.PI);
        } else if (dot > 0.999999) {
            //no rotation
            values[0] = 0;
            values[1] = 0;
            values[2] = 0;
            values[3] = 1;
        } else {
            final Vector<?> cross = base.cross(target);
            values[0] = cross.get(0);
            values[1] = cross.get(1);
            values[2] = cross.get(2);
            values[3] = 1 + dot;
            normalize();
        }
        return this;
    }

    /**
     * Set quaternion values to the rotation turning a frame to another.
     * A frame is given by an axis and an up direction, in three dimensions.
     *
     * <ul>
     *   <li>The axes are matched exactly.</li>
     *   <li>The up directions are made perpendicular to their axis before being matched.</li>
     *   <li>The vectors do not need to be of unit length.</li>
     * </ul>
     *
     * @param fromAxis axis of the start frame
     * @param fromUp up direction of the start frame
     * @param toAxis axis of the target frame
     * @param toUp up direction of the target frame
     * @return this quaternion
     * @throws IllegalArgumentException if an axis has a zero length or is parallel to its up direction
     */
    public Quaternion setFromFrames(final Vector<?> fromAxis, final Vector<?> fromUp,
                                    final Vector<?> toAxis, final Vector<?> toUp) {
        final Vector<?>[] from = frame(fromAxis, fromUp);
        final Vector<?>[] to = frame(toAxis, toUp);
        // R = B·Aᵀ where the columns of A and B are the directions of the frames.
        final Matrix3D rotation = new Matrix3D();
        final Matrix3D transposed = new Matrix3D();
        for (int i = 0; i < 3; i++) {
            rotation.setCol(i, to[i].toArrayDouble());
            transposed.setRow(i, from[i].toArrayDouble());
        }
        return setFromMatrix(rotation.multiply(transposed));
    }

    /**
     * Returns the orthonormal directions of a frame: the axis, the up direction made perpendicular
     * to the axis, and their cross product.
     *
     * @param axis axis of the frame
     * @param up up direction of the frame
     * @return the three unit directions of the frame
     * @throws IllegalArgumentException if the axis has a zero length or is parallel to the up direction
     */
    private static Vector<?>[] frame(final Vector<?> axis, final Vector<?> up) {
        final double axisLength = axis.length();
        if (!(axisLength > 0) || !Double.isFinite(axisLength)) {
            throw new IllegalArgumentException("Axis has no direction: " + axis);
        }
        final Vector<?> x = axis.scale(1 / axisLength);
        final Vector<?> perpendicular = up.subtract(x.scale(up.dot(x)));
        final double upLength = perpendicular.length();
        if (!(upLength > 1E-12 * up.length()) || !Double.isFinite(upLength)) {
            throw new IllegalArgumentException("Up direction is parallel to the axis: " + up);
        }
        final Vector<?> y = perpendicular.scale(1 / upLength);
        return new Vector<?>[] {x, y, x.cross(y)};
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Quaternion other)) return false;
        for (int i = 0; i < 4; i++) {
            final double v1 = values[i], v2 = other.values[i];
            //positive and negative zero are equal, NaN are equal
            if (v1 != v2 && Double.doubleToRawLongBits(v1) != Double.doubleToRawLongBits(v2)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int hash = 31;
        for (double value : values) {
            //positive and negative zero are equal, so they shall have the same hash code.
            hash += 31 * hash + Double.hashCode(value == 0 ? 0 : value);
        }
        return hash;
    }

    @Override
    public String toString() {
        return "Quaternion" + Arrays.toString(values);
    }

}
