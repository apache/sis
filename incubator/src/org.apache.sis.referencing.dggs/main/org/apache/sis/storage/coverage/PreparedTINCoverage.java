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
package org.apache.sis.storage.coverage;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.surface.TIN;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.referencing.CRS;
import org.apache.sis.util.ArgumentChecks;


/**
 * A TIN coverage over TINs held in memory, with an index for finding triangles.
 *
 * <ul>
 *   <li>Without explicit sample dimensions, each one-component attribute of the first TIN becomes
 *       a sample dimension, sorted by name. The position attribute is excluded.</li>
 *   <li>Explicit sample dimensions must each name a one-component attribute of every TIN.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 */
public final class PreparedTINCoverage extends TINCoverage {
    /**
     * The TINs of this coverage.
     */
    private final GeometryCollection<? extends TIN> geometry;

    /**
     * The sample dimensions, in the order of the sample values.
     */
    private final List<SampleDimension> sampleDimensions;

    /**
     * Creates a coverage over a single TIN.
     *
     * @param  tin               the TIN.
     * @param  sampleDimensions  the sample dimensions, or none for deriving them from the attributes.
     * @throws IllegalArgumentException if a sample dimension does not name a one-component attribute.
     */
    public PreparedTINCoverage(final TIN tin, final SampleDimension... sampleDimensions) {
        this(GeometryFactory.DEFAULT.createGeometryCollection(tin.getCoordinateReferenceSystem(), tin), sampleDimensions);
    }

    /**
     * Creates a coverage over the given TINs.
     *
     * @param  geometry          the TINs, at least one.
     * @param  sampleDimensions  the sample dimensions, or none for deriving them from the attributes.
     * @throws IllegalArgumentException if there is no TIN, or a sample dimension does not name a one-component attribute.
     */
    public PreparedTINCoverage(final GeometryCollection<? extends TIN> geometry, final SampleDimension... sampleDimensions) {
        ArgumentChecks.ensureNonNull("geometry", geometry);
        if (geometry.getNumGeometries() == 0) {
            throw new IllegalArgumentException("At least one TIN is required.");
        }
        this.geometry = geometry;
        if (sampleDimensions == null || sampleDimensions.length == 0) {
            this.sampleDimensions = deriveSampleDimensions(geometry.getGeometryN(0).getDataPointsType());
        } else {
            for (final TIN tin : geometry) {
                verifySampleDimensions(tin.getDataPointsType(), sampleDimensions);
            }
            this.sampleDimensions = List.of(sampleDimensions);
        }
    }

    /**
     * Returns one sample dimension per one-component attribute, sorted by name.
     */
    private static List<SampleDimension> deriveSampleDimensions(final DataPointsType type) {
        final Set<String> names = new TreeSet<>(type.getAttributeNames());
        names.remove(DataPointsType.ATT_POSITION);
        final List<SampleDimension> dimensions = new ArrayList<>(names.size());
        for (final String name : names) {
            final SampleSystem system = type.getAttributeSystem(name);
            if (system != null && system.getSize() == 1) {
                dimensions.add(new SampleDimension.Builder().setName(name).build());
            }
        }
        return List.copyOf(dimensions);
    }

    /**
     * Verifies that each sample dimension names a one-component attribute.
     */
    private static void verifySampleDimensions(final DataPointsType type, final SampleDimension[] sampleDimensions) {
        for (final SampleDimension dimension : sampleDimensions) {
            final String name = dimension.getName().toString();
            final SampleSystem system = type.getAttributeSystem(name);
            if (system == null) {
                throw new IllegalArgumentException("No attribute named \"" + name + "\" in the TIN.");
            }
            if (system.getSize() != 1) {
                throw new IllegalArgumentException("Attribute \"" + name + "\" has " + system.getSize()
                        + " components, but a sample dimension needs exactly one.");
            }
        }
    }

    /**
     * Creates a coverage over the TINs of all the given coverages.
     *
     * @param  coverages  the coverages to combine, at least one.
     * @return a coverage over all TINs, with the sample dimensions of the given coverages.
     * @throws IllegalArgumentException if the list is empty, or the coverages do not have
     *         equivalent CRS and equal sample dimensions.
     */
    public static PreparedTINCoverage combine(final List<? extends TINCoverage> coverages) {
        ArgumentChecks.ensureNonEmpty("coverages", coverages);
        final TINCoverage first = coverages.get(0);
        final CoordinateReferenceSystem crs = first.getGeometry().getCoordinateReferenceSystem();
        final List<SampleDimension> dimensions = first.getSampleDimensions();
        final List<TIN> tins = new ArrayList<>();
        for (final TINCoverage coverage : coverages) {
            if (!CRS.equivalent(crs, coverage.getGeometry().getCoordinateReferenceSystem())) {
                throw new IllegalArgumentException("All TIN coverages must have the same CRS.");
            }
            if (!dimensions.equals(coverage.getSampleDimensions())) {
                throw new IllegalArgumentException("All TIN coverages must have the same sample dimensions.");
            }
            for (final TIN tin : coverage.getGeometry()) {
                tins.add(tin);
            }
        }
        return new PreparedTINCoverage(GeometryFactory.DEFAULT.createGeometryCollection(crs, tins.toArray(TIN[]::new)),
                                       dimensions.toArray(SampleDimension[]::new));
    }

    @Override
    public GeometryCollection<? extends TIN> getGeometry() {
        return geometry;
    }

    @Override
    public List<SampleDimension> getSampleDimensions() {
        return sampleDimensions;
    }
}
