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
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.api.AnariOO;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Parameter;

/**
 * Parameter of an ANARI object type, as described by the device introspection.
 * The list comes from the device, so it contains the parameters of its extensions and its
 * own parameters, not only the ones of the specification.
 *
 * Values are exchanged as text : one number per component separated by spaces, the string
 * itself for strings, {@code true} or {@code false} for booleans.
 *
 * @param name parameter name
 * @param type parameter type, the first one if the device accepts several types
 * @param description description given by the device, may be empty
 * @param defaultValue default value as text, null if the device does not give one
 * @param minimum minimum value as text, null if none
 * @param maximum maximum value as text, null if none
 * @param values accepted values of a string parameter, empty if any value is accepted
 * @param required true if the object can not be used without this parameter
 *
 * @author Johann Sorel
 */
public record AnariParameter(String name, DataType type, String description, String defaultValue,
        String minimum, String maximum, List<String> values, boolean required) {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.introspection");

    /** First code of the numeric types (ANARI_INT8), the codes below are objects, arrays and pointers. */
    private static final int FIRST_NUMERIC_CODE = 1000;

    /**
     * Query the parameters of an object type.
     *
     * @param device device to query, must be used from the rendering thread
     * @param objectType object type, for example {@link DataType#CAMERA} or {@link DataType#DEVICE}
     * @param subtype object subtype, null for types without subtypes like the device
     * @return parameters in the device order, empty if the device does not describe them
     */
    public static List<AnariParameter> query(Device device, DataType objectType, String subtype) {
        final List<AnariParameter> result = new ArrayList<>();
        final List<Parameter> parameters;
        try {
            final MemorySegment list = device.getObjectInfo(objectType, subtype, "parameter", DataType.PARAMETER_LIST);
            if (AnariOO.isNull(list)) return result;
            parameters = Parameter.toList(list);
        } catch (Throwable ex) {
            LOGGER.log(Level.FINE, "No parameter information for " + objectType + " " + subtype, ex);
            return result;
        }
        for (Parameter p : parameters) {
            final String name = p.getName();
            final DataType type;
            try {
                type = p.getType();
            } catch (IllegalArgumentException ex) {
                //type unknown to the binding, it could not be edited anyway
                continue;
            }
            final String description = AnariOO.toString(info(device, objectType, subtype, name, type, "description", DataType.STRING));
            final MemorySegment requiredInfo = info(device, objectType, subtype, name, type, "required", DataType.BOOL);
            final boolean required = !AnariOO.isNull(requiredInfo) && requiredInfo.reinterpret(1).get(ValueLayout.JAVA_BYTE, 0) != 0;
            List<String> values = List.of();
            if (type == DataType.STRING) {
                final List<String> list = AnariOO.fromNullTerminatedStrings(
                        info(device, objectType, subtype, name, type, "value", DataType.STRING_LIST));
                if (list != null) values = List.copyOf(list);
            }
            result.add(new AnariParameter(name, type, description == null ? "" : description,
                    read(info(device, objectType, subtype, name, type, "default", type), type),
                    read(info(device, objectType, subtype, name, type, "minimum", type), type),
                    read(info(device, objectType, subtype, name, type, "maximum", type), type),
                    values, required));
        }
        return result;
    }

    private static MemorySegment info(Device device, DataType objectType, String subtype,
            String name, DataType type, String infoName, DataType infoType) {
        try {
            return device.getParameterInfo(objectType, subtype, name, type, infoName, infoType);
        } catch (Throwable ex) {
            return MemorySegment.NULL;
        }
    }

    /**
     * @return true if values of this parameter can be written as text
     */
    public boolean isEditable() {
        return isEditable(type);
    }

    static boolean isEditable(DataType type) {
        if (type == DataType.BOOL || type == DataType.STRING) return true;
        if (type.code < FIRST_NUMERIC_CODE) return false;
        final Class<?> c = type.primitiveClass;
        return c == byte.class || c == short.class || c == int.class || c == long.class
            || c == float.class || c == double.class;
    }

    private static boolean isUnsigned(DataType type) {
        return type.name().startsWith("U");
    }

    /**
     * Read a value returned by the device.
     *
     * @return the value as text, null if the pointer is null or the type can not be written as text
     */
    static String read(MemorySegment value, DataType type) {
        if (AnariOO.isNull(value) || !isEditable(type)) return null;
        if (type == DataType.STRING) return AnariOO.toString(value);
        //booleans are one byte in the specification, the low byte also works if a device uses 4 bytes
        if (type == DataType.BOOL) return value.reinterpret(1).get(ValueLayout.JAVA_BYTE, 0) != 0 ? "true" : "false";
        final MemorySegment data = value.reinterpret(type.byteSize);
        final Class<?> c = type.primitiveClass;
        final boolean unsigned = isUnsigned(type);
        final StringBuilder text = new StringBuilder();
        for (int i = 0; i < type.nbComponent; i++) {
            if (i > 0) text.append(' ');
            if (c == byte.class) {
                final byte v = data.getAtIndex(ValueLayout.JAVA_BYTE, i);
                text.append(unsigned ? Byte.toUnsignedInt(v) : v);
            } else if (c == short.class) {
                final short v = data.getAtIndex(ValueLayout.JAVA_SHORT, i);
                text.append(unsigned ? Short.toUnsignedInt(v) : v);
            } else if (c == int.class) {
                final int v = data.getAtIndex(ValueLayout.JAVA_INT, i);
                text.append(unsigned ? Integer.toUnsignedString(v) : Integer.toString(v));
            } else if (c == long.class) {
                final long v = data.getAtIndex(ValueLayout.JAVA_LONG, i);
                text.append(unsigned ? Long.toUnsignedString(v) : Long.toString(v));
            } else if (c == float.class) {
                text.append(data.getAtIndex(ValueLayout.JAVA_FLOAT, i));
            } else {
                text.append(data.getAtIndex(ValueLayout.JAVA_DOUBLE, i));
            }
        }
        return text.toString();
    }

    /**
     * Check a value written as text, including the {@linkplain #minimum() minimum} and {@linkplain #maximum() maximum}.
     *
     * @throws IllegalArgumentException if the text is not a valid value for this parameter
     */
    public void validate(String text) {
        try (Arena arena = Arena.ofConfined()) {
            write(text, type, arena);
        }
        if (type == DataType.STRING || type == DataType.BOOL) return;
        final double[] values = components(text);
        final double[] lower = components(minimum);
        final double[] upper = components(maximum);
        for (int i = 0; i < values.length; i++) {
            if (lower != null && values[i] < lower[i]) {
                throw new IllegalArgumentException("Below the minimum " + minimum + " : " + text.strip());
            }
            if (upper != null && values[i] > upper[i]) {
                throw new IllegalArgumentException("Above the maximum " + maximum + " : " + text.strip());
            }
        }
    }

    /**
     * Same parameter with a range, for the bounds which are missing.
     * A bound which does not have one number for each component of the type is ignored.
     *
     * @param lower minimum to use if this parameter has none, null if none
     * @param upper maximum to use if this parameter has none, null if none
     * @return a parameter with the range, or this parameter if unchanged
     */
    public AnariParameter withRange(String lower, String upper) {
        final String min = (minimum == null && components(lower) != null) ? lower : minimum;
        final String max = (maximum == null && components(upper) != null) ? upper : maximum;
        if (min == minimum && max == maximum) return this;
        return new AnariParameter(name, type, description, defaultValue, min, max, values, required);
    }

    /**
     * Read the numbers of a value of this parameter.
     *
     * @return one number for each component, or null if the text is null or is not a number of each component
     */
    private double[] components(String text) {
        if (text == null || !isEditable() || type == DataType.STRING || type == DataType.BOOL) return null;
        final String[] parts = text.strip().split("[\\s,;]+");
        if (parts.length != type.nbComponent) return null;
        final double[] values = new double[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                values[i] = Double.parseDouble(parts[i]);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return values;
    }

    /**
     * Convert a value written as text to the memory given to the device.
     *
     * @throws IllegalArgumentException if the text is not a valid value of the type
     */
    static MemorySegment write(String text, DataType type, Arena arena) {
        if (!isEditable(type)) throw new IllegalArgumentException(type + " values can not be edited");
        if (type == DataType.STRING) return arena.allocateFrom(text);
        if (type == DataType.BOOL) {
            final String t = text.strip().toLowerCase(Locale.ROOT);
            if (!t.equals("true") && !t.equals("false")) throw new IllegalArgumentException("true or false expected");
            return arena.allocateFrom(ValueLayout.JAVA_INT, t.equals("true") ? 1 : 0);
        }
        final String[] parts = text.strip().split("[\\s,;]+");
        if (parts.length != type.nbComponent) {
            throw new IllegalArgumentException(type.nbComponent + " value(s) expected, found " + parts.length);
        }
        final MemorySegment data = arena.allocate(type.byteSize, 8);
        final Class<?> c = type.primitiveClass;
        final boolean unsigned = isUnsigned(type);
        for (int i = 0; i < parts.length; i++) {
            final String p = parts[i];
            if (c == byte.class) {
                final int v = Integer.parseInt(p);
                if (v < (unsigned ? 0 : Byte.MIN_VALUE) || v > (unsigned ? 0xFF : Byte.MAX_VALUE)) throw new NumberFormatException("Out of range : " + p);
                data.setAtIndex(ValueLayout.JAVA_BYTE, i, (byte) v);
            } else if (c == short.class) {
                final int v = Integer.parseInt(p);
                if (v < (unsigned ? 0 : Short.MIN_VALUE) || v > (unsigned ? 0xFFFF : Short.MAX_VALUE)) throw new NumberFormatException("Out of range : " + p);
                data.setAtIndex(ValueLayout.JAVA_SHORT, i, (short) v);
            } else if (c == int.class) {
                data.setAtIndex(ValueLayout.JAVA_INT, i, unsigned ? Integer.parseUnsignedInt(p) : Integer.parseInt(p));
            } else if (c == long.class) {
                data.setAtIndex(ValueLayout.JAVA_LONG, i, unsigned ? Long.parseUnsignedLong(p) : Long.parseLong(p));
            } else if (c == float.class) {
                data.setAtIndex(ValueLayout.JAVA_FLOAT, i, Float.parseFloat(p));
            } else {
                data.setAtIndex(ValueLayout.JAVA_DOUBLE, i, Double.parseDouble(p));
            }
        }
        return data;
    }
}
