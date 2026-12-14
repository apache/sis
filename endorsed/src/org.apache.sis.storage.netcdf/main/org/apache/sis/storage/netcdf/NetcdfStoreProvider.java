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

import java.util.logging.Logger;
import java.io.IOException;
import java.nio.file.Path;
import ucar.nc2.NetcdfFile;
import ucar.nc2.NetcdfFiles;
import org.opengis.parameter.ParameterDescriptorGroup;
import org.apache.sis.storage.DataStore;
import org.apache.sis.storage.DataStoreProvider;
import org.apache.sis.storage.StorageConnector;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.CanNotProbeException;
import org.apache.sis.storage.GridCoverageResource;
import org.apache.sis.storage.FeatureSet;
import org.apache.sis.storage.Aggregate;
import org.apache.sis.storage.ProbeResult;
import org.apache.sis.storage.netcdf.classic.ChannelDecoder;
import org.apache.sis.storage.netcdf.ucar.AccessFileProvider;
import org.apache.sis.storage.base.StoreMetadata;
import org.apache.sis.storage.base.Capability;
import org.apache.sis.storage.base.URIDataStoreOption;
import org.apache.sis.io.stream.IOUtilities;
import org.apache.sis.system.Modules;
import org.apache.sis.util.logging.Logging;
import org.apache.sis.util.internal.shared.Constants;


/**
 * The provider of {@code NetcdfStore} instances. Given a {@link StorageConnector} input,
 * this class instantiates a {@link NetcdfStore} backed by the <abbr>UCAR</abbr> library.
 * For an alternative way to read netCDF files without dependency to external libraries,
 * see {@link org.apache.sis.storage.ndarray.DefaultArrayStoreProvider}.
 *
 * <p>The same {@code NetcdfStoreProvider} instance can be safely used by many threads without synchronization on
 * the part of the caller. However, the {@link NetcdfStore} instances created by this provider are not thread-safe.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @author  Quentin Bialota (Geomatys)
 * @version 1.8
 *
 * @see NetcdfStore
 *
 * @since SIS 0.3
 */
@StoreMetadata(formatName    = Constants.NETCDF,
               fileSuffixes  = "nc",
               capabilities  = Capability.READ,
               resourceTypes = {Aggregate.class, FeatureSet.class, GridCoverageResource.class},
               yieldPriority = true)
/*
 * Note: we set "low priority" to this provider because the UCAR library supports many file formats,
 * including GeoTIFF. We want the Apache SIS GeoTIFF data store to be tested before the UCAR library.
 * Even in the case of real netCDF files, the netCDF format is so generic that we sometimes need to
 * create specialized readers for specific data set, in which case we want the providers of those
 * specialized readers to be tested before this generic netCDF reader.
 */
public class NetcdfStoreProvider extends DataStoreProvider {
    /**
     * The logger to use for messages other than warnings specific to the file being read.
     * This is rarely used directly because {@code listeners.getLogger()} should be preferred.
     */
    private static final Logger LOGGER = Logger.getLogger(Modules.NETCDF);

    /**
     * The parameter descriptor to be returned by {@link #getOpenParameters()}.
     */
    private static final ParameterDescriptorGroup OPEN_DESCRIPTOR = URIDataStoreOption.createForLocationOnly(Constants.NETCDF);

    /**
     * Creates a new provider.
     */
    public NetcdfStoreProvider() {
    }

    /**
     * Returns a generic name for this data store provider, used mostly in warnings or error messages.
     *
     * @return a short name or abbreviation for the data format.
     */
    @Override
    public String getShortName() {
        return Constants.NETCDF;
    }

    /**
     * Returns a description of all parameters accepted by this provider for opening a netCDF file.
     *
     * @return description of available parameters for opening a netCDF file.
     *
     * @since SIS 0.8
     */
    @Override
    public ParameterDescriptorGroup getOpenParameters() {
        return OPEN_DESCRIPTOR;
    }

    /**
     * Returns {@code true} a file with the specified extension in its filename should be ignored.
     * The goal is to skip the files generated automatically by the UCAR netCDF library when opening a GRID file.
     * Those files have {@code "gbx9"} and {@code "ncx4"} extensions.
     *
     * @param  extension  the filename extension (without leading dot), or {@code null}.
     * @return whether to ignore the specified storage.
     */
    private static boolean ignoredExtension(final String extension) {
        return (extension != null) &&
               (extension.regionMatches(true, 0, "gbx", 0, 3) ||
                extension.regionMatches(true, 0, "ncx", 0, 3));
    }

    /**
     * Returns the <abbr>MIME</abbr> type if the given storage seems supported by {@code NetcdfStore}.
     * A {@linkplain ProbeResult#isSupported() supported} status does not guarantee that reading or writing will succeed,
     * only that there appears to be a reasonable chance of success based on a brief inspection of the file header.
     *
     * @param  connector  information about the storage (URL, stream, {@link ucar.nc2.NetcdfFile} instance, <i>etc</i>).
     * @return a {@linkplain ProbeResult#isSupported() supported} status with the MIME type
     *         if the given storage seems to be readable by {@code NetcdfStore} instances.
     * @throws DataStoreException if an I/O error occurred.
     */
    @Override
    public ProbeResult probeContent(final StorageConnector connector) throws DataStoreException {
        boolean isSupported = false;
        if (!ignoredExtension(IOUtilities.extension(connector.getStorage()))) {
            final String path = connector.getStorageAs(String.class);
            if (path != null) try {
                final Path previous = AccessFileProvider.opening(connector.getStorageAs(Path.class));
                try {
                    isSupported = NetcdfFiles.canOpen(path);
                } finally {
                    AccessFileProvider.restore(previous);
                }
            } catch (IOException e) {
                /*
                 * Happen if the String argument uses any protocol not recognized by the UCAR library,
                 * in which case UCAR tries to open it as a file even if it is not a file. For example
                 * we get this exception for "jar:file:/file.jar!/entry.nc".
                 */
                Logging.recoverableException(getLogger(), NetcdfStoreProvider.class, "probeContent", e);
            } catch (RuntimeException e) {
                throw new CanNotProbeException(this, connector, e);
            } else {
                // Check if the given input is itself an instance of the UCAR oject.
                isSupported = (connector.getStorage() instanceof NetcdfFile);
            }
        }
        return isSupported ? new ProbeResult(true, ChannelDecoder.MIME_TYPE, null) : ProbeResult.UNSUPPORTED_STORAGE;
    }

    /**
     * Returns a netCDF data store implementation associated with this provider.
     *
     * @param  connector  information about the storage (URL, stream, {@link ucar.nc2.NetcdfFile} instance, <i>etc</i>).
     * @return a data store implementation associated with this provider for the given storage.
     * @throws DataStoreException if an error occurred while creating the data store instance.
     */
    @Override
    public DataStore open(final StorageConnector connector) throws DataStoreException {
        return new NetcdfStore(this, connector);
    }

    /**
     * Returns the logger used by netCDF stores.
     */
    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
