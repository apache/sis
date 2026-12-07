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

import java.io.IOException;
import org.opengis.metadata.Metadata;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.ndarray.MetadataReaderTest;

// Test dependencies
import org.apache.sis.storage.netcdf.ucar.DecoderWrapperTest;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.test.dataset.ContentVerifier;
import org.opengis.test.dataset.TestData;


/**
 * Tests the mapping of metadata which partially uses <abbr>UCAR</abbr> methods.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
@SuppressWarnings("exports")
public final class MetadataMapperTest extends MetadataReaderTest {
    /**
     * Creates a new test case.
     */
    public MetadataMapperTest() {
    }

    /**
     * Creates a new decoder for the specified dataset.
     *
     * @param  file  identification of the dataset used for the test.
     * @return the decoder for the specified dataset.
     * @throws IOException if an I/O error occurred while opening the file.
     * @throws DataStoreException if a logical error occurred.
     */
    @Override
    protected Decoder createDecoder(final TestData file) throws IOException, DataStoreException {
        return DecoderWrapperTest.createDecoderWrapper(file);
    }

    /**
     * Creates the content verifier for the given metadata.
     *
     * @param  actual  the metadata which have been read.
     * @return configured verifier.
     */
    @Override
    protected ContentVerifier verifier(final Metadata actual) {
        final ContentVerifier verifier = compareToExpected(actual, true);
        verifier.addExpectedValue("identificationInfo[0].resourceFormat[0].formatSpecificationCitation.alternateTitle[1]", "NetCDF-3/CDM");
        return verifier;
    }
}
