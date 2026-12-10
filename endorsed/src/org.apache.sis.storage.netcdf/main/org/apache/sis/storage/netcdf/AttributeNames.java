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
package org.apache.sis.storage.netcdf;

import org.opengis.metadata.citation.Role;
import org.opengis.metadata.spatial.DimensionNameType;


/**
 * Name of attributes used in the mapping from/to <abbr>ISO</abbr> 19115 metadata.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 0.3
 *
 * @deprecated Moved to the {@link org.apache.sis.storage.ndarray} package.
 */
@Deprecated(since = "1.8", forRemoval = true)
public class AttributeNames extends org.apache.sis.storage.ndarray.AttributeNames {
    /**
     * Holds the attribute names describing a term together with a vocabulary (or naming authority).
     *
     * @author  Martin Desruisseaux (Geomatys)
     * @version 1.8
     * @since SIS 0.8
     *
     * @deprecated Moved to the {@link org.apache.sis.storage.ndarray} package.
     */
    @Deprecated(since = "1.8", forRemoval = true)
    public static class Term extends org.apache.sis.storage.ndarray.AttributeNames.Term {
        /**
         * For cross-version compatibility.
         */
        private static final long serialVersionUID = 2625777878209548741L;

        /**
         * Creates a new set of attribute names. Any argument can be {@code null} if not applicable.
         *
         * @param text        the keyword or the identifier code.
         * @param vocabulary  the vocabulary or identifier namespace.
         */
        public Term(String text, String vocabulary) {
            super(text, vocabulary);
        }
    }

    /**
     * Holds the attribute names describing a responsible party.
     *
     * @author  Martin Desruisseaux (Geomatys)
     * @version 1.8
     * @since SIS 0.3
     *
     * @deprecated Moved to the {@link org.apache.sis.storage.ndarray} package.
     */
    @Deprecated(since = "1.8", forRemoval = true)
    public static class Responsible extends org.apache.sis.storage.ndarray.AttributeNames.Responsible {
        /**
         * For cross-version compatibility.
         */
        private static final long serialVersionUID = 2680152633273321012L;

        /**
         * Creates a new set of attribute names. Any argument can be {@code null} if not applicable.
         *
         * @param name         the attribute name for the responsible's name.
         * @param type         the attribute name for the responsible party type.
         * @param institution  the attribute name for the responsible's institution.
         * @param url          the attribute name for the responsible's URL.
         * @param email        the attribute name for the responsible's email address.
         * @param role         the attribute name for the responsible party role.
         * @param defaultRole  the role to use as a fallback if no attribute value is associated with the {@code role} key.
         *
         * @since SIS 0.8
         */
        public Responsible(String name, String type, String institution, String url, String email, String role, Role defaultRole) {
            super(name, type, institution, url, email, role, defaultRole);
        }
    }

    /**
     * Holds the attribute names describing a simple latitude, longitude, and vertical bounding box.
     *
     * @author  Martin Desruisseaux (Geomatys)
     * @version 1.8
     * @since SIS 0.3
     *
     * @deprecated Moved to the {@link org.apache.sis.storage.ndarray} package.
     */
    @Deprecated(since = "1.8", forRemoval = true)
    public static class Dimension extends org.apache.sis.storage.ndarray.AttributeNames.Dimension {
        /**
         * For cross-version compatibility.
         */
        private static final long serialVersionUID = 5063525623830032591L;

        /**
         * Creates a new set of attribute names.
         *
         * @param type        the default ISO 19115 dimension name type, or {@code null} if none.
         * @param min         the attribute name for the minimal value of the bounding box.
         * @param max         the attribute name for the maximal value of the bounding box.
         * @param span        the attribute name for the difference between the minimal and maximal values.
         * @param resolution  the attribute name for a further refinement of the geospatial bounding box.
         * @param units       the attribute name for the bounding box units of measurement.
         * @param positive    the attribute name for indicating which direction is positive.
         */
        public Dimension(DimensionNameType type, String min, String max, String span, String resolution, String units, String positive) {
            super(type, min, max, span, resolution, units, positive);
        }
    }

    /**
     * For subclass constructors only. {@code AttributeNames} may be sub-classed by communities
     * defining domain-specific attributes in addition to the ones defined by the CF convention.
     */
    protected AttributeNames() {
    }
}
