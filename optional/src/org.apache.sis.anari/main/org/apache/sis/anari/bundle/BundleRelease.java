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
import java.util.Objects;

/**
 * Release of an ANARI bundle, a line {@code <os>;<version>;<download url>} of the release log.
 *
 * @param os operating system of the bundle : linux, windows or macos
 * @param version version of the bundle
 * @param url location of the archive
 *
 * @see "https://github.com/Eclesia/anari-sdk-bundles#releaseslog"
 *
 * @author Johann Sorel
 */
public record BundleRelease(String os, BundleVersion version, URI url) {

    public BundleRelease {
        Objects.requireNonNull(os);
        Objects.requireNonNull(version);
        Objects.requireNonNull(url);
    }

    /**
     * @param line a line of the release log
     * @param log location of the release log, the relative download urls are resolved against it
     * @return the release, null for an empty, a comment or a malformed line
     */
    public static BundleRelease parse(String line, URI log) {
        final String text = line.strip();
        if (text.isEmpty() || text.startsWith("#")) return null;
        final String[] parts = text.split(";");
        if (parts.length != 3) return null;
        final BundleVersion version = BundleVersion.parse(parts[1]);
        if (version == null) return null;
        try {
            return new BundleRelease(parts[0].strip(), version, log.resolve(parts[2].strip()));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * @return name of the archive, the last part of the url
     */
    public String archiveName() {
        final String path = url.getPath();
        return (path == null) ? "" : path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * @param platform platform of this machine
     * @return whether this release is the bundle of this platform : its operating system and processor
     */
    public boolean isFor(BundlePlatform platform) {
        return os.equals(platform.os()) && archiveName().equals(platform.archiveName(version));
    }
}
