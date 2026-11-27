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
package org.apache.sis.geometries.solid;

import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.Plane;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.Representation;
import org.apache.sis.geometries.internal.shared.AbstractGeometry;
import org.apache.sis.geometries.internal.shared.ConcatenatedDataPoints;
import org.apache.sis.geometries.surface.Sphere;
import org.apache.sis.maths.Vector;


/**
 * A Frustum is a delimited space defined by one or many planes.
 * It is often used to clip models outside the camera visible area.
 *
 * <p>Constraints:</p>
 * <ul>
 *   <li>The normal of each plane points toward the inside of the frustum.</li>
 *   <li>The sizes of the planes are ignored: each plane is taken as infinite.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
public final class Frustrum extends AbstractGeometry {

    private final Plane[] planes;

    public Frustrum(Plane[] planes) {
        this.planes = planes;
    }

    @Override
    public GeometryType getGeometryType() {
        return GeometryType.FRUSTRUM;
    }

    /**
     * @return a Frustrum is ANALYTIC
     */
    @Override
    public Representation getRepresentation() {
        return Representation.ANALYTIC;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    public Plane[] getPlanes() {
        return planes;
    }

    /**
     * Returns whether the given position is inside this frustum or on its boundary.
     *
     * @param  position  the position to test.
     * @return whether the position is on the inner side of all planes.
     */
    public boolean contains(final Vector<?> position) {
        for (final Plane plane : planes) {
            if (plane.signedDistance(position) < 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns whether the given box is entirely outside this frustum, for culling the shapes which cannot be seen.
     *
     * <ul>
     *   <li>The test is conservative: a box is outside when it is entirely behind one of the planes,
     *       so a box near an edge or a corner of the frustum may be reported as not outside.</li>
     * </ul>
     *
     * @param  box  the box to test, of the dimension of the planes.
     * @return {@code true} if the box is certainly outside, {@code false} if it may intersect this frustum.
     */
    public boolean isOutside(final Envelope box) {
        for (final Plane plane : planes) {
            // The corner of the box which is the farthest toward the inside of the plane.
            final Vector<?> normal = plane.getNormal();
            final double[] corner = new double[box.getDimension()];
            for (int i = 0; i < corner.length; i++) {
                corner[i] = (normal.get(i) >= 0) ? box.getMaximum(i) : box.getMinimum(i);
            }
            if (plane.signedDistance(Vector.of(corner)) < 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns whether the ball bounded by the given sphere is entirely outside this frustum,
     * for culling the shapes which cannot be seen.
     *
     * <ul>
     *   <li>The test is conservative: a ball is outside when it is entirely behind one of the planes,
     *       so a ball near an edge or a corner of the frustum may be reported as not outside.</li>
     * </ul>
     *
     * @param  sphere  the sphere to test, of the dimension of the planes.
     * @return {@code true} if the ball is certainly outside, {@code false} if it may intersect this frustum.
     */
    public boolean isOutside(final Sphere sphere) {
        for (final Plane plane : planes) {
            if (plane.signedDistance(sphere.getCenter()) < -sphere.getRadius()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the reference system of the planes, taken from the first one.
     */
    @Override
    public CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return planes[0].getCoordinateReferenceSystem();
    }

    /**
     * Sets the reference system of all the planes.
     */
    @Override
    public void setCoordinateReferenceSystem(CoordinateReferenceSystem crs) throws IllegalArgumentException {
        for (final Plane plane : planes) {
            plane.setCoordinateReferenceSystem(crs);
        }
    }

    /**
     * Returns the type of the data points of the planes, taken from the first one.
     */
    @Override
    public DataPointsType getDataPointsType() {
        return planes[0].getDataPointsType();
    }

    @Override
    public Envelope getEnvelope() {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    @Override
    public Geometry getBoundary() {
        throw new UnsupportedOperationException("Not supported yet.");
    }

    /**
     * Returns the positions of the planes delimiting this frustum,
     * in the order this frustum holds them.
     */
    @Override
    public DataPoints getDataPoints() {
        return ConcatenatedDataPoints.of(planes);
    }

    /**
     * Returns 3: a frustum is the volume enclosed by its planes.
     */
    @Override
    public int getTopologicDimension() {
        return 3;
    }

}
