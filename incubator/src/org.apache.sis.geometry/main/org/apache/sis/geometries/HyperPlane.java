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

import java.util.Objects;
import static org.opengis.annotation.Specification.ISO_12113;
import org.opengis.annotation.UML;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.geometry.Envelope;
import org.apache.sis.geometries.internal.shared.AbstractGeometry;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.NDRange;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.maths.Vector;


/**
 * A hyperplane divides the geometric space in two.
 * It is build from a position and a normal.
 *
 * @author Johann Sorel (Geomatys)
 */
@UML(identifier="Plane", specification=ISO_12113)
public final class HyperPlane extends AbstractGeometry{

    /**
     * Must contain a single point.
     */
    private final DataPoints points;

    private Vector<?> normal;

    /**
     * Creates a hyperplane passing by the given position.
     *
     * @param  crs       reference system of the hyperplane, or {@code null} for an undefined one.
     * @param  position  a position the hyperplane passes by, not null.
     * @param  normal    the direction the hyperplane is perpendicular to, not null.
     */
    public HyperPlane(CoordinateReferenceSystem crs, Vector<?> position, Vector<?> normal) {
        points = GeometryFactory.DEFAULT.createDataPoints(NDArrays.of(SampleSystem.of(Geometries.orUndefinedCRS(crs, position.getDimension())), position.getDataType(), 1));
        points.setPosition(0, position);
        this.normal = normal;
    }

    /**
     * Creates a hyperplane passing by the single position of the given {@code DataPoints}.
     * The {@code DataPoints} is taken as-is, so the caller may give the hyperplane the attributes
     * carried by that {@code DataPoints}.
     *
     * @param  points  a position the hyperplane passes by, as a {@code DataPoints} of exactly one position.
     * @param  normal  the direction the hyperplane is perpendicular to, not null.
     * @throws IllegalArgumentException if the given {@code DataPoints} does not hold exactly one position.
     */
    public HyperPlane(DataPoints points, Vector<?> normal) {
        if (points.size() != 1) {
            throw new IllegalArgumentException("HyperPlane sequence must contain one point");
        }
        this.points = points;
        this.normal = normal;
    }

    @Override
    public GeometryType getGeometryType() {
        return GeometryType.HYPERPLANE;
    }

    @Override
    public int getTopologicDimension() {
        return getDimension();
    }

    /**
     * @return an Hyperplane is ANALYTIC
     */
    @Override
    public Representation getRepresentation() {
        return Representation.ANALYTIC;
    }

    public DataPoints getDataPoints() {
        return points;
    }

    public Vector<?> getPosition() {
        return points.getPosition(0);
    }

    public void setPosition(Vector<?> position) {
        points.setPosition(0, position);
    }

    public Vector<?> getNormal() {
        return normal;
    }

    public void setNormal(Vector<?> normal) {
        this.normal = normal;
    }

    /**
     * Returns the signed distance from this hyperplane to the given position:
     * positive on the side the normal points to, negative on the other side.
     *
     * @param  position  the position to measure, of the dimension of this hyperplane.
     * @return the signed distance, in the units of the coordinate system axes.
     */
    public double signedDistance(final Vector<?> position) {
        return offset(position) / normal.length();
    }

    /**
     * Returns the position of this hyperplane nearest to the given position.
     *
     * @param  position  the position to project, of the dimension of this hyperplane.
     * @return the orthogonal projection of the position on this hyperplane.
     */
    public Vector<?> project(final Vector<?> position) {
        return position.copy(DataType.DOUBLE).combine(1, normal, -offset(position) / normal.lengthSquare());
    }

    /**
     * Returns the mirror image of the given position through this hyperplane.
     *
     * @param  position  the position to reflect, of the dimension of this hyperplane.
     * @return the position at the same distance on the other side of this hyperplane.
     */
    public Vector<?> reflect(final Vector<?> position) {
        return position.copy(DataType.DOUBLE).combine(1, normal, -2 * offset(position) / normal.lengthSquare());
    }

    /**
     * Returns the angle between the given direction and this hyperplane.
     *
     * @param  direction  the direction to measure, of the dimension of this hyperplane.
     * @return the angle in radians, from 0 for a direction in this hyperplane to π/2 for a direction along the normal.
     */
    public double angle(final Vector<?> direction) {
        return Math.abs(Math.PI / 2 - direction.shortestAngle(normal));
    }

    /**
     * Returns the dot product of the normal with the vector from the position of this hyperplane to the given position.
     */
    private double offset(final Vector<?> position) {
        return normal.dot(position.copy(DataType.DOUBLE).subtract(getPosition()));
    }

    /**
     * {@inheritDoc}
     *
     * <p>A hyperplane extends to infinity along every direction it contains. It is therefore
     * bounded on one axis only when it is perpendicular to that axis, which happens when the
     * normal is aligned with it. In every other case, including a normal which is null in all
     * its dimensions, the hyperplane spans the whole space on every axis.</p>
     */
    @Override
    public Envelope getEnvelope() {
        final Vector<?> position = getPosition();
        final int dim = normal.getDimension();
        final NDRange bbox = new NDRange(getCoordinateReferenceSystem());
        /*
         * Search the axis the normal is aligned with. There is one only if every other
         * dimension of the normal is null, in which case the hyperplane is flat on it.
         */
        int flat = -1;
        for (int i=0;i<dim;i++){
            if (normal.get(i) != 0){
                if (flat >= 0){
                    flat = -1;
                    break;
                }
                flat = i;
            }
        }
        for (int i=0;i<dim;i++){
            if (i == flat){
                bbox.setRange(i, position.get(i), position.get(i));
            } else {
                bbox.setRange(i, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
            }
        }
        return bbox;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public CoordinateReferenceSystem getCoordinateReferenceSystem() {
        return points.getCoordinateReferenceSystem();
    }

    /**
     * Returns the empty geometry: a hyperplane extends to infinity in all its directions, so it has no edge.
     */
    @Override
    public Geometry getBoundary() {
        return GeometryFactory.DEFAULT.createEmpty(getCoordinateReferenceSystem());
    }

    @Override
    public void setCoordinateReferenceSystem(CoordinateReferenceSystem crs) throws IllegalArgumentException {
        points.setCoordinateReferenceSystem(crs);
    }

    @Override
    public DataPointsType getDataPointsType() {
        return points.getType();
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final HyperPlane other = (HyperPlane) obj;
        if (!Objects.equals(this.points, other.points)) {
            return false;
        }
        return this.normal == other.normal || (this.normal != null && this.normal.equals(other.normal));
    }

    @Override
    public int hashCode() {
        int hash = 3;
        hash = 89 * hash + Objects.hashCode(this.points);
        hash = 89 * hash + Objects.hashCode(this.normal);
        return hash;
    }
}
