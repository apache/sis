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
 * JavaFX components for <abbr>ANARI</abbr> rendering.
 * This module requires the JavaFX environment to be preinstalled,
 * in addition of the prerequisites of the {@code org.apache.sis.anari} module.
 *
 * @author Johann Sorel
 */
module org.apache.sis.anari.javafx {
    requires java.logging;

    // Dependencies used in public API.
    requires transitive javafx.base;
    requires transitive javafx.controls;
    requires transitive javafx.graphics;
    requires transitive org.apache.sis.anari;

    exports org.apache.sis.anari.javafx;
    exports org.apache.sis.anari.javafx.bundle;
    exports org.apache.sis.anari.javafx.control;
    exports org.apache.sis.anari.javafx.editor;
}
