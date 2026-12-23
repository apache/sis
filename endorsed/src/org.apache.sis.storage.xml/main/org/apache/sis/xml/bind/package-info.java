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
 * Bridge to Java Architecture for <abbr>XML</abbr> Binding (<abbr>JAXB</abbr>).
 * This package allows the reading and writing of metadata objects using Jakarta
 * {@code Marshaller} and {@code Unmarshaller} interfaces.
 *
 * <p>In order to parse and format <abbr>ISO</abbr> 19115-3 compliant documents,
 * Apache <abbr>SIS</abbr> needs its own {@link jakarta.xml.bind.Marshaller}
 * and {@link jakarta.xml.bind.Unmarshaller} instances
 * (which are actually wrappers around standard instances).
 * Those instances are created and cached by {@link org.apache.sis.xml.bind.MarshallerPool}.
 * Developers can instantiate their own {@code MarshallerPool} if they need to configure,
 * properties such as the namespace <abbr>URL</abbr>s and the errors handling.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
package org.apache.sis.xml.bind;
