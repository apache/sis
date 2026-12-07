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
package org.apache.sis.storage.netcdf;

import ucar.nc2.constants.CF;
import ucar.nc2.constants.CDM;
import ucar.nc2.constants.ACDD;
import ucar.nc2.constants._Coordinate;
import org.opengis.metadata.citation.Role;
import org.opengis.metadata.spatial.DimensionNameType;
import org.apache.sis.storage.ndarray.AttributeNames;
import org.apache.sis.storage.ndarray.base.Axis;
import org.apache.sis.storage.ndarray.base.DiscreteSampling;
import static org.apache.sis.storage.ndarray.base.CF.*;

// Test dependencies
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.test.TestCase;


/**
 * Verifies the {@link AttributeNames} and {@link org.apache.sis.storage.ndarray.base.CF} constant values.
 * While {@code AttributeNames} and {@code CF} are defined in the {@code org.apache.sis.storage.ndarray} module,
 * they are tested here in order to leverage the values defined by the <abbr>UCAR</abbr> netCDF library.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
@SuppressWarnings("exports")
public final class AttributeNamesTest extends TestCase {
    /**
     * Creates a new test case.
     */
    public AttributeNamesTest() {
    }

    /**
     * Verifies the values of the static {@link String} constants.
     */
    @Test
    public void verifyStaticStrings() {
        assertEquals(ACDD.title,                AttributeNames.TITLE);
        assertEquals(ACDD.summary,              AttributeNames.SUMMARY);
        assertEquals(ACDD.cdm_data_type,        AttributeNames.DATA_TYPE);
        assertEquals(ACDD.history,              AttributeNames.HISTORY);
        assertEquals(ACDD.comment,              AttributeNames.COMMENT);
        assertEquals(ACDD.date_created,         AttributeNames.DATE_CREATED);
        assertEquals(ACDD.date_modified,        AttributeNames.DATE_MODIFIED);
        assertEquals(ACDD.processing_level,     AttributeNames.PROCESSING_LEVEL);
        assertEquals(ACDD.acknowledgement,      AttributeNames.ACKNOWLEDGEMENT);
        assertEquals(ACDD.license,              AttributeNames.LICENSE);
        assertEquals(CF.SOURCE,                 AttributeNames.SOURCE);
        assertEquals(CF.REFERENCES,             AttributeNames.REFERENCES);
        assertEquals(CF.FLAG_MASKS,             AttributeNames.FLAG_MASKS);
        assertEquals(CF.FLAG_VALUES,            AttributeNames.FLAG_VALUES);
        assertEquals(CF.FLAG_MEANINGS,          AttributeNames.FLAG_MEANINGS);

        // No constants in the UCAR library at the time of writing this test.
        assertEquals("topic_category",          AttributeNames.TOPIC_CATEGORY);
        assertEquals("metadata_creation",       AttributeNames.METADATA_CREATION);
        assertEquals("date_metadata_modified",  AttributeNames.METADATA_MODIFIED);
        assertEquals("date_issued",             AttributeNames.DATE_ISSUED);
        assertEquals("product_version",         AttributeNames.PRODUCT_VERSION);
        assertEquals("project",                 AttributeNames.PROJECT);
        assertEquals("purpose",                 AttributeNames.PURPOSE);
        assertEquals("access_constraint",       AttributeNames.ACCESS_CONSTRAINT);
        assertEquals("geographic_identifier",   AttributeNames.GEOGRAPHIC_IDENTIFIER);
        assertEquals("geospatial_bounds",       AttributeNames.GEOSPATIAL_BOUNDS);
        assertEquals("flag_names",              AttributeNames.FLAG_NAMES);
        assertEquals("metadata_link",           AttributeNames.METADATA_LINK);
    }

    /**
     * Verifies the values of the {@link AttributeNames#Term} inner class.
     */
    @Test
    public void verifyTerms() {
        assertEquals(ACDD.id,                       AttributeNames.IDENTIFIER.TEXT);
        assertEquals(ACDD.naming_authority,         AttributeNames.IDENTIFIER.VOCABULARY);
        assertEquals(ACDD.standard_name_vocabulary, AttributeNames.STANDARD_NAME.VOCABULARY);
        assertEquals(ACDD.keywords,                 AttributeNames.KEYWORDS.TEXT);
        assertEquals(ACDD.keywords_vocabulary,      AttributeNames.KEYWORDS.VOCABULARY);
        assertEquals(CF.STANDARD_NAME,              AttributeNames.STANDARD_NAME.TEXT);

        // No constants in the UCAR library at the time of writing this test.
        assertEquals("program",                     AttributeNames.PROGRAM.TEXT);
        assertEquals("platform",                    AttributeNames.PLATFORM.TEXT);
        assertEquals("platform_vocabulary",         AttributeNames.PLATFORM.VOCABULARY);
        assertEquals("instrument",                  AttributeNames.INSTRUMENT.TEXT);
        assertEquals("instrument_vocabulary",       AttributeNames.INSTRUMENT.VOCABULARY);

        // No values defined by CF or ACDD conventions at the time of writing this test.
        assertNull(AttributeNames.PROGRAM.VOCABULARY);
    }

    /**
     * Verifies the values of the {@link AttributeNames#Responsible} inner class.
     */
    @Test
    public void verifyResponsibles() {
        assertEquals(ACDD.creator_name,             AttributeNames.CREATOR.NAME);
        assertEquals(ACDD.creator_url,              AttributeNames.CREATOR.URL);
        assertEquals(ACDD.creator_email,            AttributeNames.CREATOR.EMAIL);
        assertEquals(Role.ORIGINATOR,               AttributeNames.CREATOR.DEFAULT_ROLE);
        assertEquals(ACDD.publisher_name,           AttributeNames.PUBLISHER.NAME);
        assertEquals(ACDD.publisher_institution,    AttributeNames.PUBLISHER.INSTITUTION);
        assertEquals(ACDD.publisher_url,            AttributeNames.PUBLISHER.URL);
        assertEquals(ACDD.publisher_email,          AttributeNames.PUBLISHER.EMAIL);
        assertEquals(Role.PUBLISHER,                AttributeNames.PUBLISHER.DEFAULT_ROLE);

        // No constants in the UCAR library at the time of writing this test.
        assertEquals("creator_type",                AttributeNames.CREATOR.TYPE);
        assertEquals("creator_institution",         AttributeNames.CREATOR.INSTITUTION);
        assertEquals("contributor_name",            AttributeNames.CONTRIBUTOR.NAME);
        assertEquals("contributor_url",             AttributeNames.CONTRIBUTOR.URL);
        assertEquals("contributor_email",           AttributeNames.CONTRIBUTOR.EMAIL);
        assertEquals("contributor_role",            AttributeNames.CONTRIBUTOR.ROLE);
        assertEquals("publisher_type",              AttributeNames.PUBLISHER.TYPE);

        // No values defined by CF or ACDD conventions at the time of writing this test.
        assertNull(AttributeNames.CREATOR.ROLE);
        assertNull(AttributeNames.CONTRIBUTOR.TYPE);
        assertNull(AttributeNames.CONTRIBUTOR.INSTITUTION);
        assertNull(AttributeNames.CONTRIBUTOR.DEFAULT_ROLE);
        assertNull(AttributeNames.PUBLISHER.ROLE);
    }

    /**
     * Verifies the values of the {@link AttributeNames#Dimension} inner class.
     */
    @Test
    public void verifyDimensions() {
        assertEquals(ACDD.LAT_MIN,                  AttributeNames.LATITUDE.MINIMUM);
        assertEquals(ACDD.LAT_MAX,                  AttributeNames.LATITUDE.MAXIMUM);
        assertEquals(ACDD.LAT_RESOLUTION,           AttributeNames.LATITUDE.RESOLUTION);
        assertEquals(ACDD.LAT_UNITS,                AttributeNames.LATITUDE.UNITS);
        assertEquals(DimensionNameType.ROW,         AttributeNames.LATITUDE.DEFAULT_NAME_TYPE);
        assertEquals(ACDD.LON_MIN,                  AttributeNames.LONGITUDE.MINIMUM);
        assertEquals(ACDD.LON_MAX,                  AttributeNames.LONGITUDE.MAXIMUM);
        assertEquals(ACDD.LON_RESOLUTION,           AttributeNames.LONGITUDE.RESOLUTION);
        assertEquals(ACDD.LON_UNITS,                AttributeNames.LONGITUDE.UNITS);
        assertEquals(DimensionNameType.COLUMN,      AttributeNames.LONGITUDE.DEFAULT_NAME_TYPE);
        assertEquals(ACDD.VERT_MIN,                 AttributeNames.VERTICAL.MINIMUM);
        assertEquals(ACDD.VERT_MAX,                 AttributeNames.VERTICAL.MAXIMUM);
        assertEquals(ACDD.VERT_RESOLUTION,          AttributeNames.VERTICAL.RESOLUTION);
        assertEquals(ACDD.VERT_UNITS,               AttributeNames.VERTICAL.UNITS);
        assertEquals(ACDD.VERT_IS_POSITIVE,         AttributeNames.VERTICAL.POSITIVE);
        assertEquals(DimensionNameType.VERTICAL,    AttributeNames.VERTICAL.DEFAULT_NAME_TYPE);
        assertEquals(ACDD.TIME_START,               AttributeNames.TIME.MINIMUM);
        assertEquals(ACDD.TIME_END,                 AttributeNames.TIME.MAXIMUM);
        assertEquals(ACDD.TIME_DURATION,            AttributeNames.TIME.SPAN);
        assertEquals(ACDD.TIME_RESOLUTION,          AttributeNames.TIME.RESOLUTION);
        assertEquals(DimensionNameType.TIME,        AttributeNames.TIME.DEFAULT_NAME_TYPE);

        // No constants in the UCAR library at the time of writing this test.
        assertEquals("time_coverage_units",         AttributeNames.TIME.UNITS);

        // No values defined by CF or ACDD conventions at the time of writing this test.
        assertNull(AttributeNames.LATITUDE.SPAN);
        assertNull(AttributeNames.LATITUDE.POSITIVE);
        assertNull(AttributeNames.LONGITUDE.SPAN);
        assertNull(AttributeNames.LONGITUDE.POSITIVE);
        assertNull(AttributeNames.VERTICAL.SPAN);
        assertNull(AttributeNames.TIME.POSITIVE);
    }

    /**
     * Verifies the values of the attribute names defined in the
     * {@link org.apache.sis.storage.ndarray.base.CF} class.
     */
    @Test
    public void verifyCF() {
        assertEquals(CDM.CONVENTIONS,                 Conventions);
        assertEquals(CDM.DESCRIPTION,                 description);
        assertEquals(CDM.LONG_NAME,                   long_name);
        assertEquals(CF .LONG_NAME,                   long_name);    // Same value as CDM.LONG_NAME.
        assertEquals(CF .STANDARD_NAME,               standard_name);
        assertEquals(CF .FEATURE_TYPE,                featureType);
        assertEquals(CF .SAMPLE_DIMENSION,            sample_dimension);
        assertEquals(CF .CF_ROLE,                     cf_role);
        assertEquals(CDM.UNITS,                       units);
        assertEquals(CDM.SCALE_FACTOR,                scale_factor);
        assertEquals(CDM.ADD_OFFSET,                  add_offset);
        assertEquals(CDM.FILL_VALUE,                  _FillValue);
        assertEquals(CDM.MISSING_VALUE,               missing_value);
        assertEquals(CDM.VALID_RANGE,                 valid_range);
        assertEquals(CDM.UNSIGNED,                    _Unsigned);
        assertEquals(CF .BOUNDS,                      bounds);
        assertEquals(CF .COORDINATES,                 coordinates);
        assertEquals(CF .AXIS,                        axis);
        assertEquals(CF .POSITIVE,                    positive);
        assertEquals(CF .GRID_MAPPING,                grid_mapping);
        assertEquals(CF .GRID_MAPPING_NAME,           grid_mapping_name);
        assertEquals(CF .SEMI_MAJOR_AXIS,             semi_major_axis);
        assertEquals(CF .SEMI_MINOR_AXIS,             semi_minor_axis);
        assertEquals(CF .INVERSE_FLATTENING,          inverse_flattening);
        assertEquals(CF .LONGITUDE_OF_PRIME_MERIDIAN, longitude_of_prime_meridian);
        assertEquals(ACDD.id,                         id);
        assertEquals(ACDD.standard_name_vocabulary,   standard_name_vocabulary);
        assertEquals(ACDD.coverage_content_type,      coverage_content_type);
        assertEquals(_Coordinate.AxisType,            _CoordinateAxisType);
        assertEquals(_Coordinate.AliasForDimension,   _CoordinateAliasForDimension);
    }

    /**
     * Verifies some constants that are attribute values instead of attribute names.
     */
    @Test
    public void verifyAttributeValues() {
        assertEquals(CF.POSITIVE_DOWN, Axis.POSITIVE_DOWN);
        assertEquals(CF.TRAJECTORY_ID, DiscreteSampling.TRAJECTORY_ID);
    }
}
