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

import org.opengis.referencing.cs.CoordinateSystem;
import org.opengis.referencing.cs.CoordinateSystemAxis;


/**
 * A dummy implementation of {@link CoordinateSystem}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
@SuppressWarnings("serial")
public final class CoordinateSystemMock extends IdentifiedObjectMock implements CoordinateSystem {
    /**
     * The coordinate system axes.
     */
    private final CoordinateSystemAxis[] axes;

    /**
     * Creates a new coordinate system with the given axes.
     *
     * @param  axes  the coordinate system axes.
     */
    public CoordinateSystemMock (final CoordinateSystemAxis... axes) {
        super("CS");
        this.axes = axes;
    }

    /**
     * Returns the number of dimensions.
     *
     * @return number of axes.
     */
    @Override
    public int getDimension() {
        return axes.length;
    }

    /**
     * Returns the axes in the specified dimension.
     *
     * @param  dimension  index of the desired axis.
     * @return axis at the specified index.
     */
    @Override
    public CoordinateSystemAxis getAxis(int dimension) {
        return axes[dimension];
    }
}
