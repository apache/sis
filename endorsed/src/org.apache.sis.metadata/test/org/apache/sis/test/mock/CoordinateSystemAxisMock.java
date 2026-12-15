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
    private final String abbreviation;

    /**
     * The axis direction.
     */
    private AxisDirection direction;

    /**
     * The axis unit of measurement.
     */
    private Unit<?> unit;

    /**
     * Creates a new axis for the given name and abbreviation.
     * Axis direction and units are undefined.
     *
     * @param name          the axis name.
     * @param abbreviation  the axis abbreviation.
     */
    public CoordinateSystemAxisMock(final String name, final String abbreviation) {
        super(name);
        this.abbreviation = abbreviation;
    }

    /**
     * Creates a new axis for the given name, axis direction and units.
     *
     * @param name          the axis name.
     * @param direction     the axis direction.
     * @param unit          the axis unit of measurement.
     */
    public CoordinateSystemAxisMock(final String name, final AxisDirection direction, final Unit<?> unit) {
        this(name, name);
        this.direction = direction;
        this.unit = unit;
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
    @Override public AxisDirection        getDirection()         {return direction;}
    @Override public double               getMinimumValue()      {return Double.NEGATIVE_INFINITY;}
    @Override public double               getMaximumValue()      {return Double.POSITIVE_INFINITY;}
    @Override public RangeMeaning         getRangeMeaning()      {return RangeMeaning.EXACT;}
    @Override public Unit<?>              getUnit()              {return unit;}
}
