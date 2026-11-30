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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import javax.measure.Quantity;
import org.opengis.coordinate.MismatchedDimensionException;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.geometries.internal.shared.IndexedPoint;
import org.apache.sis.geometries.surface.Polygon;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vectors;
import org.apache.sis.maths.Vector;
import org.apache.sis.measure.Quantities;


/**
 * A BBOx geometry defined by lower and upper corners.
 * This is not an axis oriented bounding box, see OBBox for the oriented counterpart.
 *
 * @author Johann Sorel (Geomatys)
 */
public final class BBox extends GeneralEnvelope implements Geometry {

    private Map<String,Object> properties;

    /**
     * @param dimension number of dimensions of the bbox, must be positive.
     */
    public BBox(int dimension) {
        super(Geometries.getUndefinedCRS(dimension));
    }

    /**
     * @param dimension number of dimensions of the bbox, must be positive.
     * @param corners lower corner and higher corner, in crs axis order
     */
    public BBox(int dimension, double ... corners) {
        super(Geometries.getUndefinedCRS(dimension));
        setEnvelope(corners);
    }

    /**
     * @param lower lower corner
     * @param upper upper corner
     */
    public BBox(Vector<?> lower, Vector<?> upper) {
        super(lower.asDirectPostion(null), upper.asDirectPostion(null));
        ensureCRS();
    }

    /**
     * @param crs sphere coordinate system, not null.
     */
    public BBox(CoordinateReferenceSystem crs) {
        super(crs);
    }

    /**
     * @param crs sphere coordinate system, not null.
     * @param corners lower corner and higher corner, in crs axis order
     */
    public BBox(CoordinateReferenceSystem crs, double ... corners) {
        super(crs);
        setEnvelope(corners);
    }

    /**
     * @param env Envelope to copy crs and coordinates from.
     */
    public BBox(Envelope env) {
        super(env);
        ensureCRS();
    }

    /**
     * Adds a position given as a vector to this box.
     *
     * @param  position  the position to add.
     * @throws MismatchedDimensionException if the vector does not have the dimension of this box.
     */
    public void add(final Vector<?> position) throws MismatchedDimensionException {
        add(position.asDirectPostion(null));
    }

    /**
     * Returns the lower corner of this box as a vector.
     * Changes to the returned vector do not change this box.
     *
     * @return a copy of the lower corner.
     */
    public Vector<?> getLower() {
        final double[] corner = new double[getDimension()];
        for (int i = 0; i < corner.length; i++) {
            corner[i] = getLower(i);
        }
        return Vectors.create(corner, DataType.DOUBLE);
    }

    /**
     * Returns the upper corner of this box as a vector.
     * Changes to the returned vector do not change this box.
     *
     * @return a copy of the upper corner.
     */
    public Vector<?> getUpper() {
        final double[] corner = new double[getDimension()];
        for (int i = 0; i < corner.length; i++) {
            corner[i] = getUpper(i);
        }
        return Vectors.create(corner, DataType.DOUBLE);
    }

    /**
     * Assigns an undefined reference system if this box has none,
     * since the reference system of a geometry is never null.
     */
    private void ensureCRS() {
        if (super.getCoordinateReferenceSystem() == null) {
            super.setCoordinateReferenceSystem(Geometries.getUndefinedCRS(getDimension()));
        }
    }

    /**
     * Sets the reference system of this box, or an undefined one if the given one is null.
     * The coordinates are not transformed.
     */
    @Override
    public void setCoordinateReferenceSystem(final CoordinateReferenceSystem crs) {
        super.setCoordinateReferenceSystem(Geometries.orUndefinedCRS(crs, getDimension()));
    }

    @Override
    public GeometryType getGeometryType() {
        return GeometryType.BBOX;
    }

    /**
     * Returns the topological dimension of this box: the number of axes of its coordinate
     * reference system, or −1 if the box is empty.
     */
    @Override
    public int getTopologicDimension() {
        return isEmpty() ? -1 : getDimension();
    }

    /**
     * @return a BBOX is ANALYTIC
     */
    @Override
    public Representation getRepresentation() {
        return Representation.ANALYTIC;
    }

    /**
     * {@inheritDoc }
     */
    @Override
    public Envelope getEnvelope() {
        return this.clone();
    }

    /**
     * Returns the boundary of this box: its two end points in 1 dimension, a counterclockwise ring
     * in 2 dimensions, or its six faces oriented outward in 3 dimensions. An empty box has an empty
     * boundary.
     *
     * @throws UnsupportedOperationException if this box has more than 3 dimensions.
     */
    @Override
    public Geometry getBoundary() {
        final int dim = getDimension();
        final CoordinateReferenceSystem crs = getCoordinateReferenceSystem();
        final GeometryFactory factory = GeometryFactory.DEFAULT;
        if (isEmpty()) {
            return factory.createEmpty(crs);
        }
        switch (dim) {
            case 1: {
                return factory.createMultiPoint(crs, factory.createPoint(crs, getMinimum(0)),
                                                     factory.createPoint(crs, getMaximum(0)));
            }
            case 2: {
                final double xmin = getMinimum(0), xmax = getMaximum(0);
                final double ymin = getMinimum(1), ymax = getMaximum(1);
                return factory.createLinearRing(factory.createDataPoints(NDArrays.of(SampleSystem.of(crs),
                        xmin, ymin,  xmax, ymin,  xmax, ymax,  xmin, ymax,  xmin, ymin)));
            }
            case 3: {
                final var corners = new Vector<?>[8];
                for (int i = 0; i < corners.length; i++) {
                    final double[] corner = new double[3];
                    for (int k = 0; k < 3; k++) {
                        corner[k] = ((i & (1 << k)) != 0) ? getMaximum(k) : getMinimum(k);
                    }
                    corners[i] = Vectors.create(corner, DataType.DOUBLE);
                }
                return boxFaces(crs, corners, false);
            }
            default: {
                throw new UnsupportedOperationException("The boundary of a box is computed in 3 dimensions at most.");
            }
        }
    }

    /**
     * Returns the six faces of a 3-dimensional box, each one a quadrilateral whose vertices are in
     * counterclockwise order when seen from outside the box, so that its up-normal points outward.
     *
     * @param  crs      reference system of the corners.
     * @param  corners  the 8 corners of the box. The corner at index <var>i</var> is on the upper side
     *                  of the box axis <var>k</var> if the bit <var>k</var> of <var>i</var> is set.
     * @param  reverse  whether the box axes are a left-handed system, which reverses the orientation.
     * @return the six faces of the box.
     */
    static GeometryCollection<Polygon> boxFaces(final CoordinateReferenceSystem crs,
            final Vector<?>[] corners, final boolean reverse)
    {
        final int[][] faces = {
            {0, 4, 6, 2},   // Lower side of axis 0.
            {1, 3, 7, 5},   // Upper side of axis 0.
            {0, 1, 5, 4},   // Lower side of axis 1.
            {2, 6, 7, 3},   // Upper side of axis 1.
            {0, 2, 3, 1},   // Lower side of axis 2.
            {4, 5, 7, 6}    // Upper side of axis 2.
        };
        final GeometryFactory factory = GeometryFactory.DEFAULT;
        final var polygons = new Polygon[faces.length];
        for (int f = 0; f < faces.length; f++) {
            final var ring = new ArrayList<Vector<?>>(5);
            for (int k = 0; k < 4; k++) {
                ring.add(corners[faces[f][reverse ? 3 - k : k]]);
            }
            ring.add(ring.get(0));
            polygons[f] = factory.createPolygon(factory.createLinearRing(factory.createDataPoints(
                    NDArrays.of(ring, SampleSystem.of(crs), DataType.DOUBLE))), null);
        }
        return factory.createMultiPolygon(crs, polygons);
    }

    /**
     * Returns the median position of this box, or {@code null} if this box is empty.
     *
     * <ul>
     *   <li>On an axis with wraparound, the median of a box crossing the anti-meridian
     *       is on the anti-meridian side.</li>
     * </ul>
     *
     * @see "ISO 19107:2019 section 6.4.4.8"
     */
    @Override
    public Point getCentroid() {
        if (isEmpty()) {
            return null;
        }
        final double[] median = new double[getDimension()];
        for (int i = 0; i < median.length; i++) {
            median[i] = getMedian(i);
        }
        return GeometryFactory.DEFAULT.createPoint(getCoordinateReferenceSystem(), median);
    }

    /**
     * Returns the area of this box: the interior area in 2 dimensions,
     * or the sum of the areas of the six faces in 3 dimensions.
     *
     * <ul>
     *   <li>An axis whose span is zero, negative or undefined contributes a length of zero.</li>
     *   <li>The area is planar, in the units of the coordinate system axes.</li>
     * </ul>
     *
     * @return area of this box.
     * @throws UnsupportedOperationException if this box has not 2 or 3 dimensions.
     *
     * @see "ISO 19107:2019 section 6.4.25.7"
     * @see "ISO 19107:2019 section 6.4.28.3"
     */
    public Quantity<?> getArea() {
        final double area;
        switch (getDimension()) {
            case 2: {
                area = length(0) * length(1);
                break;
            }
            case 3: {
                final double a = length(0), b = length(1), c = length(2);
                area = 2 * (a*b + b*c + c*a);
                break;
            }
            default: {
                throw new UnsupportedOperationException("The area of a box is computed in 2 or 3 dimensions only.");
            }
        }
        return Quantities.create(area, Geometries.getAreaUnit(this));
    }

    /**
     * Returns the volume of this box.
     *
     * <ul>
     *   <li>An axis whose span is zero, negative or undefined contributes a length of zero.</li>
     * </ul>
     *
     * @return volume of this box.
     * @throws UnsupportedOperationException if this box has not 3 dimensions.
     *
     * @see "ISO 19107:2019 section 6.4.28.4"
     */
    public Quantity<?> getVolume() {
        if (getDimension() != 3) {
            throw new UnsupportedOperationException("The volume of a box is computed in 3 dimensions only.");
        }
        return Quantities.create(length(0) * length(1) * length(2), Geometries.getVolumeUnit(this));
    }

    /**
     * Returns the position of this box nearest to the given position.
     * A position inside this box is its own nearest position.
     *
     * @param  position  the position for which to find the nearest position, of the dimension of this box.
     * @return the position of this box nearest to the given position.
     */
    public Vector<?> nearest(final Vector<?> position) {
        final double[] nearest = new double[getDimension()];
        for (int i = 0; i < nearest.length; i++) {
            nearest[i] = Math.clamp(position.get(i), getMinimum(i), getMaximum(i));
        }
        return Vector.of(nearest);
    }

    /**
     * Returns the signed distance from this box to the given position:
     * positive outside the box, negative inside.
     *
     * @param  position  the position to measure, of the dimension of this box.
     * @return the signed distance, in the units of the coordinate system axes.
     */
    public double signedDistance(final Vector<?> position) {
        double outside = 0;
        double inside  = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < getDimension(); i++) {
            // Distance to the nearest face on this axis, negative if the position is between the faces.
            final double q = Math.abs(position.get(i) - getMedian(i)) - getSpan(i) / 2;
            outside += Math.max(q, 0) * Math.max(q, 0);
            inside   = Math.max(inside, q);
        }
        return Math.sqrt(outside) + Math.min(inside, 0);
    }

    /**
     * Returns the span of this box on the given axis, or zero if that span is not positive.
     */
    private double length(final int dimension) {
        final double span = getSpan(dimension);
        return (span > 0) ? span : 0;
    }

    @Override
    public synchronized Map<String, Object> userProperties() {
        if (properties == null) {
            properties = new HashMap<>();
        }
        return properties;
    }

    @Override
    public DataPointsType getDataPointsType() {
        return getDataPoints().getType();
    }

    /**
     * Returns the two corners of this box, the lower one first, as a {@code DataPoints} of two positions.
     * Those corners are what this box is made of, so writing a position through the returned
     * {@code DataPoints} moves the corresponding corner.
     */
    @Override
    public DataPoints getDataPoints() {
        return new Corners();
    }

    /**
     * The two corners of the enclosing box, seen as a {@code DataPoints} of two positions.
     * This class holds no coordinate of its own: it reads and writes the box.
     */
    private final class Corners implements DataPoints {

        @Override
        public CoordinateReferenceSystem getCoordinateReferenceSystem() {
            return BBox.this.getCoordinateReferenceSystem();
        }

        @Override
        public void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
            BBox.this.setCoordinateReferenceSystem(cs);
        }

        @Override
        public DataPointsType getType() {
            final DataPointsType.Template type = new DataPointsType.Template();
            type.addOrReplaceAttribute(DataPointsType.ATT_POSITION,
                    SampleSystem.of(BBox.this.getCoordinateReferenceSystem()), DataType.DOUBLE);
            return type;
        }

        @Override
        public int size() {
            return 2;
        }

        @Override
        public Point getPoint(int index) {
            ensureValid(index);
            return new IndexedPoint(this, index);
        }

        @Override
        public Vector<?> getPosition(int index) {
            ensureValid(index);
            return (index == 0) ? getLower() : getUpper();
        }

        @Override
        public void setPosition(int index, Vector<?> value) {
            ensureValid(index);
            final int dim = getDimension();
            for (int i = 0; i < dim; i++) {
                if (index == 0) {
                    setRange(i, value.get(i), getMaximum(i));
                } else {
                    setRange(i, getMinimum(i), value.get(i));
                }
            }
        }

        @Override
        public Vector<?> getAttribute(int index, String name) {
            return DataPointsType.ATT_POSITION.equals(name) ? getPosition(index) : null;
        }

        @Override
        public void setAttribute(int index, String name, Vector<?> value) {
            if (!DataPointsType.ATT_POSITION.equals(name)) {
                throw new IllegalArgumentException("A box holds no \"" + name + "\" attribute.");
            }
            setPosition(index, value);
        }

        /**
         * Verifies that the given index is one of the two corners.
         */
        private void ensureValid(final int index) {
            if (index != 0 && index != 1) {
                throw new IndexOutOfBoundsException("A box has two corners, at index 0 and 1.");
            }
        }

        @Override
        public int hashCode() {
            return DataPoints.hashCode(this);
        }

        @Override
        public boolean equals(Object obj) {
            return DataPoints.equals(this, obj);
        }
    }

}
