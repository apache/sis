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
package org.apache.sis.anari.mapping;

import org.apache.sis.maths.Matrix;
import org.apache.sis.maths.Matrix4D;
import org.apache.sis.maths.Similarity3D;

/**
 * Converts SIS scene-graph transforms into the column-major 4x4 float array
 * expected by ANARI's FLOAT32_MAT4 parameters (instance/camera/sampler transforms).
 *
 * @author Johann Sorel
 */
public final class TransformConversion {

    private TransformConversion() {
    }

    /**
     * @return 16 element column-major matrix
     */
    public static float[] toColumnMajorMat4(Similarity3D similarity) {
        return toColumnMajorMat4(similarity.toMatrix());
    }

    /**
     * @return 16 element column-major matrix
     */
    public static float[] toColumnMajorMat4(Matrix4D matrix) {
        return matrix.toArrayFloat(Matrix.COL_ORDER);
    }

    /**
     * Transform a 3D point (implicit w=1) by the given matrix.
     *
     * @return new float[3] transformed point
     */
    public static float[] transformPoint(Matrix4D matrix, double x, double y, double z) {
        final float px = (float) (matrix.get(0, 0) * x + matrix.get(0, 1) * y + matrix.get(0, 2) * z + matrix.get(0, 3));
        final float py = (float) (matrix.get(1, 0) * x + matrix.get(1, 1) * y + matrix.get(1, 2) * z + matrix.get(1, 3));
        final float pz = (float) (matrix.get(2, 0) * x + matrix.get(2, 1) * y + matrix.get(2, 2) * z + matrix.get(2, 3));
        return new float[]{px, py, pz};
    }

    /**
     * Transform a 3D direction (implicit w=0, translation ignored) by the
     * given matrix's rotation/scale part.
     *
     * @return new float[3] transformed direction, not normalized
     */
    public static float[] transformDirection(Matrix4D matrix, double x, double y, double z) {
        final float dx = (float) (matrix.get(0, 0) * x + matrix.get(0, 1) * y + matrix.get(0, 2) * z);
        final float dy = (float) (matrix.get(1, 0) * x + matrix.get(1, 1) * y + matrix.get(1, 2) * z);
        final float dz = (float) (matrix.get(2, 0) * x + matrix.get(2, 1) * y + matrix.get(2, 2) * z);
        return new float[]{dx, dy, dz};
    }
}
