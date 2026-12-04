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
package org.apache.sis.storage.netcdf.ucar;

import java.io.IOException;
import org.apache.sis.util.Workaround;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.ndarray.base.Variable;

// Test dependencies
import org.apache.sis.storage.ndarray.base.VariableTestCase;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.test.dataset.TestData;


/**
 * Tests the {@link VariableWrapper} implementation.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class VariableWrapperTest extends VariableTestCase {
    /**
     * Creates a new test.
     */
    public VariableWrapperTest() {
    }

    /**
     * Creates a new decoder for the specified dataset.
     *
     * @return the decoder for the specified dataset.
     * @throws IOException if an I/O error occurred while opening the file.
     * @throws DataStoreException if a logical error occurred.
     */
    @Override
    protected Decoder createDecoder(final TestData file) throws IOException, DataStoreException {
        return DecoderWrapperTest.createDecoderWrapper(file);
    }

    /**
     * Gets the variable from the given decoder, reordering them for the wrapper for UCAR library.
     * We perform this reordering because UCAR library does not always return the variables in the order they
     * are declared. In the case of the {@link TestData#NETCDF_4D_PROJECTED} file, the CIP variable is expected
     * last but UCAR library puts it second.
     *
     * @param  decoder  the decoder from which to get the variables.
     * @return variables in expected order.
     */
    @Override
    @Workaround(library = "UCAR", version = "4.6.11")
    protected Variable[] getVariablesCIP(final Decoder decoder) {
        final Variable[] variables = decoder.getVariables().clone();
        final Variable cip = variables[1];
        final int last = variables.length - 1;
        System.arraycopy(variables, 2, variables, 1, last - 1);
        variables[last] = cip;
        return variables;
    }
}
