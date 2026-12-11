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
package org.apache.sis.referencing.internal.shared;

import java.util.List;
import java.util.ArrayList;
import java.util.Objects;
import java.time.Instant;
import java.time.temporal.TemporalAmount;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CompoundCRS;
import org.opengis.referencing.crs.TemporalCRS;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.crs.DefaultTemporalCRS;
import org.apache.sis.metadata.iso.extent.DefaultTemporalExtent;
import org.apache.sis.geometry.AbstractEnvelope;
import org.apache.sis.temporal.GeneralDuration;
import org.apache.sis.measure.Range;


/**
 * Convenience methods for accessing the temporal component of an object (envelope, grid geometry…).
 * Instances are created by calls to {@code ofFirst(…)} or {@code ofAll(…)} static methods.
 * Then, {@link Envelope} bounds can be obtained or modified as {@link Instant} values.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class TemporalAccessor {
    /**
     * Empty array of instants.
     */
    public static final Instant[] EMPTY = new Instant[0];

    /**
     * Dimension of the temporal component.
     */
    public final int dimension;

    /**
     * Converter from floating point numbers to dates.
     */
    public final DefaultTemporalCRS timeCRS;

    /**
     * Creates a new accessor for the given coordinate reference system.
     *
     * @param  crs     the coordinate reference system.
     * @param  offset  the dimension of the temporal component in the enclosing <abbr>CRS</abbr>.
     */
    private TemporalAccessor(final TemporalCRS crs, final int offset) {
        timeCRS = DefaultTemporalCRS.castOrCopy(crs);
        dimension = offset;
    }

    /**
     * Creates a new temporal accessor for elements at the given dimensions.
     * This method searches for a temporal component in the given <abbr>CRS</abbr>.
     *
     * @param  crs     the coordinate reference system which may contain a temporal component, or {@code null}.
     * @param  offset  offset to add to the dimension indices. Non-zero only during recursive calls.
     * @param  addTo   where to add the temporal accessor, or {@code null} for returning the first one.
     * @return the temporal accessor, or {@code null} if no temporal component has been found.
     */
    private static TemporalAccessor of(final CoordinateReferenceSystem crs, int offset, final List<TemporalAccessor> addTo) {
        if (crs instanceof TemporalCRS) {
            final var accessor = new TemporalAccessor((TemporalCRS) crs, offset);
            if (addTo == null) {
                return accessor;
            }
            addTo.add(accessor);
        } else if (crs instanceof CompoundCRS) {
            /*
             * While the temporal component is usually the last component, we nevertheless
             * test in increasing dimension order because a CRS may have two temporal axes
             * (in meteorology), in which case the first axis is more likely to be the one
             * for the data (the second time axis is the runtime axis or reference time).
             */
            for (final CoordinateReferenceSystem component : ((CompoundCRS) crs).getComponents()) {
                final TemporalAccessor accessor = of(component, offset, addTo);
                if (accessor != null) {
                    return accessor;
                }
                offset += CRS.getDimensionOrZero(component);
            }
        }
        return null;
    }

    /**
     * Creates a new temporal accessor for elements at the first temporal dimension.
     * This method searches for a temporal component in the given <abbr>CRS</abbr>.
     *
     * @param  crs  the coordinate reference system which may contain a temporal component, or {@code null}.
     * @return the temporal accessor, or {@code null} if no temporal component has been found.
     */
    public static TemporalAccessor ofFirst(final CoordinateReferenceSystem crs) {
        return of(crs, 0, null);
    }

    /**
     * Creates a new temporal accessor for all temporal elements at the given dimensions.
     * This method searches for all temporal components in the given <abbr>CRS</abbr>.
     *
     * @param  crs  the coordinate reference system which may contain temporal components, or {@code null}.
     * @return the temporal accessors, or an empty list if no temporal component has been found.
     */
    public static List<TemporalAccessor> ofAll(final CoordinateReferenceSystem crs) {
        final var addTo = new ArrayList<TemporalAccessor>(2);
        of(crs, 0, addTo);
        return addTo;
    }

    /**
     * Returns the lower and upper values in the given envelope. It is caller's responsibility to ensure
     * that the envelope CRS is the same as the one used for creating this {@code TemporalAccessor}.
     *
     * @param  envelope  the envelope from which to get the start time end end time.
     * @return the start time and end time in an array of length 1 or 2, or an empty array if none.
     */
    @SuppressWarnings({"fallthrough", "ReturnOfCollectionOrArrayField"})
    public Instant[] getTimeBounds(final AbstractEnvelope envelope) {
        Instant startTime = timeCRS.toInstant(envelope.getLower(dimension));
        Instant endTime   = timeCRS.toInstant(envelope.getUpper(dimension));
        if (startTime == null) {
            if (endTime == null) {
                return EMPTY;
            }
            startTime = endTime;
            endTime = null;
        }
        final var times = new Instant[(endTime != null) ? 2 : 1];
        switch (times.length) {
            default: times[1] = endTime;        // Fall through.
            case 1:  times[0] = startTime;      // Fall through.
            case 0:  break;
        }
        return times;
    }

    /**
     * Returns the temporal range of given envelope. It is caller's responsibility to ensure that
     * the envelope CRS is the same as the one used for creating this {@code TemporalAccessor}.
     *
     * @param  envelope  the envelope from which to get the start time end end time.
     * @return the start time and end time.
     *
     * @see org.apache.sis.geometry.Envelopes#toTimeRange(Envelope)
     */
    public Range<Instant> getTimeRange(final Envelope envelope) {
        return new Range<>(Instant.class,
                timeCRS.toInstant(envelope.getMinimum(dimension)), true,
                timeCRS.toInstant(envelope.getMaximum(dimension)), true);
    }

    /**
     * Copies the temporal extent from an envelope to a metadata object.
     *
     * @param  envelope  the source envelope.
     * @param  target    the target temporal extent.
     */
    public void setTemporalExtent(final Envelope envelope, final DefaultTemporalExtent target) {
        target.setBounds(timeCRS.toInstant(envelope.getMinimum(dimension)),
                         timeCRS.toInstant(envelope.getMaximum(dimension)));
    }

    /**
     * Returns the resolution as a temporal object for each temporal axis.
     * If any argument is {@code null}, this method returns an empty array.
     *
     * @param  resolutions  the resolution in all dimensions of the <abbr>CRS</abbr>.
     * @param  crs          the <abbr>CRS</abbr> in which the resolutions are givens.
     * @return the given resolutions as temporal objects, or an empty array if none.
     */
    public static TemporalAmount[] getTemporalResolution(final double[] resolutions, final CoordinateReferenceSystem crs) {
        if (resolutions == null) {
            return new TemporalAmount[0];
        }
        return ofAll(crs).stream()
                .map((t) -> t.timeCRS.toDuration(resolutions[t.dimension]))
                .filter(Objects::nonNull).toArray(TemporalAmount[]::new);
    }

    /**
     * Writes the temporal resolution for each temporal axis.
     * Only the array elements at the indices of temporal resolutions will be set.
     * Other array elements will be left unchanged.
     *
     * @param resolutions  the temporal resolutions, or {@code null} if none.
     * @param crs          the <abbr>CRS</abbr> in which the resolutions will be set.
     * @param target       to array where to write the temporal resolution.
     */
    public static void setTemporalResolution(final TemporalAmount[] resolutions, final CoordinateReferenceSystem crs, final double[] target) {
        if (resolutions != null && resolutions.length != 0) {
            final List<TemporalAccessor> r = ofAll(crs);
            for (int i = Math.min(resolutions.length, r.size()); --i >= 0;) {
                final TemporalAccessor t = r.get(i);
                target[t.dimension] = t.timeCRS.toValue(GeneralDuration.toDuration(resolutions[i]));
            }
        }
    }
}
