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
package org.apache.sis.anari.introspection;

import java.lang.foreign.Arena;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.api.DataType;

/**
 * Parameter values chosen by the user for an ANARI object, replacing the default values
 * and the values set by the application. Edited from the JavaFX thread, applied on the rendering thread.
 *
 * @author Johann Sorel
 */
public final class ParameterOverrides {

    /** Key of the problems which are about the object, not about one of its parameters. */
    public static final String OBJECT_PROBLEM = "";

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.introspection");

    private record Value(DataType type, String text) {}

    private final Map<String, Value> values = new LinkedHashMap<>();
    /** Problems reported by the device, keyed by parameter name or {@link #OBJECT_PROBLEM}. */
    private final Map<String, String> problems = new LinkedHashMap<>();
    /** Called after a change of the problems, null if none. */
    private Runnable problemListener;
    /** Parameters removed since the last application, to unset on the object. */
    private final Set<String> removed = new LinkedHashSet<>();
    private boolean changed;

    /**
     * Set the value of a parameter.
     *
     * @param text value as text, see {@link AnariParameter}
     */
    public void set(String name, DataType type, String text) {
        final boolean solved;
        synchronized (this) {
            values.put(name, new Value(type, text));
            removed.remove(name);
            changed = true;
            solved = problems.remove(name) != null;
        }
        if (solved) notifyProblems();
    }

    /**
     * Remove the value of a parameter, the object uses again its default or the application value.
     */
    public void remove(String name) {
        final boolean solved;
        synchronized (this) {
            if (values.remove(name) != null) {
                removed.add(name);
                changed = true;
            }
            solved = problems.remove(name) != null;
        }
        if (solved) notifyProblems();
    }

    /**
     * @return the value of a parameter as text, null if not set
     */
    public synchronized String get(String name) {
        final Value value = values.get(name);
        return value == null ? null : value.text;
    }

    /**
     * Get the value of a parameter accepting several types.
     *
     * @return the value as text, null if not set or if set with another type
     */
    public synchronized String get(String name, DataType type) {
        final Value value = values.get(name);
        return (value == null || value.type != type) ? null : value.text;
    }

    /**
     * @return true if values were set or removed since the last application
     */
    public synchronized boolean hasChanges() {
        return changed;
    }

    /**
     * Remove all values, without unsetting them on the object : used when the object is replaced.
     */
    public void clear() {
        final boolean solved;
        synchronized (this) {
            values.clear();
            removed.clear();
            changed = false;
            solved = !problems.isEmpty();
            problems.clear();
        }
        if (solved) notifyProblems();
    }

    /**
     * Record a problem reported by the device, replacing the previous problem of the same parameter.
     * The problem of a parameter is removed when its value is set or removed. Can be called from any thread.
     *
     * @param name name of the parameter, or {@link #OBJECT_PROBLEM} for a problem about the object
     * @param message description of the problem
     */
    public void reportProblem(String name, String message) {
        final boolean added;
        synchronized (this) {
            added = !message.equals(problems.put(name, message));
        }
        if (added) notifyProblems();
    }

    /**
     * Remove the problem of a parameter, or of the object for {@link #OBJECT_PROBLEM}.
     */
    void clearProblem(String name) {
        final boolean solved;
        synchronized (this) {
            solved = problems.remove(name) != null;
        }
        if (solved) notifyProblems();
    }

    /**
     * @return problems reported by the device, keyed by parameter name or {@link #OBJECT_PROBLEM}
     */
    public synchronized Map<String, String> getProblems() {
        return Map.copyOf(problems);
    }

    /**
     * Set the code called after each change of the problems, replacing the previous one.
     * It may be called from the rendering thread or the threads of the device, and must return quickly.
     *
     * @param listener called after a change of the problems, null for none
     */
    public synchronized void setProblemListener(Runnable listener) {
        problemListener = listener;
    }

    private void notifyProblems() {
        final Runnable listener;
        synchronized (this) {
            listener = problemListener;
        }
        if (listener != null) listener.run();
    }

    /**
     * Apply the changes since the last application on the object, or all values if {@code all} is true.
     * The values removed by the user are unset, then the application sets its own values, then the values
     * of the user replace them. The caller commits the object. Must be called on the rendering thread.
     *
     * @param object object to change
     * @param all true to set all values, for a new object or when the values of the application changed
     * @param application sets the values of the application on the object, null if it has none
     * @return true if the object must be committed
     * @throws Throwable if the application failed to set its values
     */
    public boolean apply(org.apache.sis.anari.api.Object<?> object, boolean all, ParameterSetter application)
            throws Throwable
    {
        final boolean failed;
        synchronized (this) {
            if (!all && !changed) return false;
            final Map<String, String> failures = new LinkedHashMap<>();
            for (String name : removed) {
                try {
                    object.unset(name);
                } catch (Throwable ex) {
                    LOGGER.log(Level.WARNING, "Failed to unset parameter " + name, ex);
                    failures.put(name, "The device failed to unset the value : " + ex.getMessage());
                }
            }
            removed.clear();
            changed = false;
            if (application != null) application.set();
            try (Arena arena = Arena.ofConfined()) {
                for (Map.Entry<String, Value> entry : values.entrySet()) {
                    final Value value = entry.getValue();
                    try {
                        object.set(entry.getKey(), value.type, AnariParameter.write(value.text, value.type, arena));
                    } catch (Throwable ex) {
                        LOGGER.log(Level.WARNING, "Failed to set parameter " + entry.getKey() + " to " + value.text, ex);
                        failures.put(entry.getKey(), "The device refused the value : " + ex.getMessage());
                    }
                }
            }
            failed = !failures.isEmpty();
            problems.putAll(failures);
        }
        if (failed) notifyProblems();
        return true;
    }

    /**
     * Sets the parameter values of the application on an object.
     */
    @FunctionalInterface
    public interface ParameterSetter {
        void set() throws Throwable;
    }
}
