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
package org.apache.sis.storage.ndarray.base;

import org.apache.sis.referencing.datum.BursaWolfParameters;


/**
 * Names of attributes defined by the <abbr>CF</abbr> or other conventions.
 * Contrarily to Java usages, the constants are declared with the exact same
 * names as their values, with the same case. This is a way to remind us about
 * whether converting to lower-cases is sufficient for case-insensitive search.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class CF {
    /**
     * The {@value} global attribute name for the list of conventions followed by the dataset.
     */
    public static final String Conventions = "Conventions";

    /**
     * The {@value} global attribute name from <abbr>ACDD</abbr> for an identifier of the dataset.
     */
    public static final String id = "id";

    /**
     * The {@value} attribute name for a description of the variable content.
     */
    public static final String description = "description";

    /**
     * The {@value} attribute name for a long descriptive name of the variable.
     */
    public static final String long_name = "long_name";

    /**
     * The {@value} attribute name for the standard name of the variable, taken from the CF standard name table.
     */
    public static final String standard_name = "standard_name";

    /**
     * The {@value} attribute name from <abbr>ACDD</abbr> for the vocabulary of standard names.
     */
    public static final String standard_name_vocabulary = "standard_name_vocabulary";

    /**
     * The {@value} attribute name from <abbr>ACDD</abbr> for the type of content of a variable.
     */
    public static final String coverage_content_type = "coverage_content_type";

    /**
     * The {@value} global attribute name for the type of discrete sampling geometry.
     */
    public static final String featureType = "featureType";

    /**
     * The {@value} attribute name for the sample dimension of a contiguous ragged array.
     */
    public static final String sample_dimension = "sample_dimension";

    /**
     * The {@value} attribute name for the role of a variable in a discrete sampling geometry.
     */
    public static final String cf_role = "cf_role";

    /**
     * The {@value} attribute name for the units of measurement of the variable values.
     */
    public static final String units = "units";

    /**
     * The {@value} attribute name for the factor by which to multiply the stored values.
     */
    public static final String scale_factor = "scale_factor";

    /**
     * The {@value} attribute name for the offset to add to the stored values after the scale factor.
     */
    public static final String add_offset = "add_offset";

    /**
     * The {@value} attribute name for the value used for missing or undefined data.
     */
    public static final String _FillValue = "_FillValue";

    /**
     * The {@value} attribute name for the value(s) used for indicating missing data.
     */
    public static final String missing_value = "missing_value";

    /**
     * The {@value} attribute name for the minimum and maximum valid values.
     */
    public static final String valid_range = "valid_range";

    /**
     * The {@value} attribute name for telling whether integer values are unsigned.
     */
    public static final String _Unsigned = "_Unsigned";

    /**
     * The {@value} attribute name for identifying the type of a coordinate axis (X, Y, Z or T).
     */
    public static final String axis = "axis";

    /**
     * The {@value} attribute name from <abbr>CDM</abbr> for the type of a coordinate axis.
     */
    public static final String _CoordinateAxisType = "_CoordinateAxisType";

    /**
     * The {@value} attribute name from <abbr>CDM</abbr> for the dimension of which a variable is a coordinate axis.
     */
    public static final String _CoordinateAliasForDimension = "_CoordinateAliasForDimension";

    /**
     * The {@value} attribute name for the variable containing the cell boundaries of a coordinate variable.
     */
    public static final String bounds = "bounds";

    /**
     * The {@value} attribute name for the list of auxiliary coordinate variables of a data variable.
     */
    public static final String coordinates = "coordinates";

    /**
     * The {@value} attribute name for the direction of increasing values of a vertical axis.
     */
    public static final String positive = "positive";

    /**
     * The {@value} attribute name for the variable which defines the grid mapping of a data variable.
     */
    public static final String grid_mapping = "grid_mapping";

    /**
     * The {@value} attribute name for the name of the map projection in a grid mapping variable.
     */
    public static final String grid_mapping_name = "grid_mapping_name";

    /**
     * The {@value} attribute name, not yet part of CF-convention.
     */
    public static final String conversion_name = "conversion_name";

    /**
     * The {@value} attribute name for the semi-major axis length of the ellipsoid.
     */
    public static final String semi_major_axis = "semi_major_axis";

    /**
     * The {@value} attribute name for the semi-minor axis length of the ellipsoid.
     */
    public static final String semi_minor_axis = "semi_minor_axis";

    /**
     * The {@value} attribute name for the inverse flattening of the ellipsoid.
     */
    public static final String inverse_flattening = "inverse_flattening";

    /**
     * The {@value} attribute name from CF-convention.
     * Associated value should be an instance of {@link Number}.
     */
    public static final String longitude_of_prime_meridian = "longitude_of_prime_meridian";

    /**
     * The {@value} attribute name from <abbr>CF</abbr>-convention.
     * Associated value should be an instance of {@link String}.
     */
    public static final String reference_ellipsoid_name = "reference_ellipsoid_name",
                               prime_meridian_name      = "prime_meridian_name",
                               horizontal_datum_name    = "horizontal_datum_name",
                               geographic_crs_name      = "geographic_crs_name",
                               projected_crs_name       = "projected_crs_name";

    /**
     * The {@value} attribute name from CF-convention.
     * Associated value shall be an instance of {@link BursaWolfParameters}.
     */
    public static final String towgs84 = "towgs84";

    /**
     * Do not allow instantiation of this class.
     */
    private CF() {
    }
}
