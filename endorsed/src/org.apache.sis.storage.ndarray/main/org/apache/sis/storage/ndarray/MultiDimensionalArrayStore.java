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

import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.net.URI;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.opengis.util.NameSpace;
import org.opengis.util.NameFactory;
import org.opengis.util.GenericName;
import org.opengis.metadata.Metadata;
import org.opengis.parameter.ParameterValueGroup;
import org.apache.sis.storage.OptionKey;
import org.apache.sis.storage.DataStore;
import org.apache.sis.storage.DataStoreProvider;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.DataStoreClosedException;
import org.apache.sis.storage.UnsupportedStorageException;
import org.apache.sis.storage.StorageConnector;
import org.apache.sis.storage.Aggregate;
import org.apache.sis.storage.Resource;
import org.apache.sis.storage.event.StoreEvent;
import org.apache.sis.storage.event.StoreListener;
import org.apache.sis.storage.event.WarningEvent;
import org.apache.sis.storage.base.URIDataStoreOption;
import org.apache.sis.storage.ndarray.base.CF;
import org.apache.sis.storage.ndarray.base.Decoder;
import org.apache.sis.storage.ndarray.base.RasterResource;
import org.apache.sis.util.Version;
import org.apache.sis.util.CharSequences;
import org.apache.sis.util.collection.Containers;
import org.apache.sis.util.collection.TreeTable;
import org.apache.sis.util.collection.TableColumn;
import org.apache.sis.util.collection.DefaultTreeTable;
import org.apache.sis.util.internal.shared.Strings;


/**
 * Data stores for multi-dimensional arrays such as netCDF, <abbr>HDF5</abbr> or Zarr formats.
 * This class supports storage formats that are self-describing containers of named and chunked
 * <var>N</var>-dimensional arrays, organized in groups, with dimensions and attributes attached.
 * Attributes are interpreted according the Climate and Forecast (<abbr>CF</abbr>) metadata conventions by default.
 * The formats currently recognized by this class are:
 *
 * <ul>
 *   <li>netCDF 3 (classic), both the 32-bits and 64-bits variants.</li>
 *   <li>Formats or protocols supported by the <abbr>UCAR</abbr> netCDF library
 *       if the subclass is {@link org.apache.sis.storage.netcdf.NetcdfStore}.</li>
 * </ul>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
public class MultiDimensionalArrayStore extends DataStore implements Aggregate {
    /**
     * The object to use for decoding the data file content. There are different implementations,
     * depending on the format (netCDF, HDF5, Zarr…) and whether we are using the embedded <abbr>SIS</abbr> decoder
     * or a wrapper around the <abbr>UCAR</abbr> library. This is set to {@code null} when the data store is closed.
     *
     * @see #decoder()
     */
    private Decoder decoder;

    /**
     * The {@value DataStoreProvider#LOCATION} parameter value, or {@code null} if none.
     * This is used for information purpose only, not for actual reading operations.
     *
     * @see #getOpenParameters()
     */
    protected final URI location;

    /**
     * The object returned by {@link #getMetadata()}, created when first needed and cached.
     */
    private Metadata metadata;

    /**
     * The data (raster or features) found in the file. This list is created when first needed.
     *
     * @see #components()
     */
    private List<Resource> components;

    /**
     * Creates a new data store from the given file, <abbr>URL</abbr> or stream.
     * This constructor invokes {@link StorageConnector#closeAllExcept(Object)},
     * keeping open only the needed resource.
     *
     * @param  provider   the factory that created this {@code DataStore} instance, or {@code null} if unspecified.
     * @param  connector  information about the storage (<abbr>URL</abbr>, stream, <i>etc</i>).
     * @throws DataStoreException if an error occurred while opening the data file.
     */
    @SuppressWarnings("this-escape")
    protected MultiDimensionalArrayStore(final DataStoreProvider provider, final StorageConnector connector) throws DataStoreException {
        super(provider, connector);
        location = connector.getStorageAs(URI.class);
        final Path path = connector.getStorageAs(Path.class);
        final Object storage = connector.getStorage();
        if (storage instanceof Decoder) {
            decoder = (Decoder) storage;
            connector.closeAllExcept(storage);
        } else try {
            final Decoder.Factory factory = connector.getOption(Decoder.Factory.KEY);
            if (factory != null) {
                decoder = factory.create(connector, listeners);
            } else {
                decoder = DefaultArrayStoreProvider.decoder(connector, listeners);
            }
        } catch (IOException | ArithmeticException e) {
            throw new DataStoreException(e);
        }
        if (decoder == null) {
            throw new UnsupportedStorageException(super.getLocale(), getFormatName(),
                        storage, connector.getOption(OptionKey.OPEN_OPTIONS));
        }
        decoder.location = path;
        String id = Strings.trimOrNull(decoder.stringValue(CF.id));
        if (id == null) {
            id = decoder.getFilename();
        }
        if (id != null) {
            final NameFactory f = decoder.nameFactory;
            decoder.namespace = f.createNameSpace(f.createLocalName(null, id), null);
        }
    }

    /**
     * Returns the parameters used to open this data store.
     * If non-null, the parameters are described by {@link DataStoreProvider#getOpenParameters()}
     * and contains at least a parameter named {@value DataStoreProvider#LOCATION} with an {@link URI} value.
     * This method may return an empty value if the storage input cannot be described by an <abbr>URI</abbr>
     * (for example, a data store reading directly from a {@link java.nio.channels.ReadableByteChannel}).
     *
     * @return parameters used for opening this data store.
     */
    @Override
    public Optional<ParameterValueGroup> getOpenParameters() {
        return Optional.ofNullable(URIDataStoreOption.createWithLocationOnly(provider, location));
    }

    /**
     * Returns the version number of the Climate and Forecast (<abbr>CF</abbr>) conventions used in the data file.
     * The use of <abbr>CF</abbr> convention is mandated by the <abbr>OGC</abbr> 11-165r2 standard for netCDF files
     * (<cite>CF-netCDF3 Data Model Extension standard</cite>).
     *
     * @return CF-convention version, or {@code null} if no information about CF convention has been found.
     * @throws DataStoreException if an error occurred while reading the data.
     */
    public synchronized Version getConventionVersion() throws DataStoreException {
        for (final CharSequence value : CharSequences.split(decoder().stringValue(CF.Conventions), ',')) {
            if (CharSequences.regionMatches(value, 0, "CF-", true)) {
                return new Version(value.subSequence(3, value.length()).toString());
            }
        }
        return null;
    }

    /**
     * Returns an identifier constructed from global attributes or the filename of the data file.
     *
     * @return the identifier fetched from global attributes or the filename. May be absent.
     * @throws DataStoreException if an error occurred while fetching the identifier.
     */
    @Override
    public Optional<GenericName> getIdentifier() throws DataStoreException {
        final NameSpace namespace = decoder().namespace;
        return (namespace != null) ? Optional.of(namespace.name()) : Optional.empty();
    }

    /**
     * Returns information about the dataset as a whole. The returned metadata object can contain information
     * such as the spatiotemporal extent of the dataset, contact information about the creator or distributor,
     * data quality, usage constraints and more.
     *
     * @return information about the dataset.
     * @throws DataStoreException if an error occurred while reading the data.
     */
    @Override
    public synchronized Metadata getMetadata() throws DataStoreException {
        if (metadata == null) try {
            final var reader = new MetadataReader(decoder());
            metadata = reader.read();
        } catch (IOException | ArithmeticException e) {
            throw new DataStoreException(e);
        }
        return metadata;
    }

    /**
     * Returns netCDF attributes. The meaning of those attributes may vary depending on data provider.
     * The {@linkplain #getMetadata() standard metadata} should be preferred since they allow abstraction of
     * data format details, but those native metadata are sometimes useful when an information is not provided
     * by the standard metadata.
     *
     * @return resources information structured in an implementation-specific way.
     * @throws DataStoreException if an error occurred while reading the metadata.
     */
    @Override
    public Optional<TreeTable> getNativeMetadata() throws DataStoreException {
        final var table = new DefaultTreeTable(TableColumn.NAME, TableColumn.VALUE);
        final TreeTable.Node root = table.getRoot();
        root.setValue(TableColumn.NAME, getFormatName());
        decoder().addAttributesTo(root);
        return Optional.of(table);
    }

    /**
     * Returns the resources (features or coverages) in this multi-dimensional array store.
     *
     * @return children resources that are components of this data store.
     * @throws DataStoreException if an error occurred while fetching the components.
     */
    @Override
    @SuppressWarnings("ReturnOfCollectionOrArrayField")
    public synchronized Collection<Resource> components() throws DataStoreException {
        if (components == null) try {
            @SuppressWarnings("LocalVariableHidesMemberVariable")
            final Decoder decoder = decoder();
            Resource[] resources = decoder.getDiscreteSampling(this);
            final List<Resource> grids = RasterResource.create(decoder, this);
            if (!grids.isEmpty()) {
                grids.addAll(Containers.viewAsUnmodifiableList(resources));
                resources = grids.toArray(Resource[]::new);
            }
            components = Containers.viewAsUnmodifiableList(resources);
        } catch (IOException e) {
            throw new DataStoreException(e);
        }
        return components;
    }

    /**
     * Registers a listener to notify when the specified kind of event occurs in this data store.
     * The current implementation of this data store can emit only {@link WarningEvent}s.
     * Any listener specified for another kind of events will be ignored.
     */
    @Override
    public <T extends StoreEvent> void addListener(Class<T> eventType, StoreListener<? super T> listener) {
        // If an argument is null, we let the parent class throws (indirectly) NullPointerException.
        if (listener == null || eventType == null || eventType.isAssignableFrom(WarningEvent.class)) {
            super.addListener(eventType, listener);
        }
    }

    /**
     * Closes this data store and releases any underlying resources.
     * This method can be invoked asynchronously for interrupting a long reading process.
     *
     * @throws DataStoreException if an error occurred while closing the netCDF file.
     */
    @Override
    public void close() throws DataStoreException {
        try {
            listeners.close();                  // Should never fail.
            final Decoder reader = decoder;
            if (reader != null) {
                reader.close(this);
            }
        } catch (IOException e) {
            throw new DataStoreException(e);
        } finally {
            synchronized (this) {
                components = null;
                metadata   = null;
                decoder    = null;
            }
        }
    }

    /**
     * Returns the decoder if it has not been closed.
     *
     * @see #close()
     */
    private Decoder decoder() throws DataStoreClosedException {
        final Decoder reader = decoder;
        if (reader == null) {
            throw new DataStoreClosedException(getLocale(), getFormatName(), StandardOpenOption.READ);
        }
        return reader;
    }

    /**
     * Returns the name of the format.
     *
     * @return format name specified by the provider, or a default value.
     */
    private String getFormatName() {
        return (provider != null) ? provider.getShortName() : DefaultArrayStoreProvider.NAME;
    }

    /**
     * Returns a string representation of this data store for debugging purpose.
     * The content of the string returned by this method may change in any future SIS version.
     *
     * @return a string representation of this data store for debugging purpose.
     */
    @Override
    public String toString() {
        return Strings.toString(getClass(), "format", getFormatName(), "decoder", decoder);
    }
}
