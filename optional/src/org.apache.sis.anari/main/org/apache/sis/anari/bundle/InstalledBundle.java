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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * An ANARI bundle on this machine : its folder, its version and its libanari.
 *
 * @param folder top folder of the bundle
 * @param version version of the bundle, null if unknown
 * @param library libanari of the bundle
 *
 * @author Johann Sorel
 */
public record InstalledBundle(Path folder, BundleVersion version, Path library) {

    /** File describing the bundle, with a {@code Version : x} line for the released bundles. */
    private static final String MANIFEST = "MANIFEST.txt";
    private static final String VERSION_KEY = "Version";

    /**
     * Describe the bundle containing a libanari, if the library is in a bundle.
     *
     * @param library a libanari, in the library folder of a bundle or elsewhere
     * @param platform platform of this machine, gives the layout of the bundles
     * @return the bundle, with a null version if it has no manifest version, null if the library is not in a bundle
     */
    public static InstalledBundle of(Path library, BundlePlatform platform) {
        Path folder = library.toAbsolutePath().getParent();
        for (int i = 1; folder != null && i < platform.library().getNameCount(); i++) {
            folder = folder.getParent();
        }
        if (folder == null || !Files.isRegularFile(folder.resolve(MANIFEST))) return null;
        return new InstalledBundle(folder, readVersion(folder), library);
    }

    /**
     * @param folder top folder of a bundle
     * @return the version given by the manifest, null if none
     */
    static BundleVersion readVersion(Path folder) {
        try {
            final List<String> lines = Files.readAllLines(folder.resolve(MANIFEST), StandardCharsets.UTF_8);
            for (final String line : lines) {
                final int colon = line.indexOf(':');
                if (colon > 0 && line.substring(0, colon).strip().equals(VERSION_KEY)) {
                    return BundleVersion.parse(line.substring(colon + 1));
                }
            }
        } catch (IOException ex) {
            //no manifest : unknown version
        }
        return null;
    }
}
