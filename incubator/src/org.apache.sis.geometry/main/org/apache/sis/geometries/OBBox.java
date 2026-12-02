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
package org.apache.sis.geometries;

import javax.measure.Quantity;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.internal.shared.AbstractGeometry;
import org.apache.sis.geometries.internal.shared.SinglePositionDataPoints;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDRange;
import org.apache.sis.maths.Vector;
import org.apache.sis.measure.Quantities;


/**
 * An oriented BBox geometry defined by a center and half length axis.
 * This is an axis oriented bounding box, see OBBox for the oriented counterpart.
 *
 * @author Johann Sorel (Geomatys)
 */
public final class OBBox extends AbstractGeometry {

    private CoordinateReferenceSystem crs;
    /*
     * The center and the half axes always have double values, see ensure3D(Vector).
     */
    private Vector<?> center;
    private Vector<?> xAxis;
    private Vector<?> yAxis;
    private Vector<?> zAxis;

    /**
     * @param dimension number of dimensions of the bbox, must be 3.
     */
    public OBBox(int dimension) {
        this(Geometries.getUndefinedCRS(dimension));
    }

    /**
     * @param crs obbox coordinate system with three dimensions, not null.
     */
    public OBBox(CoordinateReferenceSystem crs) {
        if (crs.getCoordinateSystem().getDimension() != 3) {
            throw new IllegalArgumentException("Oriented BBox only support 3 dimensions.");
        }
        this.crs = crs;
        center = Vector.of(0.0, 0.0, 0.0);
        xAxis = Vector.of(0.0, 0.0, 0.0);
        yAxis = Vector.of(0.0, 0.0, 0.0);
        zAxis = Vector.of(0.0, 0.0, 0.0);
    }

    @Override
    public GeometryType getGeometryType() {
        return GeometryType.BBOX;
    }

    @Override
    public int getTopologicDimension() {
        return isEmpty() ? -1 : getDimension();
    }

    /**
     * @return an OBBOX is ANALYTIC
     */
    @Override
    public Representation getRepresentation() {
        return Representation.ANALYTIC;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return crs;
    }

    @Override
    public void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
        if (cs.getCoordinateSystem().getDimension() != getCoordinateReferenceSystem().getCoordinateSystem().getDimension()) {
            throw new IllegalArgumentException("New CRS dimension must be the same as previous CRS");
        }
        crs = cs;
    }

    @Override
    public DataPointsType getDataPointsType() {
        return getDataPoints().getType();
    }

    /**
     * @return center of the bounding box.
     */
    public Vector<?> getCenter() {
        return center;
    }

    /**
     * @param center new center of the bounding box, with three dimensions.
     */
    public void setCenter(Vector<?> center) {
        this.center = ensure3D(center);
    }

    /**
     * @return half length vector on X axis.
     */
    public Vector getXAxis() {
        return xAxis;
    }

    /**
     * @param xAxis new half length vector on X axis, with three dimensions.
     */
    public void setXAxis(Vector<?> xAxis) {
        this.xAxis = ensure3D(xAxis);
    }

    /**
     * @return half length vector on Y axis.
     */
    public Vector getYAxis() {
        return yAxis;
    }

    /**
     * @param yAxis new half length vector on Y axis, with three dimensions.
     */
    public void setYAxis(Vector<?> yAxis) {
        this.yAxis = ensure3D(yAxis);
    }

    /**
     * @return half length vector on Z axis.
     */
    public Vector getZAxis() {
        return zAxis;
    }

    /**
     * @param zAxis new half length vector on Z axis, with three dimensions.
     */
    public void setZAxis(Vector<?> zAxis) {
        this.zAxis = ensure3D(zAxis);
    }

    /**
     * Verifies that the given vector has three dimensions and returns it as double values.
     */
    private static Vector<?> ensure3D(Vector<?> vector) {
        if (vector.getDimension() != 3) {
            throw new IllegalArgumentException("Oriented BBox only support 3 dimensions.");
        }
        return vector.copy(DataType.DOUBLE);
    }

    /**
     * {@inheritDoc }
     */
    @Override
    public Envelope getEnvelope() {
        final Vector<?> nxAxis = xAxis.scale(-1);
        final Vector<?> nyAxis = yAxis.scale(-1);
        final Vector<?> nzAxis = zAxis.scale(-1);
        final NDRange env = new NDRange(crs, center, center);
        env.add(center.add( xAxis).add( yAxis).add( zAxis));
        env.add(center.add( xAxis).add( yAxis).add(nzAxis));
        env.add(center.add( xAxis).add(nyAxis).add( zAxis));
        env.add(center.add( xAxis).add(nyAxis).add(nzAxis));
        env.add(center.add(nxAxis).add( yAxis).add( zAxis));
        env.add(center.add(nxAxis).add( yAxis).add(nzAxis));
        env.add(center.add(nxAxis).add(nyAxis).add( zAxis));
        env.add(center.add(nxAxis).add(nyAxis).add(nzAxis));
        return env;
    }

    /**
     * Returns the six faces of this box, oriented outward.
     */
    @Override
    public Geometry getBoundary() {
        final var corners = new Vector<?>[8];
        for (int i = 0; i < corners.length; i++) {
            corners[i] = center.add(((i & 1) != 0) ? xAxis : xAxis.negate())
                               .add(((i & 2) != 0) ? yAxis : yAxis.negate())
                               .add(((i & 4) != 0) ? zAxis : zAxis.negate());
        }
        final boolean leftHanded = xAxis.dot(yAxis.cross(zAxis)) < 0;
        return BBox.boxFaces(getCoordinateReferenceSystem(), corners, leftHanded);
    }

    /**
     * Returns the {@linkplain #getCenter() center} of this box.
     *
     * @see "ISO 19107:2019 section 6.4.4.8"
     */
    @Override
    public Point getCentroid() {
        return GeometryFactory.DEFAULT.createPoint(crs, center.toArrayDouble());
    }

    /**
     * Returns the sum of the areas of the six faces of this box.
     *
     * <ul>
     *   <li>The axes need not be orthogonal: the faces are then parallelograms.</li>
     * </ul>
     *
     * @return area of this box.
     *
     * @see "ISO 19107:2019 section 6.4.28.3"
     */
    public Quantity<?> getArea() {
        final double area = 8 * (xAxis.cross(yAxis).length()
                               + yAxis.cross(zAxis).length()
                               + zAxis.cross(xAxis).length());
        return Quantities.create(area, Geometries.getAreaUnit(this));
    }

    /**
     * Returns the volume of this box.
     *
     * <ul>
     *   <li>The axes need not be orthogonal: the box is then a parallelepiped.</li>
     * </ul>
     *
     * @return volume of this box.
     *
     * @see "ISO 19107:2019 section 6.4.28.4"
     */
    public Quantity<?> getVolume() {
        final double volume = 8 * Math.abs(xAxis.dot(yAxis.cross(zAxis)));
        return Quantities.create(volume, Geometries.getVolumeUnit(this));
    }

    /**
     * Returns the position of this box nearest to the given position.
     * A position inside this box is its own nearest position.
     *
     * <ul>
     *   <li>The axes of this box shall be orthogonal.</li>
     * </ul>
     *
     * @param  position  the position for which to find the nearest position.
     * @return the position of this box nearest to the given position.
     */
    public Vector<?> nearest(final Vector<?> position) {
        final Vector<?> offset = position.copy(DataType.DOUBLE).subtract(center);
        Vector<?> nearest = center;
        for (final Vector<?> axis : new Vector<?>[] {xAxis, yAxis, zAxis}) {
            // Coordinate of the position along the axis, from -1 to 1 inside the box.
            final double t = Math.clamp(offset.dot(axis) / axis.lengthSquare(), -1, 1);
            nearest = nearest.combine(1, axis, t);
        }
        return nearest;
    }

    /**
     * Returns the signed distance from this box to the given position:
     * positive outside the box, negative inside.
     *
     * <ul>
     *   <li>The axes of this box shall be orthogonal and not zero.</li>
     * </ul>
     *
     * @param  position  the position to measure.
     * @return the signed distance, in the units of the coordinate system axes.
     */
    public double signedDistance(final Vector<?> position) {
        final Vector<?> offset = position.copy(DataType.DOUBLE).subtract(center);
        double outside = 0;
        double inside  = Double.NEGATIVE_INFINITY;
        for (final Vector<?> axis : new Vector<?>[] {xAxis, yAxis, zAxis}) {
            // Distance to the nearest face crossing this axis, negative if the position is between the two faces.
            final double length = axis.length();
            final double q = Math.abs(offset.dot(axis)) / length - length;
            outside += Math.max(q, 0) * Math.max(q, 0);
            inside   = Math.max(inside, q);
        }
        return Math.sqrt(outside) + Math.min(inside, 0);
    }

    /**
     * Build oriented bbox from given envelope.
     * @param env
     */
    public void fromEnvelope(Envelope env) {
        setCoordinateReferenceSystem(env.getCoordinateReferenceSystem());
        center = Vector.of(env.getMedian(0), env.getMedian(1), env.getMedian(2));
        xAxis = Vector.of(env.getSpan(0) / 2.0, 0.0, 0.0);
        yAxis = Vector.of(0.0, env.getSpan(1) / 2.0, 0.0);
        zAxis = Vector.of(0.0, 0.0, env.getSpan(2) / 2.0);
    }

    /**
     * Returns the center of this box, as a {@code DataPoints} of one position. The corners of the box are
     * derived from that position and from its axes, so the center is the only position it holds.
     */
    @Override
    public DataPoints getDataPoints() {
        return new SinglePositionDataPoints(this::getCoordinateReferenceSystem, this::getCenter, this::setCenter);
    }

}
