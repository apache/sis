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

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.opengis.metadata.Identifier;
import org.opengis.util.NoSuchIdentifierException;
import org.apache.sis.util.logging.Logging;

// Specific to the main branch:
import org.opengis.referencing.ReferenceIdentifier;


/**
 * Utility class for finding process descriptors.
 * Descriptors are discovered with {@link ServiceLoader}. Implementations of {@link ProcessDescriptor}
 * shall be declared as services, either in the {@code module-info.java} file of the module providing them:
 *
 * {@snippet lang="java" :
 *     provides org.apache.sis.process.ProcessDescriptor with com.myorg.MyProcessDescriptor;
 *     }
 *
 * or, for libraries on the class-path, in a {@code META-INF/services/org.apache.sis.process.ProcessDescriptor} file.
 * Those descriptors form the {@linkplain #getDefaultRegistry() default registry}.
 * Descriptors which cannot be declared one by one can be provided by a {@link ProcessRegistry},
 * declared as a service in the same way.
 * Services are loaded at the first call of a {@code ProcessFinder} method, then cached.
 * The descriptors of registries are requested again at each search, because their content may change.
 * Invoke {@link #scanForPlugins()} for discarding the cache.
 * Descriptors and registries which cannot be loaded, and registries which fail during a search,
 * are logged as warnings and ignored.
 *
 * <h2>Usage example</h2>
 * {@snippet lang="java" :
 *     // Get the descriptors declared one by one as services.
 *     Set<ProcessDescriptor> descriptors = ProcessFinder.getDefaultRegistry().getDescriptors();
 *
 *     // Get a descriptor by its name, regardless of the authority.
 *     ProcessDescriptor descriptor = ProcessFinder.getProcessDescriptor("myProcessName");
 *
 *     // Get a descriptor by its name in the namespace of a specific authority.
 *     ProcessDescriptor descriptor = ProcessFinder.getProcessDescriptor("myAuthority", "myProcessName");
 *     }
 *
 * @author Johann Sorel (Geomatys)
 * @author Quentin Boileau (Geomatys)
 */
public final class ProcessFinder {
    /**
     * The logger for warnings about descriptors or registries which cannot be loaded.
     */
    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.process");

    /**
     * The registry of the process descriptors declared as services,
     * or {@code null} if not yet loaded or if a rescan has been requested.
     */
    private static ProcessRegistry defaultRegistry;

    /**
     * The default registry followed by the process registries declared as services,
     * or {@code null} if not yet loaded or if a rescan has been requested.
     */
    private static List<ProcessRegistry> registries;

    /**
     * Do not allow instantiation of this class.
     */
    private ProcessFinder() {
    }

    /**
     * Returns the registry of all process descriptors declared as services.
     * The descriptors of this registry are loaded once, then cached until {@link #scanForPlugins()} is invoked.
     *
     * @return the registry of the process descriptors declared as services.
     */
    public static synchronized ProcessRegistry getDefaultRegistry() {
        if (defaultRegistry == null) {
            final Set<ProcessDescriptor> descriptors = Collections.unmodifiableSet(
                    new LinkedHashSet<>(load(ProcessDescriptor.class, "descriptor", "getDefaultRegistry")));
            defaultRegistry = () -> descriptors;
        }
        return defaultRegistry;
    }

    /**
     * Returns the {@linkplain #getDefaultRegistry() default registry} followed by all process registries
     * declared as services. The registries are loaded once, then cached until {@link #scanForPlugins()} is invoked.
     *
     * @return all registries, the default one first (unmodifiable).
     */
    public static synchronized List<ProcessRegistry> getAllRegistries() {
        if (registries == null) {
            final List<ProcessRegistry> all = new ArrayList<>();
            all.add(getDefaultRegistry());
            all.addAll(load(ProcessRegistry.class, "registry", "getAllRegistries"));
            registries = List.copyOf(all);
        }
        return registries;
    }

    /**
     * Loads all services of the given type, skipping the ones which cannot be loaded.
     * The {@link ServiceLoader} iterator makes a best effort to continue after an error,
     * which is reported with the name of the provider class in the error message.
     *
     * @param  <S>     type of services to load.
     * @param  type    type of services to load.
     * @param  kind    kind of service, used in the warning message.
     * @param  method  name of the public method which is loading the services, used in the warning.
     * @return the services which have been successfully loaded.
     */
    private static <S> List<S> load(final Class<S> type, final String kind, final String method) {
        final List<S> services = new ArrayList<>();
        final Iterator<S> it = ServiceLoader.load(type).iterator();
        while (true) {
            try {
                if (!it.hasNext()) {
                    break;
                }
                services.add(it.next());
            } catch (ServiceConfigurationError e) {
                warning(method, "Ignored a process " + kind + " which cannot be loaded: " + e.getMessage(), e);
            } catch (LinkageError e) {
                /*
                 * Not wrapped in ServiceConfigurationError when the provider class depends on a missing class.
                 * The iterator has already moved past the faulty provider, so the iteration can continue.
                 */
                warning(method, "Ignored a process " + kind + " which cannot be linked: " + e, e);
            }
        }
        return services;
    }

    /**
     * Logs a warning about a descriptor or registry which has been ignored.
     *
     * @param  method   name of the public method where the failure occurred.
     * @param  message  the warning message, including the name of the ignored service.
     * @param  error    the cause of the failure.
     */
    private static void warning(final String method, final String message, final Throwable error) {
        final LogRecord record = new LogRecord(Level.WARNING, message);
        record.setThrown(error);
        Logging.completeAndLog(LOGGER, ProcessFinder.class, method, record);
    }

    /**
     * Returns the process descriptor of the given name, regardless of its authority.
     * If many authorities provide a process of the given name, the first one found is returned.
     *
     * @param  name  {@linkplain Identifier#getCode() code} of the process descriptor identifier.
     * @return the process descriptor (never null).
     * @throws NoSuchIdentifierException if no registry has a descriptor of the given name.
     */
    public static ProcessDescriptor getProcessDescriptor(final String name) throws NoSuchIdentifierException {
        return getProcessDescriptor(null, name);
    }

    /**
     * Returns the process descriptor of the given name in the namespace of the given authority.
     * The registries are searched in the order of {@link #getAllRegistries()},
     * with {@link ProcessRegistry#getProcessDescriptor(String, String)}.
     *
     * @param  authority  authority of the process, or {@code null} or blank for searching in all authorities.
     * @param  name       {@linkplain Identifier#getCode() code} of the process descriptor identifier.
     * @return the process descriptor (never null).
     * @throws NoSuchIdentifierException if no registry has a descriptor for the given authority and name.
     */
    public static ProcessDescriptor getProcessDescriptor(final String authority, final String name) throws NoSuchIdentifierException {
        final String code = (authority != null && !authority.isBlank()) ? authority + ':' + name : name;

        for (final ProcessRegistry registry : getAllRegistries()) {
            try {
                return registry.getProcessDescriptor(authority, name);
            } catch (NoSuchIdentifierException e) {
                // Not in this registry, try the next one.
            } catch (RuntimeException e) {
                warning("getProcessDescriptor", "Ignored the process registry " + registry.getClass().getName()
                        + " because it failed during the search.", e);
            }
        }
        throw new NoSuchIdentifierException("No process for the given identifier.", code);
    }

    /**
     * Discards the cached registries and process descriptors.
     * Services will be searched again at the next call of a {@code ProcessFinder} method.
     */
    public static synchronized void scanForPlugins() {
        defaultRegistry = null;
        registries      = null;
    }
}
