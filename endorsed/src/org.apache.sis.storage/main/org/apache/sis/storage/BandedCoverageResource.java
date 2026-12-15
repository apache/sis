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
package org.apache.sis.storage;

import java.util.List;
import java.util.Objects;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.apache.sis.coverage.Domain;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.coverage.BandedCoverage;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.referencing.gazetteer.ReferenceSystemUsingIdentifiers;


/**
 * Access to data values in a <var>n</var>-dimensional coverage, not necessarily gridded.
 * A coverage is a kind of function with the following properties:
 *
 * <ul class="verbose">
 *   <li>The function input is a position valid in the coverage {@linkplain #getDomain() domain}.
 *       The domain often uses a {@linkplain CoordinateReferenceSystem coordinate reference system}, but not necessarily.
 *       The data can also be {@linkplain ReferenceSystemUsingIdentifiers referenced using identifiers}.</li>
 *   <li>The function output is a record of values in the coverage <i>range</i>.
 *       In the particular case of {@code BandedCoverageResource}, it is assumed that all outputs can be provided
 *       in an array of some primitive type (this is not generally the case of more generic {@code Coverage}).
 *       The range is described by a list of {@linkplain #getSampleDimensions() sample dimensions}.</li>
 * </ul>
 *
 * A coverage resource may be a member of {@link Aggregate} if a single file can provide many coverages.
 * In the common case where the coverage domain is gridded, such as in a raster, this resource should be
 * a {@link GridCoverageResource}.
 *
 * @author  Johann Sorel (Geomatys)
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
public interface BandedCoverageResource extends DataSet {
    /**
     * Returns the valid extent and resolution of the coverage data, together with its reference system.
     * A domain contains the following information:
     *
     * <ul class="verbose">
     *   <li>The minimum and maximum "real world" coordinates (the <dfn>envelope</dfn>).
     *       Those coordinates are typically, but not necessarily, latitudes and longitudes
     *       or projected coordinates, together with altitudes and dates.</li>
     *   <li>A description of how data are located.
     *       This is often a {@linkplain CoordinateReferenceSystem coordinate reference system},
     *       but may also be {@linkplain ReferenceSystemUsingIdentifiers using identifiers}.</li>
     *   <li>An <em>estimation</em> of coverage resolution in horizontal, vertical and temporal dimensions.</li>
     * </ul>
     *
     * The domain returned by this method <em>should</em> be equal to the domain returned by
     * <code>{@linkplain #read read}(null).{@linkplain BandedCoverage#getDomain() getDomain()}</code>.
     * However, the domain returned by this method is allowed to be only approximate if computing accurate information would be
     * prohibitively expensive, or if the domain depends on the exact argument value given to the {@code read(…)} method.
     *
     * @return valid extent and resolution of the coverage data.
     * @throws DataStoreException if an error occurred while reading definitions from the underlying data store.
     *
     * @see BandedCoverage#getDomain()
     */
    Domain getDomain() throws DataStoreException;

    /**
     * Returns the ranges of sample values together with the conversion from samples to real values.
     * Sample dimensions contain the following information:
     *
     * <ul class="verbose">
     *   <li>The range of valid <dfn>sample values</dfn>, typically but not necessarily as positive integers.</li>
     *   <li>A <dfn>transfer function</dfn> for converting sample values to real values, for example measurements
     *       of a geophysics phenomenon. The transfer function is typically defined by a scale factor and an offset,
     *       but is not restricted to such linear equations.</li>
     *   <li>The units of measurement of "real world" values after their conversions from sample values.</li>
     *   <li>The sample values reserved for missing values.</li>
     * </ul>
     *
     * The returned list should never be empty. If the coverage rendering is used only for visualization purposes
     * (<i>i.e.</i> the coverage data are not the measurements of a phenomenon or the results of a classifications),
     * then the list size should be equal to the {@linkplain java.awt.image.SampleModel#getNumBands() number of bands}
     * in the rendered image and the sample dimension names should be, for example, "Red", "Green" and "Blue".
     * Those sample dimensions do not need to contain any {@linkplain SampleDimension#getCategories() category}.
     *
     * <p>The list returned by this method <em>should</em> be equal to the list returned by
     * <code>{@linkplain #read(Domain, int...) read}(null).{@linkplain BandedCoverage#getSampleDimensions() getSampleDimensions()}</code>.
     * However, the sample dimensions returned by this method is allowed to be only approximate if computing accurate information
     * would be prohibitively expensive, or if the sample dimensions depend on the {@code domain} argument (area of interest)
     * given to the {@code read(…)} method. At least, the number of sample dimensions should match.</p>
     *
     * @return ranges of sample values together with their mapping to "real values".
     * @throws DataStoreException if an error occurred while reading definitions from the underlying data store.
     *
     * @see BandedCoverage#getSampleDimensions()
     */
    List<SampleDimension> getSampleDimensions() throws DataStoreException;

    /**
     * Requests a subset of the coverage.
     * See {@link GridCoverageResource#subset(Query)} for queries in a grid coverage such as a raster.
     *
     * <p>The default implementation throws {@link UnsupportedQueryException}.</p>
     *
     * @param  query  filtering to apply on the domain and range at reading time.
     * @return resulting coverage resource (never {@code null}).
     * @throws UnsupportedQueryException if this {@code BandedCoverageResource} can not execute the given query.
     *         This includes query validation errors.
     * @throws DataStoreException if another error occurred while processing the query.
     */
    default BandedCoverageResource subset(final Query query) throws UnsupportedQueryException, DataStoreException {
        Objects.requireNonNull(query);
        throw new UnsupportedQueryException();
    }

    /**
     * Loads a subset of the coverage represented by this resource. If a non-null domain is specified,
     * then this method will try to return a coverage matching the given domain on a best-effort basis.
     * The coverage actually returned may have a different resolution, cover a different area in a different
     * reference system, <i>etc</i>. The general contract is that the returned coverage should not contain
     * less data than a coverage matching exactly the given domain, except the areas outside the resource domain.
     *
     * <p>The returned coverage shall contain the exact set of sample dimensions specified by the {@code range} argument,
     * in the specified order (the "best-effort basis" flexibility applies only to the domain, not to the range).
     * All {@code range} values shall be between 0 inclusive and <code>{@linkplain #getSampleDimensions()}.size()</code>
     * exclusive, without duplicated values.</p>
     *
     * <p>While this method name suggests an immediate reading, some implementations may defer the actual reading
     * at a later stage.</p>
     *
     * @param  domain  desired extent and resolution, or {@code null} for reading the whole domain.
     * @param  range   0-based indices of sample dimensions to read, or {@code null} or an empty sequence for reading them all.
     * @return the coverage for the specified domain and range.
     * @throws DataStoreException if an error occurred while reading the coverage data.
     */
    BandedCoverage read(Domain domain, int... range) throws DataStoreException;
}
