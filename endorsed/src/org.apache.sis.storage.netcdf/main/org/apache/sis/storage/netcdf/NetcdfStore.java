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
import ucar.nc2.NetcdfFile;
import org.apache.sis.util.Workaround;
import org.apache.sis.io.stream.IOUtilities;
import org.apache.sis.setup.GeometryLibrary;
import org.apache.sis.storage.DataStoreProvider;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.OptionKey;
import org.apache.sis.storage.StorageConnector;
import org.apache.sis.storage.event.StoreListeners;
import org.apache.sis.storage.ndarray.MultiDimensionalArrayStore;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.netcdf.ucar.DecoderWrapper;


/**
 * A data store backed by the <abbr>UCAR</abbr> netCDF library.
 * This class bypasses the Apache <abbr>SIS</abbr> build-in support of netCDF format.
 * Instead, it unconditionally wraps a {@link NetcdfFile} object of the <abbr>UCAR</abbr> library.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 *
 * @see NetcdfStoreProvider
 *
 * @since SIS 0.3
 */
public class NetcdfStore extends MultiDimensionalArrayStore {
    /**
     * Creates a new netCDF store from the given file, <abbr>URL</abbr>, stream or {@link NetcdfFile} object.
     * This constructor invokes {@link StorageConnector#closeAllExcept(Object)}, keeping open only the needed resource.
     *
     * @param  provider   the factory that created this {@code DataStore} instance, or {@code null} if unspecified.
     * @param  connector  information about the storage (URL, stream, {@link NetcdfFile} instance, <i>etc</i>).
     * @throws DataStoreException if an error occurred while opening the netCDF file.
     *
     * @since SIS 1.5
     */
    public NetcdfStore(final DataStoreProvider provider, final StorageConnector connector) throws DataStoreException {
        super(provider, addFactory(connector));
        if (getClass() == NetcdfStore.class) {
            listeners.useReadOnlyEvents();
        }
    }

    /**
     * Workaround while waiting for JEP 513: Flexible Constructor Bodies.
     */
    @Workaround(library="JDK", version="11", fixed="25")
    private static StorageConnector addFactory(final StorageConnector connector) {
        connector.setOption(Decoder.Factory.KEY, NetcdfStore::decoder);
        return connector;
    }

    /**
     * Creates a decoder for the given input.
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
        final Object storage = connector.getStorage();
        if (IOUtilities.isKindOfPath(storage) || storage instanceof NetcdfFile) {
            final GeometryLibrary geomlib = connector.getOption(OptionKey.GEOMETRY_LIBRARY);
            final var decoder = new DecoderWrapper(storage, geomlib, listeners);
            connector.closeAllExcept(storage);
            decoder.applyOtherConventions();
            return decoder;
        }
        return null;
    }
}
