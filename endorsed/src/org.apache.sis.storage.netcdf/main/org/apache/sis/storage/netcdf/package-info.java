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
 * Multi-dimensional array storage backed by the <abbr>UCAR</abbr> netCDF library.
 * The netCDF attributes recognized by this package are listed in the
 * {@link org.apache.sis.storage.ndarray.AttributeNames} class.
 *
 * <h2>Terminology in <abbr>UCAR</abbr> library compared to <abbr>ISO</abbr></h2>
 * The <q>domain</q>, <q>range</q> and <q>coordinate system</q> words are used in the <abbr>UCAR</abbr>
 * library and in the <abbr>OGC</abbr>/<abbr>ISO</abbr> standards for different things:
 *
 * <ul>
 *   <li>UCAR <q>coordinate system</q> is a mix of <i>coordinate system</i>,
 *       <i>coordinate reference system</i> and <i>grid geometry</i> in OGC sense.</li>
 *   <li>UCAR coordinate system <q>domain</q> is not equivalent to ISO 19123 coverage domain,
 *       but is rather related to <i>grid envelope</i>.</li>
 *   <li>ISO 19123 coverage <i>domain</i> is related to UCAR coordinate system <q>range</q>.</li>
 *   <li>ISO 19123 coverage <i>range</i> is not equivalent to UCAR <q>range</q>,
 *       but is rather related to the netCDF variable's minimum and maximum values.</li>
 * </ul>
 *
 * @author  Martin Desruisseaux (IRD, Geomatys)
 * @author  Quentin Bialota (Geomatys)
 * @version 1.8
 * @since SIS 0.3
 */
package org.apache.sis.storage.netcdf;
