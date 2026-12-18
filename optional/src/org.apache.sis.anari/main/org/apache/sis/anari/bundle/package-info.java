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

/**
 * Download and installation of prebuilt <abbr>ANARI</abbr> libraries.
 * The bundles contain the <abbr>ANARI</abbr> library with device libraries. They are listed in a release log,
 * installed in a folder with one sub-folder per version, and the most recent one is used:
 *
 * {@snippet lang="java" :
 *     BundleConfiguration configuration = BundleConfiguration.defaults()
 *             .withFolder(Path.of("/opt/anari"))
 *             .withReleases(URI.create("https://example.org/anari/releases.log"));
 *     BundleStore store = new BundleStore(configuration.folder(), BundlePlatform.current());
 *     if (store.library() == null) {
 *         BundleRelease release = BundleCatalog.fetch(configuration.releases()).latest(store.platform());
 *         store.install(release, null, () -> false);
 *     }
 *     store.activate();       // Before the ANARI library is loaded.
 *     }
 *
 * @author Johann Sorel
 */
package org.apache.sis.anari.bundle;
