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
package org.apache.sis.system;

import java.util.Arrays;
import java.util.EventListener;
import java.util.logging.Logger;
import org.apache.sis.util.ArraysExt;


/**
 * Listeners for changes in the Apache <abbr>SIS</abbr> system.
 * This listener is used only for rare events, such as modules loaded or unloaded from a web container such as Jakarta.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public abstract class SystemListener implements EventListener {
    /**
     * The logger for system events.
     */
    public static final Logger LOGGER = Logger.getLogger("org.apache.sis.system");

    /**
     * The listeners, or {@code null} if none.
     */
    private static SystemListener[] listeners;

    /**
     * Creates a new listener.
     */
    protected SystemListener() {
    }

    /**
     * Adds the given listener to the list of listeners to notify when a change occurs.
     * This method doesn't check if the given listener is already present in the array,
     * unless assertions are enabled.
     *
     * @param  listener  the listener to add. Cannot be {@code null}.
     */
    public static synchronized void add(final SystemListener listener) {
        assert (listener != null) && !ArraysExt.contains(listeners, listener);
        SystemListener[] list = listeners;
        if (list == null) {
            list = new SystemListener[1];
        } else {
            list = Arrays.copyOf(list, list.length + 1);
        }
        list[list.length - 1] = listener;
        listeners = list;
    }

    /**
     * Removes all occurrences (not just the first one) of the given listener.
     * Only one occurrence should exist, but this method check all of them as
     * a paranoiac check.`
     *
     * @param  listener  the listener to remove.
     */
    public static synchronized void remove(final SystemListener listener) {
        SystemListener[] list = listeners;
        if (list != null) {
            for (int i=list.length; --i>=0;) {
                if (list[i] == listener) {
                    list = ArraysExt.remove(list, i, 1);
                }
            }
            listeners = list;
        }
    }

    /**
     * Notifies all registered listeners that the module path may have changed.
     */
    @SuppressWarnings("ForLoopReplaceableByForEach")
    public static void fireClasspathChanged() {
        final SystemListener[] list;
        synchronized (SystemListener.class) {
            list = listeners;
        }
        if (list != null) {
            for (int i=0; i<list.length; i++) {
                list[i].classpathChanged();
            }
        }
    }

    /**
     * Invoked when the module path is likely to have changed.
     * When this method is invoked, any classes using {@link java.util.ServiceLoader} are advised to clear their cache.
     */
    protected abstract void classpathChanged();

    /**
     * Invoked when the database content changed.
     * When this method is invoked, EPSG and Citations database are advised to clear their cache.
     */
    protected void databaseChanged() {
    }
}
