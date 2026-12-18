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
package org.apache.sis.anari.javafx.editor;

import java.util.List;
import java.util.function.Consumer;
import org.apache.sis.anari.introspection.AnariParameter;

/**
 * Editor of a boolean parameter : three buttons for the default value, on and off.
 *
 * @author Johann Sorel
 */
final class BooleanSwitch extends PillGroup {

    private static final int DEFAULT = 0, ON = 1, OFF = 2;

    /**
     * @param p the boolean parameter
     * @param current value set by the user, null if none
     * @param action receives {@code "true"} or {@code "false"}, or null when the default button is selected
     */
    BooleanSwitch(AnariParameter p, String current, Consumer<String> action) {
        super(List.of(defaultText(p.defaultValue()), "On", "Off"), null, null,
              (current == null) ? DEFAULT : (Boolean.parseBoolean(current) ? ON : OFF),
              index -> action.accept(index == DEFAULT ? null : Boolean.toString(index == ON)));
    }

    private static String defaultText(String value) {
        if (value == null) return "Default";
        return "Default (" + (Boolean.parseBoolean(value) ? "on" : "off") + ')';
    }

    /**
     * Select the default button.
     */
    void clear() {
        select(DEFAULT);
    }
}
