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
package org.apache.sis.process;

import java.util.Set;
import org.opengis.metadata.Identifier;
import org.opengis.util.NoSuchIdentifierException;
import org.apache.sis.metadata.iso.citation.Citations;

// Specific to the main branch:
import org.opengis.referencing.ReferenceIdentifier;


/**
 * A provider of many process descriptors at once.
 * Registries are useful when descriptors cannot be declared one by one as services,
 * for example when they are created from a remote server or from a database.
 * Implementations may be declared as services for {@link java.util.ServiceLoader},
 * in which case they are listed by {@link ProcessFinder#getAllRegistries()}.
 * Registries which cannot be created by the service loader, for example because they need
 * a connection to a remote server, can be searched directly with the methods of this interface.
 *
 * @author Johann Sorel (Geomatys)
 */
public interface ProcessRegistry {
    /**
     * Returns the process descriptors currently provided by this registry.
     * The content may change between invocations.
     *
     * @return the process descriptors, never {@code null}.
     */
    Set<ProcessDescriptor> getDescriptors();

    /**
     * Returns the process descriptor of the given name, regardless of its authority.
     * If many authorities provide a process of the given name, the first one found is returned.
     *
     * @param  name  {@linkplain Identifier#getCode() code} of the process descriptor identifier.
     * @return the process descriptor (never null).
     * @throws NoSuchIdentifierException if this registry has no descriptor of the given name.
     */
    default ProcessDescriptor getProcessDescriptor(final String name) throws NoSuchIdentifierException {
        return getProcessDescriptor(null, name);
    }

    /**
     * Returns the process descriptor of the given name in the namespace of the given authority.
     * The authority is compared to the {@linkplain Identifier#getCodeSpace() code space} and to the
     * {@linkplain Identifier#getAuthority() authority} identifiers of the process descriptor identifier.
     * The default implementation searches in the {@linkplain #getDescriptors() descriptors} of this registry.
     *
     * @param  authority  authority of the process, or {@code null} or blank for searching in all authorities.
     * @param  name       {@linkplain Identifier#getCode() code} of the process descriptor identifier.
     * @return the process descriptor (never null).
     * @throws NoSuchIdentifierException if this registry has no descriptor for the given authority and name.
     */
    default ProcessDescriptor getProcessDescriptor(String authority, final String name) throws NoSuchIdentifierException {
        if (authority != null && authority.isBlank()) {
            authority = null;
        }
        for (final ProcessDescriptor candidate : getDescriptors()) {
            final Identifier id = candidate.getIdentifier();
            if (id instanceof ReferenceIdentifier && id.getCode().equals(name)) {
                if (authority == null || authority.equalsIgnoreCase(((ReferenceIdentifier) id).getCodeSpace())
                        || Citations.identifierMatches(id.getAuthority(), authority))
                {
                    return candidate;
                }
            }
        }
        final String code = (authority != null) ? authority + ':' + name : name;
        throw new NoSuchIdentifierException("No process for the given identifier.", code);
    }
}
