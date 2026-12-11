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
package org.apache.sis.test.mock;

import javax.measure.Unit;
import org.apache.sis.measure.Units;
import org.opengis.referencing.cs.AxisDirection;
import org.opengis.referencing.cs.CoordinateSystem;
import org.opengis.referencing.cs.CoordinateSystemAxis;
import org.opengis.referencing.cs.RangeMeaning;


/**
 * A dummy implementation of {@link CoordinateSystemAxis}.
 * Implements also {@link CoordinateSystem} for the purpose of tests which need some context.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
@SuppressWarnings("serial")
public class CoordinateSystemAxisMock extends IdentifiedObjectMock
        implements CoordinateSystemAxis, CoordinateSystem
{
    /**
     * The axis abbreviation.
     */
    final String abbreviation;

    /**
     * Creates a new axis for the given name.
     *
     * @param name          the axis name.
     * @param abbreviation  the axis abbreviation.
     */
    public CoordinateSystemAxisMock(final String name, final String abbreviation) {
        super(name);
        this.abbreviation = abbreviation;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected Object[] properties() {
        return new Object[] {getCode(), alias, abbreviation};
    }

    @Override public String               getAbbreviation()      {return abbreviation;}
    @Override public int                  getDimension()         {return 1;}
    @Override public CoordinateSystemAxis getAxis(int dimension) {return this;}
    @Override public AxisDirection        getDirection()         {return null;}
    @Override public RangeMeaning         getRangeMeaning()      {return RangeMeaning.EXACT;}
    @Override public Unit<?>              getUnit()              {return null;}

    /**
     * A coordinate system axis with a direction and a unit of measurement.
     * The axis is also its own one-dimensional coordinate system.
     */
    @SuppressWarnings("serial")
    private static final class Axis extends CoordinateSystemAxisMock {
        /** The axis direction. */
        private final AxisDirection direction;

        /** The axis unit of measurement. */
        private final Unit<?> unit;

        /** Creates a new axis of the given name, direction and unit. */
        Axis(final String name, final AxisDirection direction, final Unit<?> unit) {
            super(name, name);
            this.direction = direction;
            this.unit      = unit;
        }

        @Override public AxisDirection getDirection() {return direction;}
        @Override public Unit<?>       getUnit()      {return unit;}
    }

    /**
     * A coordinate system made of an arbitrary number of axes.
     */
    @SuppressWarnings("serial")
    private static final class CS extends CoordinateSystemAxisMock {
        /** The coordinate system axes. */
        private final CoordinateSystemAxis[] axes;

        /** Creates a new coordinate system with the given axes. */
        CS(final CoordinateSystemAxis... axes) {
            super("CS", "CS");
            this.axes = axes;
        }

        @Override public int getDimension() {return axes.length;}
        @Override public CoordinateSystemAxis getAxis(int dimension) {return axes[dimension];}
    }

    /**
     * Returns a geographic coordinate system with (latitude, longitude, height) axes.
     * Latitudes and longitudes are in degrees, heights are in metres.
     */
    public static CoordinateSystem geographic() {
        return new CS(new Axis("Latitude",  AxisDirection.NORTH, Units.DEGREE),
                      new Axis("Longitude", AxisDirection.EAST,  Units.DEGREE),
                      new Axis("Height",    AxisDirection.UP,    Units.METRE));
    }

    /**
     * Returns a projected coordinate system with (easting, northing, height, time) axes.
     * Units of measurement are intentionally different for each axis.
     */
    public static CoordinateSystem projected() {
        return new CS(new Axis("Easting",  AxisDirection.EAST,   Units.METRE),
                      new Axis("Northing", AxisDirection.NORTH,  Units.KILOMETRE),
                      new Axis("Height",   AxisDirection.UP,     Units.FOOT),
                      new Axis("Time",     AxisDirection.FUTURE, Units.SECOND));
    }
}
