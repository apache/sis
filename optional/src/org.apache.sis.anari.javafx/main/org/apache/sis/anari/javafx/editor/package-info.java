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
 * Components choosing an <abbr>ANARI</abbr> device and editing the parameters of its objects.
 * Each component can be used alone:
 *
 * <ul>
 *   <li>{@link org.apache.sis.anari.javafx.editor.DeviceChooser}: the device of a pane.</li>
 *   <li>{@link org.apache.sis.anari.javafx.editor.CapabilitiesView}: the extensions and object types of a device.</li>
 *   <li>{@link org.apache.sis.anari.javafx.editor.ParameterEditor}: the parameters of an object.</li>
 *   <li>{@link org.apache.sis.anari.javafx.editor.ObjectEditor}: the subtype of an object, with its parameters.</li>
 *   <li>{@link org.apache.sis.anari.javafx.editor.SettingsPane}: all of the above for a pane.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
package org.apache.sis.anari.javafx.editor;
