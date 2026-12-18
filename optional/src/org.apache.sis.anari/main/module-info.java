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
 * 3D rendering with <abbr>ANARI</abbr>, the Khronos analytic rendering interface.
 * This module contains a binding of the native library and a bridge rendering the Apache <abbr>SIS</abbr> scenes.
 *
 * <h2>Prerequisites</h2>
 * The <abbr>ANARI</abbr> library must be preinstalled, together with at least one device library.
 * The path to the library is given by the {@code anari.library} system property,
 * with {@code ~/.local/lib64/libanari.so} as the default value.
 * Prebuilt libraries can be downloaded with the {@link org.apache.sis.anari.bundle} package.
 *
 * <p><em>Accesses to native functions are restricted by default in Java and require user's authorization.</em>
 * This authorization can be granted by the following option on the command-line:</p>
 *
 * {@snippet lang="shell" :
 *     java --enable-native-access org.apache.sis.anari <other options>
 *     }
 *
 * @author Johann Sorel
 *
 * @see <a href="https://registry.khronos.org/ANARI/">ANARI specification</a>
 */
module org.apache.sis.anari {
    requires java.logging;
    requires java.net.http;

    // Dependencies used in public API.
    requires transitive java.desktop;
    requires transitive org.apache.sis.geometry;        // In the "incubator" sub-project.

    exports org.apache.sis.anari;
    exports org.apache.sis.anari.api;
    exports org.apache.sis.anari.bundle;
    exports org.apache.sis.anari.introspection;
    exports org.apache.sis.anari.mapping;
}
