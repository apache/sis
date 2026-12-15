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
import java.nio.ByteBuffer;
import java.util.logging.Logger;
import org.opengis.parameter.ParameterDescriptorGroup;
import org.apache.sis.setup.GeometryLibrary;
import org.apache.sis.io.stream.ChannelDataInput;
import org.apache.sis.storage.Aggregate;
import org.apache.sis.storage.DataStore;
import org.apache.sis.storage.StorageConnector;
import org.apache.sis.storage.DataStoreProvider;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.FeatureSet;
import org.apache.sis.storage.GridCoverageResource;
import org.apache.sis.storage.OptionKey;
import org.apache.sis.storage.ProbeResult;
import org.apache.sis.storage.base.Capability;
import org.apache.sis.storage.base.StoreMetadata;
import org.apache.sis.storage.base.URIDataStoreOption;
import org.apache.sis.storage.event.StoreListeners;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.netcdf.classic.ChannelDecoder;
import org.apache.sis.util.Version;


/**
 * Provider of multi-dimensional array store instances for a range of formats supported by default.
 * Given a {@link StorageConnector} input, this class tries to instantiate a {@code MultiDimensionalArrayStore}.
 * The data stores created by this provider use decoders that are build-in Apache <abbr>SIS</abbr>,
 * without requiring external dependencies. The formats currently recognized by this provider are:
 *
 * <ul>
 *   <li>netCDF 3 (classic), both the 32-bits and 64-bits variants.</li>
 * </ul>
 *
 * For using an external library such as <abbr>UCAR</abbr> netCDF library,
 * see {@link org.apache.sis.storage.netcdf.NetcdfStoreProvider} instead.
 *
 * <p>The same {@code DefaultArrayStoreProvider} instance can be safely used by many threads without
 * synchronization on the part of the caller. However, the {@link MultiDimensionalArrayStore} instances
 * created by this provider are not thread-safe.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
@StoreMetadata(formatName    = DefaultArrayStoreProvider.NAME,
               fileSuffixes  = "nc",
               capabilities  = Capability.READ,
               resourceTypes = {Aggregate.class, FeatureSet.class, GridCoverageResource.class})
public class DefaultArrayStoreProvider extends DataStoreProvider {
    /**
     * The format name for multi-dimensional array stores.
     */
    static final String NAME = "n-D array";

    /**
     * The parameter descriptor to be returned by {@link #getOpenParameters()}.
     */
    private static final ParameterDescriptorGroup OPEN_DESCRIPTOR = URIDataStoreOption.createForLocationOnly(NAME);

    /**
     * Creates a new provider.
     */
    public DefaultArrayStoreProvider() {
    }

    /**
     * Returns a generic name for this data store provider, used mostly in warnings or error messages.
     *
     * @return a short name or abbreviation for the data format.
     */
    @Override
    public String getShortName() {
        return NAME;
    }

    /**
     * Returns a description of all parameters accepted by this provider for opening a file.
     *
     * @return description of available parameters for opening a file.
     */
    @Override
    public ParameterDescriptorGroup getOpenParameters() {
        return OPEN_DESCRIPTOR;
    }

    /**
     * Returns the <abbr>MIME</abbr> type if the given storage seems supported by {@code MultiDimensionalArrayStore}.
     * A {@linkplain ProbeResult#isSupported() supported} status does not guarantee that reading or writing will succeed,
     * only that there appears to be a reasonable chance of success based on a brief inspection of the file header.
     *
     * @param  connector  information about the storage (<abbr>URL</abbr>, stream, <i>etc</i>).
     * @return a {@linkplain ProbeResult#isSupported() supported} status with the MIME type
     *         if the given storage seems to be readable by {@code MultiDimensionalArrayStore} instances.
     * @throws DataStoreException if an I/O error occurred.
     */
    @Override
    public ProbeResult probeContent(final StorageConnector connector) throws DataStoreException {
        int     version     = 0;
        boolean hasVersion  = false;
        boolean isSupported = false;
        ByteBuffer buffer = connector.getStorageAs(ByteBuffer.class);
        if (buffer != null) {
            if (buffer.remaining() < Integer.BYTES) {
                return ProbeResult.INSUFFICIENT_BYTES;
            }
            buffer = buffer.duplicate();                // Get a buffer with ByteOrder.BIG_ENDIAN.
            final int header = buffer.getInt();
            if ((header & 0xFFFFFF00) == ChannelDecoder.MAGIC_NUMBER) {
                hasVersion  = true;
                version     = header & 0xFF;
                isSupported = (version >= 1 && version <= ChannelDecoder.MAX_VERSION);
            }
        }
        if (hasVersion) {
            return new ProbeResult(isSupported, ChannelDecoder.MIME_TYPE, Version.valueOf(version));
        }
        return isSupported ? new ProbeResult(true, ChannelDecoder.MIME_TYPE, null) : ProbeResult.UNSUPPORTED_STORAGE;
    }

    /**
     * Returns a multi-dimensional array store implementation associated with this provider.
     *
     * @param  connector  information about the storage (<abbr>URL</abbr>, stream, <i>etc</i>).
     * @return a data store implementation associated with this provider for the given storage.
     * @throws DataStoreException if an error occurred while creating the data store instance.
     */
    @Override
    public DataStore open(final StorageConnector connector) throws DataStoreException {
        return new MultiDimensionalArrayStore(this, connector);
    }

    /**
     * Creates a decoder for the given input if that input is not already a decoder.
     * Caller first checks itself if {@link StorageConnector#getStorage()} returns a {@link Decoder}.
     * This method invokes {@link StorageConnector#closeAllExcept(Object)} after the decoder has been created.
     *
     * @param  connector  information about the input (file, input stream, <i>etc.</i>)
     * @param  listeners  where to send the warnings.
     * @return the decoder for the given input, or {@code null} if the input type is not recognized.
     * @throws IOException if an error occurred while opening the netCDF file.
     * @throws DataStoreException if a logical error (other than I/O) occurred.
     */
    static Decoder decoder(final StorageConnector connector, final StoreListeners listeners)
            throws IOException, DataStoreException
    {
        Decoder decoder = null;
        final GeometryLibrary geomlib = connector.getOption(OptionKey.GEOMETRY_LIBRARY);
        final ChannelDataInput input = connector.getStorageAs(ChannelDataInput.class);
        if (input != null) try {
            decoder = new ChannelDecoder(input, connector.getOption(OptionKey.ENCODING), geomlib, listeners);
            connector.closeAllExcept(input);
        } catch (ArithmeticException e) {
            throw new DataStoreException(e);
        }
        return decoder;
    }

    /**
     * Returns the logger used by multi-dimensional array stores.
     */
    @Override
    public Logger getLogger() {
        return Decoder.LOGGER;
    }
}
