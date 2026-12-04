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
 * Multi-dimensional array storage formats (netCDF and Zarr).
 * This module supports storage formats that are self-describing containers of named and chunked
 * <var>N</var>-dimensional arrays, organized in groups, with dimensions and attributes attached.
 * Attributes are interpreted according the Climate and Forecast (<abbr>CF</abbr>) metadata conventions by default.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @author  Quentin Bialota (Geomatys)
 * @version 1.8
 *
 * @see <a href="http://www.cfconventions.org">Climate and Forecast (<abbr>CF</abbr>) metadata conventions</a>
 *
 * @since SIS 1.8
 */
module org.apache.sis.storage.ndarray {
    requires transitive org.apache.sis.storage;
    requires static cdm.core;   // We use only constants inlined by the compiler.

    uses org.apache.sis.storage.ndarray.base.Convention;

    exports org.apache.sis.storage.ndarray;
    exports org.apache.sis.storage.ndarray.base to
            org.apache.sis.storage.netcdf,
            org.apache.sis.profile.japan;

    exports org.apache.sis.storage.netcdf.classic to
            org.apache.sis.storage.netcdf;

    exports org.apache.sis.storage.ndarray.internal to  // Temporary export.
            org.apache.sis.storage.netcdf;
}
