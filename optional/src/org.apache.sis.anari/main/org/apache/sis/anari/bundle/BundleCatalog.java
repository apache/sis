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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Releases of the ANARI bundles, read from a release log. The malformed lines are ignored.
 *
 * @see BundleConfiguration#releases()
 * @see "https://github.com/Eclesia/anari-sdk-bundles#releaseslog"
 *
 * @author Johann Sorel
 */
public final class BundleCatalog {

    private final List<BundleRelease> releases;

    private BundleCatalog(List<BundleRelease> releases) {
        this.releases = List.copyOf(releases);
    }

    /**
     * Read a release log.
     *
     * @param log location of the release log
     * @return the releases of the log
     * @throws IOException if the log can not be read
     */
    public static BundleCatalog fetch(URI log) throws IOException, InterruptedException {
        final List<BundleRelease> releases = new ArrayList<>();
        try (RemoteFile file = RemoteFile.open(log);
             BufferedReader reader = new BufferedReader(new InputStreamReader(file.input(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                final BundleRelease release = BundleRelease.parse(line, log);
                if (release != null) releases.add(release);
            }
        }
        return new BundleCatalog(releases);
    }

    /**
     * @return all releases, in the order of the log
     */
    public List<BundleRelease> releases() {
        return releases;
    }

    /**
     * @param platform platform of this machine
     * @return the most recent release for this platform, null if none
     */
    public BundleRelease latest(BundlePlatform platform) {
        BundleRelease latest = null;
        for (final BundleRelease release : releases) {
            if (release.isFor(platform) && (latest == null || release.version().isNewerThan(latest.version()))) {
                latest = release;
            }
        }
        return latest;
    }
}
