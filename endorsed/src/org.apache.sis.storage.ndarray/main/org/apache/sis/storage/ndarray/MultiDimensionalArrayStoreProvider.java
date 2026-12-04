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
import java.util.logging.Logger;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;
import org.apache.sis.setup.GeometryLibrary;
import org.apache.sis.io.stream.ChannelDataInput;
import org.apache.sis.storage.StorageConnector;
import org.apache.sis.storage.DataStoreProvider;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.OptionKey;
import org.apache.sis.storage.event.StoreListeners;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.netcdf.classic.ChannelDecoder;
import org.apache.sis.util.logging.Logging;


/**
 * Base class of providers of {@code MultiDimensionalArrayStore} instances.
 * Given a {@link StorageConnector} input, this class tries to instantiate
 * a {@code MultiDimensionalArrayStore} using the format-specific decoder.
 *
 * <p>The same {@code MultiDimensionalArrayStoreProvider} instance can be safely used by many threads
 * without synchronization on the part of the caller. However, the {@link MultiDimensionalArrayStore}
 * instances created by this factory are not thread-safe.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 *
 * @see MultiDimensionalArrayStore
 */
abstract class MultiDimensionalArrayStoreProvider extends DataStoreProvider {
    /**
     * Creates a new provider.
     */
    protected MultiDimensionalArrayStoreProvider() {
    }

    /**
     * Creates a decoder for the given input. This method invokes
     * {@link StorageConnector#closeAllExcept(Object)} after the decoder has been created.
     *
     * @param  listeners  where to send the warnings.
     * @param  connector  information about the input (file, input stream, <i>etc.</i>)
     * @return the decoder for the given input, or {@code null} if the input type is not recognized.
     * @throws IOException if an error occurred while opening the netCDF file.
     * @throws DataStoreException if a logical error (other than I/O) occurred.
     */
    static Decoder decoder(final StoreListeners listeners, final StorageConnector connector)
            throws IOException, DataStoreException
    {
        Decoder decoder = null;
        final GeometryLibrary geomlib = connector.getOption(OptionKey.GEOMETRY_LIBRARY);
        final ChannelDataInput input = connector.getStorageAs(ChannelDataInput.class);
        if (input != null) try {
            decoder = new ChannelDecoder(input, connector.getOption(OptionKey.ENCODING), geomlib, listeners);
            connector.closeAllExcept(input);
        } catch (DataStoreException | ArithmeticException ignore) {
            /*
             * Try to delegate to the UCAR library if available. Use reflection instead of service
             * loader (SPI) because the UCAR library has many dependencies and some may be missing.
             */
            try {
                final Method method = Class.forName("org.apache.sis.storage.netcdf.NetcdfStoreProvider")
                        .getDeclaredMethod("decoder", StoreListeners.class, StorageConnector.class);
                method.setAccessible(true);
                decoder = (Decoder) method.invoke(null, listeners, connector);
            } catch (ClassNotFoundException | NoClassDefFoundError e) {
                Logging.ignorableException(Decoder.LOGGER, MultiDimensionalArrayStoreProvider.class, "decoder", e);
            } catch (InvocationTargetException e) {
                final Throwable cause = e.getTargetException();
                cause.addSuppressed(ignore);
                if (cause instanceof IOException) {
                    throw (IOException) cause;
                }
                if (cause instanceof DataStoreException) {
                    throw (DataStoreException) cause;
                }
                throw new DataStoreException(cause);
            } catch (ReflectiveOperationException e) {
                throw new DataStoreException(e);
            }
        }
        return decoder;
    }

    /**
     * Returns the logger used by multi-dimensional array store stores.
     */
    @Override
    public Logger getLogger() {
        return Decoder.LOGGER;
    }
}
