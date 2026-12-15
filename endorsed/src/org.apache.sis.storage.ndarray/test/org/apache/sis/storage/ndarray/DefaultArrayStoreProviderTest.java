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
package org.apache.sis.storage.ndarray;

import java.io.IOException;
import org.apache.sis.storage.ProbeResult;
import org.apache.sis.storage.StorageConnector;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.event.StoreListeners;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.netcdf.classic.ChannelDecoder;
import org.apache.sis.util.Version;

// Test dependencies
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.storage.DataStoreMock;
import org.apache.sis.storage.ndarray.base.TestCase;
import org.apache.sis.storage.netcdf.classic.ChannelDecoderTest;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.test.dataset.TestData;


/**
 * Tests {@link DefaultArrayStoreProvider}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
@SuppressWarnings("exports")
public final class DefaultArrayStoreProviderTest extends TestCase {
    /**
     * Creates a new test case.
     */
    public DefaultArrayStoreProviderTest() {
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
        return ChannelDecoderTest.createChannelDecoder(file);
    }

    /**
     * Tests {@link DefaultArrayStoreProvider#probeContent(StorageConnector)}
     * for an input stream which shall be recognized as a classic netCDF file.
     *
     * @throws DataStoreException if a logical error occurred.
     */
    @Test
    public void testProbeContentFromStream() throws DataStoreException {
        final var c = new StorageConnector(TestData.NETCDF_2D_GEOGRAPHIC.location());
        final var provider = new DefaultArrayStoreProvider();
        final ProbeResult probe = provider.probeContent(c);
        assertTrue  (probe.isSupported());
        assertEquals(ChannelDecoder.MIME_TYPE, probe.getMimeType());
        assertEquals(new Version("1"), probe.getVersion());
        c.closeAllExcept(null);
    }

    /**
     * Tests {@link DefaultArrayStoreProvider#decoder(StorageConnector, StoreListeners)} for an input stream which
     * shall be recognized as a classic netCDF file. The provider shall instantiate a {@link ChannelDecoder}.
     *
     * @throws IOException if an error occurred while opening the netCDF file.
     * @throws DataStoreException if a logical error occurred.
     */
    @Test
    public void testDecoderFromStream() throws IOException, DataStoreException {
        final var c = new StorageConnector(TestData.NETCDF_2D_GEOGRAPHIC.open());
        final Decoder decoder = DefaultArrayStoreProvider.decoder(c, createListeners());
        assertInstanceOf(ChannelDecoder.class, decoder);
        decoder.close(new DataStoreMock("lock"));
    }
}
