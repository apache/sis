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
 * Multi-dimensional array storage formats backed by the <abbr>UCAR</abbr> netCDF library.
 * The <abbr>UCAR</abbr> library can not only read netCDF files, but can also connect to services such as OpenDAP.
 * When those services are not needed, the {@code org.apache.sis.storage.ndarray} module provides a more lightweight
 * support of some multi-dimensional array storage formats.
 *
 * @author  Martin Desruisseaux (IRD, Geomatys)
 * @version 1.8
 * @since SIS 0.3
 */
module org.apache.sis.storage.netcdf {
    requires transitive org.apache.sis.storage.ndarray;

    requires udunits;
    requires cdm.core;              // UCAR netCDF library.
    requires com.google.common;     // Appears in UCAR's public API that we invoke.

    provides org.apache.sis.storage.DataStoreProvider
        with org.apache.sis.storage.netcdf.NetcdfStoreProvider;

    provides ucar.unidata.io.spi.RandomAccessFileProvider
        with org.apache.sis.storage.netcdf.ucar.AccessFileProvider;

    exports org.apache.sis.storage.netcdf;

    opens org.apache.sis.storage.netcdf
       to org.apache.sis.storage.ndarray;
}
