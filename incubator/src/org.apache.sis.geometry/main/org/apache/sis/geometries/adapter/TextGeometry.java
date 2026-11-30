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
package org.apache.sis.geometries.adapter;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.sis.maths.Array;
import org.apache.sis.maths.DataType;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.maths.SampleSystem;
import org.apache.sis.util.StringBuilders;


/**
 * Structure of a geometry in Well-Known Text 3, independent of its type.
 * This class parses and writes the syntax of the format, and {@link WellKnownText3} gives a meaning to each type.
 *
 * <ul>
 *   <li>Each group is stored in one array, a split group included. The array has the type of the column:
 *       {@code u64} values are stored as their bit pattern in a signed array, and booleans as unsigned bytes.</li>
 *   <li>The arrays hold the stored values, constants included: {@link #values(Group, Array, int)} gives the actual values.</li>
 *   <li>The vertex groups and the properties include the inherited ones, which come first and are not written.</li>
 *   <li>The layout of each type is not checked.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see "WellKnownText3.adoc section 8"
 */
final class TextGeometry {
    /**
     * Name of the group of the positions.
     */
    static final String POSITION = "P";

    /**
     * The vertex group of a geometry with vertices which declares none.
     */
    static final Group DEFAULT_POSITION = new Group(POSITION, false, 2, "f64");

    /**
     * Pattern of group names and property keys.
     */
    static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * Types whose body is a member list, which have no implicit position group.
     */
    private static final Set<String> MEMBER_LISTS = Set.of("COLLECTION", "COMPOUNDCURVE", "CURVEPOLYGON",
            "SOLID", "OFFSETCURVE", "PRODUCTCURVE", "FRUSTUM", "PRISM");

    /**
     * Pattern of integer numbers.
     */
    private static final Pattern INTEGER = Pattern.compile("[+-]?[0-9]+");

    /**
     * Pattern of integer and float numbers.
     */
    private static final Pattern FLOAT = Pattern.compile("[+-]?[0-9]+(\\.[0-9]+)?([eE][+-]?[0-9]+)?");

    /**
     * Pattern of the number of components of a group, followed by the optional column type.
     */
    private static final Pattern GROUP_SIZE = Pattern.compile("([1-9][0-9]*)(f32|f64|i8|i16|i32|i64|u8|u16|u32|u64|b)?");

    /**
     * Pattern of component indexes in property targets.
     */
    private static final Pattern INDEX = Pattern.compile("0|[1-9][0-9]*");

    /**
     * A group of components declared in the schema.
     *
     * @param name   the group name.
     * @param split  whether each component has its own table.
     * @param size   the number of components.
     * @param type   the column type, such as {@code "f64"}.
     */
    record Group(String name, boolean split, int size, String type) {
        /**
         * Returns the number of tables of this group.
         */
        int tableCount() {
            return split ? size : 1;
        }

        /**
         * Returns whether the column type is a floating-point type.
         */
        boolean isFloat() {
            return type.charAt(0) == 'f';
        }

        /**
         * Returns whether the column type is a 64 bits integer, whose values are read as {@code long}.
         */
        boolean isLong() {
            return type.equals("i64") || type.equals("u64");
        }

        /**
         * Returns the data type of the arrays of this group.
         * {@code u64} values are stored as their bit pattern, and booleans as 0 or 1.
         */
        DataType dataType() {
            return switch (type) {
                case "f64"     -> DataType.DOUBLE;
                case "f32"     -> DataType.FLOAT;
                case "i8"      -> DataType.BYTE;
                case "u8", "b" -> DataType.UBYTE;
                case "i16"     -> DataType.SHORT;
                case "u16"     -> DataType.USHORT;
                case "i32"     -> DataType.INT;
                case "u32"     -> DataType.UINT;
                default        -> DataType.LONG;
            };
        }

        /**
         * Returns the column type of a data type.
         *
         * @throws IllegalArgumentException if no column type stores the data type.
         */
        static String columnType(final DataType type) {
            return switch (type) {
                case DOUBLE -> "f64";
                case FLOAT  -> "f32";
                case BYTE   -> "i8";
                case UBYTE  -> "u8";
                case SHORT  -> "i16";
                case USHORT -> "u16";
                case INT    -> "i32";
                case UINT   -> "u32";
                case LONG   -> "i64";
                default     -> throw new IllegalArgumentException("Unsupported data type: " + type + '.');
            };
        }

        /**
         * Creates an array of this group from values stored as {@code long},
         * which are the bit patterns of {@code double} values in floating-point columns.
         */
        Array toArray(final long[] values) {
            final SampleSystem system = SampleSystem.ofSize(size);
            final Array array;
            if (isFloat()) {
                final double[] doubles = new double[values.length];
                for (int i = 0; i < values.length; i++) {
                    doubles[i] = Double.longBitsToDouble(values[i]);
                }
                array = NDArrays.of(system, doubles);
            } else {
                array = NDArrays.of(system, values);
            }
            final DataType dataType = dataType();
            return (array.getDataType() == dataType) ? array : array.retype(dataType);
        }

        @Override
        public String toString() {
            return name + (split ? '/' : ':') + size + ("f64".equals(type) ? "" : type);
        }
    }

    /**
     * A property {@code target:key=value}.
     *
     * @param target  a group name, optionally followed by a dot and a component index.
     * @param key     the property key.
     * @param value   a {@link Long}, {@link Double}, {@link String} or {@link Boolean}.
     */
    record Property(String target, String key, Object value) {
        /**
         * Returns the name of the target group.
         */
        String group() {
            final int dot = target.indexOf('.');
            return (dot < 0) ? target : target.substring(0, dot);
        }
    }

    /**
     * An item of a body: a vertex list, a parenthesized list or a member geometry.
     * Exactly one component is non-null.
     *
     * @param arrays    the arrays of a vertex list, one per vertex group.
     * @param children  the items of a parenthesized list.
     * @param geometry  a member geometry.
     */
    record Node(List<Array> arrays, List<Node> children, TextGeometry geometry) {
    }

    /**
     * The type name, without the {@code G_} prefix.
     */
    final String type;

    /**
     * The word after the type keyword, or {@code null}.
     */
    final String qualifier;

    /**
     * The effective vertex groups, the inherited ones first.
     */
    final List<Group> vertexGroups = new ArrayList<>();

    /**
     * Number of inherited groups at the beginning of {@link #vertexGroups}.
     */
    int inheritedGroups;

    /**
     * The geometry groups.
     */
    final List<Group> geometryGroups = new ArrayList<>();

    /**
     * The effective properties, the inherited ones first.
     */
    final List<Property> properties = new ArrayList<>();

    /**
     * Number of inherited properties at the beginning of {@link #properties}.
     */
    int inheritedProperties;

    /**
     * The body, or {@code null} for an empty geometry.
     */
    Node body;

    /**
     * The arrays of the geometry groups.
     */
    final List<Array> geometryArrays = new ArrayList<>();

    /**
     * Creates a geometry with no group, no property and no body.
     */
    TextGeometry(final String type, final String qualifier) {
        this.type = type;
        this.qualifier = qualifier;
    }

    /**
     * Parses all the geometries of a document.
     *
     * @throws IllegalArgumentException if the text does not follow the syntax of the format.
     */
    static List<TextGeometry> parse(final String text) {
        final Parser parser = new Parser(text);
        final List<TextGeometry> geometries = new ArrayList<>();
        do {
            geometries.add(parser.geometry(null));
        } while (!parser.atEnd());
        return geometries;
    }

    /**
     * Returns whether the body of this geometry is a member list.
     */
    boolean isMemberList() {
        return MEMBER_LISTS.contains(type) && !("COLLECTION".equals(type) && "POINT".equals(qualifier));
    }

    /**
     * Returns whether this geometry has a vertex group of the given name.
     */
    boolean hasVertexGroup(final String name) {
        return vertexGroups.stream().anyMatch((group) -> group.name.equals(name));
    }

    /**
     * Returns the vertex or geometry group of the given name, or {@code null}.
     */
    Group group(final String name) {
        for (final Group group : vertexGroups) {
            if (group.name.equals(name)) return group;
        }
        for (final Group group : geometryGroups) {
            if (group.name.equals(name)) return group;
        }
        return null;
    }

    /**
     * Returns the stored values of a geometry group, or {@code null} if the schema does not declare it.
     */
    Array geometryArray(final String name) {
        for (int i = 0; i < geometryGroups.size(); i++) {
            if (geometryGroups.get(i).name.equals(name)) return geometryArrays.get(i);
        }
        return null;
    }

    /**
     * Returns the value of a property for a component, or the value for its group, or {@code null}.
     */
    Object property(final String group, final int component, final String key) {
        final String target = group + '.' + component;
        Object value = null;
        for (final Property property : properties) {
            if (property.key.equals(key)) {
                if (property.target.equals(target)) return property.value;
                if (property.target.equals(group)) value = property.value;
            }
        }
        return value;
    }

    /**
     * Adds a property after checking its target, the kind of a well-known value, and the conflicts.
     *
     * @see "WellKnownText3.adoc section 6"
     */
    void addProperty(final Property property) {
        final Group group = group(property.group());
        final String target = property.target;
        if (group == null || (!target.equals(group.name) && Integer.parseInt(target.substring(target.indexOf('.') + 1)) >= group.size)) {
            throw new IllegalArgumentException("Unknown property target: " + target);
        }
        final boolean valid = switch (property.key) {
            case "crs", "unit", "epoch", "name", "description" -> property.value instanceof String;
            case "scale", "offset" -> property.value instanceof Number;
            case "normalized" -> property.value instanceof Boolean;
            default -> true;
        };
        if (!valid) {
            throw new IllegalArgumentException("Invalid value for " + target + ':' + property.key + ": " + property.value);
        }
        for (int i = 0; i < properties.size(); i++) {
            final Property p = properties.get(i);
            if (p.key.equals(property.key) && (p.target.equals(target) || (i < inheritedProperties && p.group().equals(group.name)))) {
                throw new IllegalArgumentException("Property " + property.key + " is already defined on " + p.target);
            }
        }
        properties.add(property);
    }

    /**
     * Returns the actual values of a group: the stored values with the {@code scale}, {@code offset}
     * and {@code normalized} properties applied, and a constant repeated to {@code n} tuples.
     * The values are {@code double} when one of these properties applies, and of the column type otherwise.
     *
     * @see "WellKnownText3.adoc section 5.3"
     * @see "WellKnownText3.adoc section 6.3"
     */
    Array values(final Group group, final Array stored, final int n) {
        final int k = group.size;
        final double[] scale = new double[k], offset = new double[k], max = new double[k];
        boolean transformed = false;
        for (int c = 0; c < k; c++) {
            final Object s = property(group.name, c, "scale");
            final Object o = property(group.name, c, "offset");
            scale[c]  = (s != null) ? ((Number) s).doubleValue() : 1;
            offset[c] = (o != null) ? ((Number) o).doubleValue() : 0;
            max[c]    = Boolean.TRUE.equals(property(group.name, c, "normalized")) ? maximum(group.type) : 0;
            transformed |= (s != null || o != null || max[c] != 0);
        }
        final int length = Math.toIntExact(stored.getLength());
        if (!transformed) {
            if (length == n) {
                return stored;
            }
            final Array expanded = NDArrays.of(stored.getSampleSystem(), stored.getDataType(), n);
            for (int i = 0; i < n; i++) {
                expanded.set(i, stored, 0, 1);
            }
            return expanded;
        }
        final double[] doubles = stored.toArrayDouble();
        final double[] values = new double[n * k];
        for (int i = 0; i < values.length; i++) {
            final int c = i % k;
            double v = doubles[(length == 1) ? c : i];
            if (max[c] != 0) {
                v = Math.max(v / max[c], -1);
            }
            values[i] = v * scale[c] + offset[c];
        }
        return NDArrays.of(SampleSystem.ofSize(k), values);
    }

    /**
     * Returns the largest value of an integer column type, which normalized values are divided by.
     */
    private static double maximum(final String type) {
        final char kind = type.charAt(0);
        if (kind != 'i' && kind != 'u') {
            throw new IllegalArgumentException("Only integer columns can be normalized.");
        }
        return Math.pow(2, Integer.parseInt(type.substring(1)) - (kind == 'i' ? 1 : 0)) - 1;
    }

    /**
     * Returns the text of this geometry.
     */
    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();
        write(sb);
        return sb.toString();
    }

    /**
     * Appends the text of this geometry. The schema is omitted when it is the implicit {@code <P:2>}.
     */
    void write(final StringBuilder sb) {
        sb.append("G_").append(type);
        if (qualifier != null) {
            sb.append(' ').append(qualifier);
        }
        final List<Group> own = vertexGroups.subList(inheritedGroups, vertexGroups.size());
        final boolean implicit = inheritedGroups == 0 && !isMemberList() && own.equals(List.of(DEFAULT_POSITION));
        if (!geometryGroups.isEmpty() || !(own.isEmpty() || implicit)) {
            sb.append(" <");
            join(sb, own);
            if (!geometryGroups.isEmpty()) {
                sb.append(own.isEmpty() ? ";" : " ; ");
                join(sb, geometryGroups);
            }
            sb.append('>');
        }
        final List<Property> ownProperties = properties.subList(inheritedProperties, properties.size());
        if (!ownProperties.isEmpty()) {
            sb.append(" {");
            for (int i = 0; i < ownProperties.size(); i++) {
                final Property p = ownProperties.get(i);
                if (i != 0) sb.append(", ");
                sb.append(p.target).append(':').append(p.key).append('=');
                if (p.value instanceof String s) {
                    writeString(sb, s);
                } else {
                    sb.append(p.value);
                }
            }
            sb.append('}');
        }
        sb.append(' ');
        if (body == null) {
            sb.append("EMPTY");
            return;
        }
        write(sb, body);
        if (!geometryArrays.isEmpty()) {
            sb.append(' ');
            writeArrays(sb, geometryGroups, geometryArrays);
        }
    }

    /**
     * Appends an item of the body.
     */
    private void write(final StringBuilder sb, final Node node) {
        if (node.geometry != null) {
            node.geometry.write(sb);
        } else if (node.arrays != null) {
            writeArrays(sb, vertexGroups, node.arrays);
        } else {
            sb.append('(');
            for (int i = 0; i < node.children.size(); i++) {
                if (i != 0) sb.append(", ");
                write(sb, node.children.get(i));
            }
            sb.append(')');
        }
    }

    /**
     * Appends the groups of a schema part, separated by commas.
     */
    private static void join(final StringBuilder sb, final List<Group> groups) {
        for (int i = 0; i < groups.size(); i++) {
            if (i != 0) sb.append(", ");
            sb.append(groups.get(i));
        }
    }

    /**
     * Appends the tables of the given groups: one table per group, or one per component for a split group.
     */
    private static void writeArrays(final StringBuilder sb, final List<Group> groups, final List<Array> arrays) {
        for (int g = 0; g < groups.size(); g++) {
            final Group group = groups.get(g);
            final Array array = arrays.get(g);
            final long[] longs = group.isLong() ? array.toArrayLong() : null;
            final double[] doubles = group.isLong() ? null : array.toArrayDouble();
            final int n = Math.toIntExact(array.getLength());
            final int width = group.split ? 1 : group.size;
            for (int t = 0; t < group.tableCount(); t++) {
                sb.append((g == 0 && t == 0) ? "[" : " [");
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < width; j++) {
                        if (i != 0 || j != 0) sb.append(j == 0 ? ", " : " ");
                        final int index = i * group.size + (group.split ? t : j);
                        if (longs != null) {
                            sb.append(group.type.equals("u64") ? Long.toUnsignedString(longs[index]) : Long.toString(longs[index]));
                        } else {
                            writeValue(sb, group.type, doubles[index]);
                        }
                    }
                }
                sb.append(']');
            }
        }
    }

    /**
     * Appends a value of a column of the given type, other than a 64 bits integer.
     */
    private static void writeValue(final StringBuilder sb, final String type, final double value) {
        if (type.equals("b")) {
            sb.append(value != 0 ? 'T' : 'F');
        } else if (Double.isNaN(value)) {
            sb.append("nan");
        } else if (Double.isInfinite(value)) {
            sb.append(value > 0 ? "inf" : "-inf");
        } else if (type.charAt(0) != 'f') {
            sb.append((long) value);
        } else {
            sb.append(type.equals("f32") ? Float.toString((float) value) : Double.toString(value));
            StringBuilders.trimFractionalPart(sb);
        }
    }

    /**
     * Appends a quoted string with its escapes.
     */
    private static void writeString(final StringBuilder sb, final String value) {
        sb.append('\'');
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            switch (c) {
                case '\'' -> sb.append("\\'");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default   -> {
                    if (c < ' ') sb.append("\\u").append(HexFormat.of().toHexDigits(c));
                    else sb.append(c);
                }
            }
        }
        sb.append('\'');
    }

    /**
     * Recursive descent parser of the grammar.
     * One instance parses one text.
     *
     * @see "WellKnownText3.adoc section 8"
     */
    private static final class Parser {
        /**
         * The text being parsed.
         */
        private final String text;

        /**
         * Index of the next character to read.
         */
        private int pos;

        /**
         * Creates a parser for the given text.
         */
        Parser(final String text) {
            this.text = text;
        }

        /**
         * Returns whether only whitespace remains.
         */
        boolean atEnd() {
            skipSpaces();
            return pos >= text.length();
        }

        /**
         * Parses a geometry, which inherits the vertex groups of the given parent if it passes them.
         */
        TextGeometry geometry(final TextGeometry parent) {
            skipSpaces();
            if (!text.startsWith("G_", pos)) throw error(pos, "Expected a type keyword");
            pos += 2;
            final String type = word();
            skipSpaces();
            String qualifier = null;
            if (pos < text.length() && isUpper(text.charAt(pos)) && !isEmpty()) {
                qualifier = word();
            }
            final TextGeometry g = new TextGeometry(type, qualifier);
            if (parent != null && !parent.vertexGroups.isEmpty() && !"PRODUCTCURVE".equals(parent.type)) {
                g.vertexGroups.addAll(parent.vertexGroups);
                g.inheritedGroups = g.vertexGroups.size();
                for (final Property p : parent.properties) {
                    if (parent.hasVertexGroup(p.group())) g.properties.add(p);
                }
                g.inheritedProperties = g.properties.size();
            }
            if (accept('<')) {
                schema(g);
            }
            final int start = pos;
            final List<Property> properties = accept('{') ? properties() : List.of();
            final boolean empty = isEmpty();
            if (g.vertexGroups.isEmpty() && (empty ? !g.isMemberList() : !startsMemberList())) {
                g.vertexGroups.add(DEFAULT_POSITION);
            }
            if (!g.vertexGroups.isEmpty() && !g.hasVertexGroup(POSITION)) {
                throw error(start, "The vertex groups have no group P");
            }
            try {
                properties.forEach(g::addProperty);
            } catch (IllegalArgumentException e) {
                throw error(start, e.getMessage());
            }
            if (empty) {
                pos += 5;
            } else {
                g.body = node(g);
                for (final Group group : g.geometryGroups) {
                    g.geometryArrays.add(array(group));
                }
            }
            return g;
        }

        /**
         * Parses the schema after its opening bracket.
         */
        private void schema(final TextGeometry g) {
            final boolean vertexPart = !accept(';');
            groups(g, vertexPart ? g.vertexGroups : g.geometryGroups);
            if (vertexPart && accept(';')) {
                groups(g, g.geometryGroups);
            }
            expect('>');
        }

        /**
         * Parses the comma-separated groups of a schema part.
         */
        private void groups(final TextGeometry g, final List<Group> target) {
            do {
                final String name = name();
                final boolean split = accept('/');
                if (!split) expect(':');
                skipSpaces();
                final int start = pos;
                final Matcher m = GROUP_SIZE.matcher(scan(Parser::isNameChar));
                if (!m.matches()) throw error(start, "Invalid group size or type");
                if (g.group(name) != null) throw error(start, "Duplicated group " + name);
                target.add(new Group(name, split, Integer.parseInt(m.group(1)), (m.group(2) != null) ? m.group(2) : "f64"));
            } while (accept(','));
        }

        /**
         * Parses the properties after their opening brace.
         */
        private List<Property> properties() {
            final List<Property> list = new ArrayList<>();
            do {
                String target = name();
                if (pos < text.length() && text.charAt(pos) == '.') {
                    final int start = ++pos;
                    final String index = scan(Parser::isDigit);
                    if (!INDEX.matcher(index).matches()) throw error(start, "Invalid component index");
                    target += '.' + index;
                }
                expect(':');
                final String key = name();
                expect('=');
                list.add(new Property(target, key, propertyValue()));
            } while (accept(','));
            expect('}');
            return list;
        }

        /**
         * Parses an integer, float, string or boolean property value.
         */
        private Object propertyValue() {
            skipSpaces();
            final int start = pos;
            if (accept('\'')) {
                return string(start);
            }
            final String token = token();
            if (token.equals("true") || token.equals("false")) {
                return Boolean.valueOf(token);
            }
            try {
                if (INTEGER.matcher(token).matches()) return Long.valueOf(token);
                final double value = Double.parseDouble(token);
                if (FLOAT.matcher(token).matches() && Double.isFinite(value)) return value;
            } catch (NumberFormatException e) {
                // Reported below.
            }
            throw error(start, "Invalid property value");
        }

        /**
         * Parses a string after its opening quote.
         */
        private String string(final int start) {
            final StringBuilder sb = new StringBuilder();
            char c;
            while ((c = next(start)) != '\'') {
                if (c == '\n' || c == '\r') throw error(pos - 1, "Line break in a string");
                if (c == '\\') {
                    c = next(start);
                    switch (c) {
                        case '\'', '"', '\\' -> sb.append(c);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > text.length()) throw error(pos, "Invalid escape");
                            sb.append((char) HexFormat.fromHexDigits(text, pos, pos + 4));
                            pos += 4;
                        }
                        default -> throw error(pos - 1, "Invalid escape");
                    }
                } else {
                    sb.append(c);
                }
            }
            for (int i = 0; i < sb.length(); i++) {
                if (Character.isHighSurrogate(sb.charAt(i)) && i + 1 < sb.length() && Character.isLowSurrogate(sb.charAt(i + 1))) {
                    i++;
                } else if (Character.isSurrogate(sb.charAt(i))) {
                    throw error(start, "Unpaired surrogate in a string");
                }
            }
            return sb.toString();
        }

        /**
         * Returns the next character of a string which started at the given index.
         */
        private char next(final int start) {
            if (pos >= text.length()) throw error(start, "Unterminated string");
            return text.charAt(pos++);
        }

        /**
         * Parses an item of a body: a parenthesized list, or the vertex tables of a vertex list.
         */
        private Node node(final TextGeometry g) {
            if (!accept('(')) {
                return new Node(vertexArrays(g), null, null);
            }
            final List<Node> children = new ArrayList<>();
            do {
                skipSpaces();
                children.add(text.startsWith("G_", pos) ? new Node(null, null, geometry(g)) : node(g));
            } while (accept(','));
            expect(')');
            return new Node(null, children, null);
        }

        /**
         * Parses the vertex tables of a vertex list, and checks that each group has N tuples or one.
         *
         * @see "WellKnownText3.adoc section 5.3"
         */
        private List<Array> vertexArrays(final TextGeometry g) {
            final int start = pos;
            final List<Array> arrays = new ArrayList<>();
            long n = 0;
            for (final Group group : g.vertexGroups) {
                final Array array = array(group);
                arrays.add(array);
                n = Math.max(n, array.getLength());
            }
            for (final Array array : arrays) {
                if (array.getLength() != n && array.getLength() != 1) {
                    throw error(start, "A vertex table has " + array.getLength() + " tuples instead of " + n + " or 1");
                }
            }
            return arrays;
        }

        /**
         * Parses the tables of a group into one array. The tables of a split group are interleaved,
         * a table of one tuple being repeated when the other components have more.
         */
        private Array array(final Group group) {
            final int k = group.size;
            if (!group.split) {
                return group.toArray(table(group, k));
            }
            final long[][] columns = new long[k][];
            int n = 0;
            for (int c = 0; c < k; c++) {
                columns[c] = table(group, 1);
                n = Math.max(n, columns[c].length);
            }
            final long[] values = new long[n * k];
            for (int c = 0; c < k; c++) {
                final long[] column = columns[c];
                if (column.length != n && column.length != 1) {
                    throw error(pos, "The tables of " + group.name + " have different lengths");
                }
                for (int i = 0; i < n; i++) {
                    values[i * k + c] = column[(column.length == 1) ? 0 : i];
                }
            }
            return group.toArray(values);
        }

        /**
         * Parses a table of tuples of {@code width} values of the given group.
         * The values are returned as by {@link #value(Group)}.
         */
        private long[] table(final Group group, final int width) {
            expect('[');
            long[] values = new long[16];
            int count = 0;
            boolean emptyTuple;
            do {
                final char c = peek();
                emptyTuple = (c == ',' || c == ']');
                for (int i = 0; i < width; i++) {
                    if (count == values.length) values = Arrays.copyOf(values, 2 * count);
                    values[count++] = emptyTuple ? missing(group) : value(group);
                }
            } while (accept(','));
            if (emptyTuple && count == width) throw error(pos, "A table cannot be []");
            expect(']');
            return Arrays.copyOf(values, count);
        }

        /**
         * Parses a value of a column of the given group. The value is returned as a {@code long}:
         * the bit pattern of a {@code double} in floating-point columns, 0 or 1 in boolean columns.
         *
         * @see "WellKnownText3.adoc section 5.5"
         */
        private long value(final Group group) {
            skipSpaces();
            final int start = pos;
            final String token = token();
            if (token.equals("nan")) {
                return missing(group);
            }
            if (group.type.equals("b")) {
                return switch (token) {
                    case "true", "T", "1" -> 1;
                    case "false", "F", "0" -> 0;
                    default -> throw error(start, "Invalid boolean");
                };
            }
            if (group.isFloat()) {
                final double value = switch (token) {
                    case "inf", "+inf" -> Double.POSITIVE_INFINITY;
                    case "-inf" -> Double.NEGATIVE_INFINITY;
                    default -> {
                        if (!FLOAT.matcher(token).matches()) throw error(start, "Invalid " + group.type + " value");
                        final double v = group.type.equals("f32") ? Float.parseFloat(token) : Double.parseDouble(token);
                        if (Double.isInfinite(v)) throw error(start, "Value out of the range of " + group.type);
                        yield v;
                    }
                };
                return Double.doubleToRawLongBits(value);
            }
            if (!INTEGER.matcher(token).matches()) {
                throw error(start, "Invalid " + group.type + " value");
            }
            try {
                if (group.type.equals("u64")) {
                    final BigInteger value = new BigInteger(token);
                    if (value.signum() >= 0 && value.bitLength() <= Long.SIZE) return value.longValue();
                } else {
                    final long value = Long.parseLong(token);
                    final int bits = Integer.parseInt(group.type, 1, group.type.length(), 10);
                    final boolean signed = group.type.charAt(0) == 'i';
                    if (bits == Long.SIZE || (value >= (signed ? -1L << (bits - 1) : 0) && value < 1L << (signed ? bits - 1 : bits))) {
                        return value;
                    }
                }
            } catch (NumberFormatException e) {
                // Out of the range of a long, reported below.
            }
            throw error(start, "Invalid " + group.type + " value");
        }

        /**
         * Returns the {@code nan} value of a column: NaN in floating-point columns, 0 or false otherwise.
         *
         * @see "WellKnownText3.adoc section 5.2"
         */
        private static long missing(final Group group) {
            return group.isFloat() ? Double.doubleToRawLongBits(Double.NaN) : 0;
        }

        /**
         * Returns whether the body of a parenthesized list starts with a member geometry.
         */
        private boolean startsMemberList() {
            if (peek() != '(') return false;
            final int start = pos++;
            skipSpaces();
            final boolean member = text.startsWith("G_", pos);
            pos = start;
            return member;
        }

        /**
         * Returns whether the next word is {@code EMPTY}, without consuming it.
         */
        private boolean isEmpty() {
            skipSpaces();
            final int end = pos + 5;
            return text.startsWith("EMPTY", pos) && (end >= text.length() || !isWordChar(text.charAt(end)));
        }

        /**
         * Reads a word of uppercase letters, digits and underscores, starting with a letter.
         */
        private String word() {
            final int start = pos;
            final String word = scan(Parser::isWordChar);
            if (word.isEmpty() || !isUpper(word.charAt(0))) throw error(start, "Expected a word");
            return word;
        }

        /**
         * Reads a group name or a property key.
         */
        private String name() {
            skipSpaces();
            final int start = pos;
            final String name = scan(Parser::isNameChar);
            if (!NAME.matcher(name).matches()) throw error(start, "Expected a name");
            return name;
        }

        /**
         * Reads a number, an infinity or a keyword value.
         */
        private String token() {
            return scan((c) -> isNameChar(c) || c == '+' || c == '-' || c == '.');
        }

        /**
         * Reads the characters accepted by the given test.
         */
        private String scan(final IntPredicate test) {
            final int start = pos;
            while (pos < text.length() && test.test(text.charAt(pos))) pos++;
            return text.substring(start, pos);
        }

        /**
         * Skips spaces, tabs, carriage returns and line feeds.
         */
        private void skipSpaces() {
            while (pos < text.length() && " \t\r\n".indexOf(text.charAt(pos)) >= 0) pos++;
        }

        /**
         * Returns the next character after whitespace, or 0 at the end of the text.
         */
        private char peek() {
            skipSpaces();
            return (pos < text.length()) ? text.charAt(pos) : 0;
        }

        /**
         * Consumes the given character if it is the next one after whitespace.
         */
        private boolean accept(final char c) {
            if (peek() != c) return false;
            pos++;
            return true;
        }

        /**
         * Consumes the given character, which shall be the next one after whitespace.
         */
        private void expect(final char c) {
            if (!accept(c)) throw error(pos, "Expected '" + c + '\'');
        }

        private static boolean isUpper(final int c) {
            return c >= 'A' && c <= 'Z';
        }

        private static boolean isDigit(final int c) {
            return c >= '0' && c <= '9';
        }

        private static boolean isWordChar(final int c) {
            return isUpper(c) || isDigit(c) || c == '_';
        }

        private static boolean isNameChar(final int c) {
            return isWordChar(c) || (c >= 'a' && c <= 'z');
        }

        /**
         * Returns the exception to throw for an error at the given index.
         */
        private IllegalArgumentException error(final int at, final String message) {
            return new IllegalArgumentException(message + " at index " + at + '.');
        }
    }
}
