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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Severity;
import org.apache.sis.anari.api.StatusCallback;
import org.apache.sis.anari.api.StatusCode;

/**
 * Subtype and parameter values chosen by the user for an ANARI object. An editor changes them from
 * any thread, the code owning the object applies them on the rendering thread :
 *
 * {@snippet lang="java" :
 *     settings.initialize(device);                 // When a device is created.
 *     Renderer renderer = device.newRenderer(settings.getSubtype());
 *     // At each frame, replace the object if getSubtype() changed, then:
 *     if (settings.apply(renderer, false, () -> renderer.setBackground(0, 0, 0, 1))) renderer.commit();
 *     }
 *
 * @author Johann Sorel
 */
public final class ObjectSettings {

    /** Words between quotes in a message of the device, usually the name of a parameter. */
    private static final Pattern QUOTED = Pattern.compile("'([^'\\s]+)'|\"([^\"\\s]+)\"");

    /** Severity of the messages recorded as problems. */
    private static final Set<Severity> PROBLEMS = Set.of(Severity.FATAL_ERROR, Severity.ERROR, Severity.WARNING);

    private final DataType type;
    private final String defaultSubtype;
    private final boolean selectable;
    private final Set<String> managed;
    private final ParameterOverrides parameters = new ParameterOverrides();
    /** Subtype chosen by the user, selected again on each device having it. Null if none. */
    private String preferred;
    private String subtype;
    /** Device given to {@link #initialize(Device)}, null if none. */
    private volatile Device device;
    /** Address of the object given to {@link #apply apply}, 0 if none. */
    private volatile long objectAddress;
    private final StatusCallback messages = new MessageListener();

    private ObjectSettings(DataType type, String subtype, boolean selectable, String... managed) {
        this.type = type;
        this.defaultSubtype = subtype;
        this.subtype = subtype;
        this.selectable = selectable;
        this.managed = Set.of(managed);
    }

    /**
     * Create settings for an object which is replaced when the user selects another subtype.
     *
     * @param type object type, for example {@link DataType#RENDERER}
     * @param defaultSubtype subtype used when the user did not choose one, or if the device does not have it
     * @param managed names of the parameters set by the application
     */
    public static ObjectSettings selectable(DataType type, String defaultSubtype, String... managed) {
        return new ObjectSettings(type, defaultSubtype, true, managed);
    }

    /**
     * Create settings for an object whose subtype can not be changed.
     *
     * @param type object type, for example {@link DataType#MATERIAL}
     * @param subtype object subtype, null for types without subtypes like the device
     * @param managed names of the parameters set by the application
     */
    public static ObjectSettings fixed(DataType type, String subtype, String... managed) {
        return new ObjectSettings(type, subtype, false, managed);
    }

    /**
     * @return type of the edited object
     */
    public DataType getType() {
        return type;
    }

    /**
     * @return true if the user can select another subtype
     */
    public boolean isSelectable() {
        return selectable;
    }

    /**
     * @return names of the parameters set by the application, the values of the user replace them
     */
    public Set<String> getManagedParameters() {
        return managed;
    }

    /**
     * @return parameter values chosen by the user
     */
    public ParameterOverrides getParameters() {
        return parameters;
    }

    /**
     * @return subtype to create, null for types without subtypes
     */
    public synchronized String getSubtype() {
        return subtype;
    }

    /**
     * Select the subtype. The parameter values are removed, they do not apply to another object.
     *
     * @throws IllegalStateException if the subtype can not be changed
     */
    public synchronized void setSubtype(String name) {
        if (!selectable) throw new IllegalStateException("The subtype of this " + type + " is fixed");
        preferred = name;
        if (!name.equals(subtype)) {
            parameters.clear();
            subtype = name;
        }
    }

    /**
     * Prepare the settings for a new device, must be called on the rendering thread before creating the object.
     * The parameter values are removed since each device has its own parameters. The subtype chosen by
     * the user is kept if the device has it, otherwise the default one is used.
     */
    public void initialize(Device device) {
        attach(device);
        initialize(selectable ? DeviceDescription.querySubtypes(device, type) : List.of());
    }

    /**
     * Listen to the messages of a new device, see {@link ParameterOverrides#getProblems()}.
     */
    private synchronized void attach(Device device) {
        final Device old = this.device;
        if (old != null) old.removeStatusListener(messages);
        this.device = device;
        objectAddress = 0;
        device.addStatusListener(messages);
    }

    /**
     * @param subtypes subtypes of the new device
     */
    synchronized void initialize(List<String> subtypes) {
        parameters.clear();
        subtype = (preferred != null && subtypes.contains(preferred)) ? preferred : defaultSubtype;
    }

    /**
     * Set the parameter values on the object, must be called on the rendering thread. The caller commits the object.
     *
     * @param object object to change
     * @param all true to set all values, for a new object or when the values of the application changed,
     *        false to do nothing if the user changed nothing since the last call
     * @param application sets the {@linkplain #getManagedParameters() managed parameters} on the object
     *        before the values of the user replace them, null if there is none
     * @return true if the object must be committed
     * @throws Throwable if the application failed to set its values
     */
    public boolean apply(org.apache.sis.anari.api.Object<?> object, boolean all, ParameterOverrides.ParameterSetter application)
            throws Throwable
    {
        final long address = object.getPointer().address();
        if (address != objectAddress) {
            objectAddress = address;
            parameters.clearProblem(ParameterOverrides.OBJECT_PROBLEM);
        }
        return parameters.apply(object, all, application);
    }

    /**
     * Words between quotes in a message, which are usually names of parameters.
     */
    static List<String> quotedWords(String message) {
        final List<String> words = new ArrayList<>();
        final Matcher matcher = QUOTED.matcher(message);
        while (matcher.find()) {
            words.add(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
        }
        return words;
    }

    /**
     * Records the warnings and errors of the device about the edited object as problems of the parameters
     * whose names are quoted in the message, or as a problem of the object if the message quotes no word.
     */
    private final class MessageListener extends StatusCallback {
        @Override
        public void report(Device source, org.apache.sis.anari.api.Object object, DataType sourceType,
                Severity severity, StatusCode code, String message)
        {
            final Device current = device;
            final long address = objectAddress;
            if (!PROBLEMS.contains(severity) || current == null || address == 0
                    || source.getPointer().address() != current.getPointer().address()
                    || object.getPointer().address() != address) {
                return;
            }
            final List<String> words = quotedWords(message);
            if (words.isEmpty()) {
                parameters.reportProblem(ParameterOverrides.OBJECT_PROBLEM, message);
            } else {
                for (String word : words) {
                    parameters.reportProblem(word, message);
                }
            }
        }
    }
}
