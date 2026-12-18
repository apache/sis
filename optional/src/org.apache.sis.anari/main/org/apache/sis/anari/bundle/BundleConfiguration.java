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
package org.apache.sis.anari.bundle;

import java.net.URI;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Where the ANARI bundles are installed and downloaded from.
 *
 * @param folder folder of the ANARI library : the bundles are installed in it, one sub-folder per version.
 *        It may also directly contain an ANARI library, see {@link BundleStore#library()}
 * @param releases absolute location of the release log listing the bundles, with lines {@code <os>;<version>;<download url>}.
 *        The download urls may be relative to the log, for a copy of the bundles on another server or on the disk
 *
 * @author Johann Sorel
 */
public record BundleConfiguration(Path folder, URI releases) {

    /** System property giving the default folder. */
    public static final String FOLDER_PROPERTY = "anari.bundle.folder";
    /** System property giving the default location of the release log. */
    public static final String RELEASES_PROPERTY = "anari.bundle.releases";
    /** Release log used when the system property is not set. */
    public static final URI DEFAULT_RELEASES = URI.create("https://raw.githubusercontent.com/Eclesia/anari-sdk-bundles/main/releases.log");

    private static final String VENDOR = "Apache SIS", UNIX_VENDOR = "apache-sis", NAME = "anari";

    /**
     * @throws IllegalArgumentException if the location of the release log is not absolute
     */
    public BundleConfiguration {
        folder = folder.toAbsolutePath().normalize();
        Objects.requireNonNull(releases);
        if (!releases.isAbsolute()) {
            throw new IllegalArgumentException("The location of the releases must be absolute, like https://… or file:/… : " + releases);
        }
    }

    /**
     * Configuration given by the system properties. Without {@value #FOLDER_PROPERTY}, the folder is the one
     * of the user data :
     *
     * <ul>
     *   <li>{@code $XDG_DATA_HOME/apache-sis/anari} on Linux, by default {@code ~/.local/share/apache-sis/anari},
     *       also in a Flatpak environment whose XDG_DATA_HOME is the data of the Flatpak application,</li>
     *   <li>{@code ~/Library/Application Support/Apache SIS/anari} on macOS,</li>
     *   <li>{@code %LOCALAPPDATA%\Apache SIS\anari} on Windows.</li>
     * </ul>
     *
     * @throws IllegalArgumentException if a system property is not valid
     */
    public static BundleConfiguration defaults() {
        final String folder = System.getProperty(FOLDER_PROPERTY);
        final String releases = System.getProperty(RELEASES_PROPERTY);
        return new BundleConfiguration((folder != null) ? Path.of(folder) : defaultFolder(),
                (releases != null) ? URI.create(releases) : DEFAULT_RELEASES);
    }

    private static Path defaultFolder() {
        final Path home = Path.of(System.getProperty("user.home"));
        final BundlePlatform platform = BundlePlatform.current();
        if (platform == BundlePlatform.WINDOWS) {
            final String local = System.getenv("LOCALAPPDATA");
            return ((local != null) ? Path.of(local) : home.resolve("AppData").resolve("Local")).resolve(VENDOR).resolve(NAME);
        }
        if (platform == BundlePlatform.MACOS) {
            return home.resolve("Library").resolve("Application Support").resolve(VENDOR).resolve(NAME);
        }
        //inside a Flatpak environment (for example an IDE), XDG_DATA_HOME is the data of that application
        final String data = (System.getenv("FLATPAK_ID") == null) ? System.getenv("XDG_DATA_HOME") : null;
        return ((data != null && !data.isBlank()) ? Path.of(data) : home.resolve(".local").resolve("share"))
                .resolve(UNIX_VENDOR).resolve(NAME);
    }

    /**
     * @return the same configuration with another folder
     */
    public BundleConfiguration withFolder(Path folder) {
        return new BundleConfiguration(folder, releases);
    }

    /**
     * @return the same configuration with another release log
     */
    public BundleConfiguration withReleases(URI releases) {
        return new BundleConfiguration(folder, releases);
    }
}
