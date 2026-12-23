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
package org.apache.sis.cloud.aws.s3;

import java.util.Set;
import java.util.ServiceLoader;
import java.util.Collections;
import java.util.regex.PatternSyntaxException;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.WatchService;
import java.nio.file.InvalidPathException;
import java.nio.file.ClosedFileSystemException;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.SdkHttpService;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.utils.AttributeMap;
import org.apache.sis.util.ArgumentChecks;
import org.apache.sis.util.collection.Containers;
import org.apache.sis.util.internal.shared.Strings;


/**
 * File system wrapping a S3 client. This class wraps an Amazon {@link S3Client},
 * which is kept ready-to-use until the file system is {@linkplain #close closed}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @author  Quentin Bialota (Geomatys)
 */
final class ClientFileSystem extends FileSystem {
    /**
     * The default separator.
     */
    static final String DEFAULT_SEPARATOR = "/";

    /**
     * The provider of this file system.
     */
    private final FileService provider;

    /**
     * Information about the server: protocol, host, port, access key.
     */
    final Server server;

    /**
     * The service client for accessing Amazon S3, or {@code null} if this file system is closed.
     * Note that <abbr>AWS</abbr> <abbr>SDK</abbr> objects are thread-safe.
     */
    private volatile S3Client client;

    /**
     * The character used as a separator in path component.
     * This is usually "/".
     */
    final String separator;

    /**
     * The {@link #separator} repeated twice. Used for detecting empty paths.
     */
    final String duplicatedSeparator;

    /**
     * Creates a new file system with the specified credential.
     *
     * @param  provider     the provider creating this file system.
     * @param  region       the <abbr>AWS</abbr> region, or {@code null} for default.
     * @param  server       the host, port, access key and whether the protocol is secure.
     * @param  credentials  the credentials provider, or {@code null} for the <abbr>AWS</abbr> <abbr>SDK</abbr> default.
     * @param  separator    the separator in paths, or {@code null} for the default value.
     * @param  trustAllCertificates  whether to disable the validation of <abbr>TLS</abbr> certificates (for tests only).
     * @throws URISyntaxException if the server is self-hosted by the <abbr>URI</abbr> is invalid.
     */
    ClientFileSystem(final FileService provider,
                     final Region region,
                     final Server server,
                     final AwsCredentialsProvider credentials,
                           String separator,
                     final boolean trustAllCertificates)
            throws URISyntaxException
    {
        // Verify argument validity before to start building the S3 client.
        final boolean selfHosted = (server.host != null);
        if (selfHosted != server.port >= 0) {
            final short  msg;
            final Object arg;
            if (selfHosted) {
                msg = Resources.Keys.MissingPortNumber_1;
                arg = server.host;
            } else {
                msg = Resources.Keys.MissingHostName_1;
                arg = server.port;
            }
            throw new IllegalStateException(Resources.format(msg, arg));
        }
        if (separator == null) {
            separator = DEFAULT_SEPARATOR;
        } else {
            ArgumentChecks.ensureNonEmpty("separator", separator);
        }
        this.provider  = provider;
        this.server    = server;
        this.separator = separator;
        duplicatedSeparator = separator.concat(separator);
        S3ClientBuilder builder = S3Client.builder();
        if (credentials != null) {
            builder = builder.credentialsProvider(credentials);
        }
        if (region != null) {
            builder = builder.region(region);
        }
        if (selfHosted) {
            S3Configuration.Builder config = S3Configuration.builder().pathStyleAccessEnabled(true);
            builder = builder.endpointOverride(server.toURI()).serviceConfiguration(config.build());
        }
        if (trustAllCertificates) {
            /*
             * Use the same HTTP client implementation as the one that AWS SDK would select by default,
             * but with the option for disabling certificate validation. Ignore if service is not found.
             * Note: this code causes the following message to be logged at the warning level by AWS SDK:
             * "SSL Certificate verification is disabled. This is not a safe setting and should only be
             * used for testing."
             */
            for (SdkHttpService s : ServiceLoader.load(SdkHttpService.class)) {
                SdkHttpClient.Builder<?> http = s.createHttpClientBuilder();
                final AttributeMap trustAll = AttributeMap.builder()
                        .put(SdkHttpConfigurationOption.TRUST_ALL_CERTIFICATES, Boolean.TRUE).build();
                builder = builder.httpClientBuilder((defaults) -> http.buildWithDefaults(trustAll.merge(defaults)));
                break;
            }
        }
        client = builder.build();
    }

    /**
     * Returns the provider that created this file system.
     */
    @Override
    public FileSystemProvider provider() {
        return provider;
    }

    /**
     * Returns the object from AWS SDK for accessing S3.
     *
     * @throws ClosedFileSystemException if this file system has been closed.
     */
    final S3Client client() {
        final S3Client c = client;
        if (c != null) return c;
        throw new ClosedFileSystemException();
    }

    /**
     * Closes all channels and other closeable objects associated with the file system and releases resources.
     * If the file system is already closed then invoking this method has no effect.
     */
    @Override
    public synchronized void close() throws IOException {
        final S3Client c = client;
        client = null;
        if (c != null) try {
            provider.dispose(server);
            c.close();
        } catch (SdkException e) {
            throw new IOException(e);
        }
    }

    /**
     * Tells whether this file system is open. The value become {@code false} after a call to {@link #close()}.
     */
    @Override
    public boolean isOpen() {
        return client != null;
    }

    /**
     * Tells whether this file system allows only read-only access to its file stores.
     * Current implementation returns {@code true}. Write support may be added in a future version.
     *
     * @see BucketStore#isReadOnly()
     */
    @Override
    public boolean isReadOnly() {
        return true;
    }

    /**
     * Returns the name separator used to separate names in a path string.
     */
    @Override
    public String getSeparator() {
        return separator;
    }

    /**
     * Returns an object to iterate over the paths of the root directories.
     * Each S3 bucket is considered as a root directory.
     * The order of the elements is not defined.
     */
    @Override
    public Iterable<Path> getRootDirectories() {
        return Containers.derivedList(client().listBuckets().buckets(), (root) -> new KeyPath(this, root));
    }

    /**
     * Returns an object to iterate over the underlying file stores.
     * Each S3 bucket is considered as a file store.
     * The order of the elements is not defined.
     *
     * @see FileService#getFileStore(Path)
     */
    @Override
    public Iterable<FileStore> getFileStores() {
        return Containers.derivedList(client().listBuckets().buckets(), BucketStore::new);
    }

    /**
     * Returns the names of file attribute views supported by this file system.
     * The {@link BasicFileAttributeView} is mandatory.
     *
     * @see BucketStore#supportsFileAttributeView(String)
     */
    @Override
    public Set<String> supportedFileAttributeViews() {
        return Collections.singleton(ObjectAttributes.NAME);
    }

    /**
     * Converts a path string to a {@link KeyPath}.
     * Paths starting with {@code '/'} character are considered as absolute paths.
     * Paths ending with {@code '/'} character are considered as directories.
     * Empty paths are not allowed.
     *
     * @param  first  the path string or initial part of the path string.
     * @param  more   additional strings to be joined to form the path string.
     * @return the resulting {@link KeyPath}.
     * @throws InvalidPathException if the path string cannot be converted.
     */
    @Override
    public Path getPath(final String first, final String... more) {
        return new KeyPath(this, first, more, false);
    }

    /**
     * Returns a filter that matches {@link KeyPath} string representation against a given pattern.
     *
     * @param  syntaxAndPattern  filtering criteria of the {@code syntax:pattern}.
     * @return a {@link KeyPath} matcher for the given pattern.
     * @throws PatternSyntaxException if the pattern is invalid.
     * @throws UnsupportedOperationException if the pattern syntax is not known to this implementation.
     */
    @Override
    public PathMatcher getPathMatcher(final String syntaxAndPattern) {
        return new KeyPathMatcher(syntaxAndPattern, separator);
    }

    /**
     * Unsupported, this wrapper does not provide a lookup service yet.
     */
    @Override
    public UserPrincipalLookupService getUserPrincipalLookupService() {
        throw new UnsupportedOperationException();
    }

    /**
     * Unsupported, this wrapper does not provide a watch service yet.
     */
    @Override
    public WatchService newWatchService() throws IOException {
        throw new UnsupportedOperationException();
    }

    /**
     * Returns a string representation of this file system for debugging purposes.
     */
    @Override
    public String toString() {
        return Strings.toString(getClass(), "server", server);
    }
}
