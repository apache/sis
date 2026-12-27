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
package org.apache.sis.image;


/**
 * Specifies the order in which attribute value records are assigned to grid points.
 * Placeholder for {@code org.opengis.coverage.grid.SequenceType}.
 *
 * <div class="note"><b>Upcoming API change:</b>
 * this class may move to GeoAPI in a future version. If that move happens,
 * the {@code org.apache.sis.image} package name would become {@code org.opengis.coverage}.</div>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
public enum SequenceType {
    /**
     * Iterate consecutive grid points along complete grid lines in a row-major fashion.
     */
    LINEAR,

    /**
     * Iterate consecutive grid points along a Hilbert space-filling curve.
     * Note: in current Apache <abbr>SIS</abbr> implementation, this is supported
     * only for square regions with a size which is a power of 2.
     */
    HILBERT
}
