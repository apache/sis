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

import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import ucar.unidata.io.RandomAccessFile;
import ucar.unidata.io.spi.RandomAccessFileProvider;


/**
 * Creates {@code RandomAccessFile}s from {@code Path}s.
 * Registered as an {@code ucar.unidata.io.spi.RandomAccessFileProvider} service.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class AccessFileProvider implements RandomAccessFileProvider {
    /**
     * The path which is about to be opened.
     * Used for getting the exact same {@link Path} instance from a <abbr>URL</abbr>,
     * because it may be a custom class or may contain configuration stored in fields.
     */
    private static final ThreadLocal<Path> OPENING = new ThreadLocal<>();

    /**
     * Invoked by reflection for creating a new provider.
     */
    public AccessFileProvider() {
    }

    /**
     * Sets the input to the given object and returns the previous input.
     *
     * @param  input  the input which is about to be opened.
     * @return the previous input, or {@code null} if none.
     */
    public static Path opening(final Object input) {
        final Path previous = OPENING.get();
        if (input instanceof Path) {
            OPENING.set((Path) input);
        }
        return previous;
    }

    /**
     * Restores the previous input.
     *
     * @param  previous  the previous input, or {@code null} if none.
     */
    public static void restore(final Path previous) {
        if (previous == null) {
            OPENING.remove();
        } else {
            OPENING.set(previous);
        }
    }

    /**
     * Returns the path of the file to open if it is the given location.
     */
    private static Path path(final String location) {
        final Path path = OPENING.get();
        return (path != null) && path.toString().equals(location) ? path : null;
    }

    /**
     * Determine if this Provider owns this location.
     */
    @Override
    public boolean isOwnerOf(final String location) {
        final Path path = path(location);
        return (path != null) && Files.isRegularFile(path);
    }

    /**
     * Open a location that this Provider is the owner of, with the given buffer size.
     */
    @Override
    public RandomAccessFile open(final String location) throws IOException {
        Path path = path(location);
        if (path == null) {
            path = Path.of(location);
        }
        return new ChannelRandomAccessFile(path);
    }
}
