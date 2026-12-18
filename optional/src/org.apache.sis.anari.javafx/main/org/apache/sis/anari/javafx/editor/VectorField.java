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

import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.apache.sis.anari.introspection.AnariParameter;

/**
 * Editor of a parameter with several components, one small field for each component.
 *
 * <ul>
 *   <li>All fields empty leave the parameter to its default value.</li>
 *   <li>An empty field among filled ones takes the component of the default value, if the device gives one.</li>
 *   <li>The value is committed when the focus leaves the fields, or with the enter key.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
final class VectorField extends HBox {

    private final List<TextField> fields = new ArrayList<>();
    /** Components of the default value, null if the device does not give one. */
    private final String[] defaults;
    private Runnable commit;

    /**
     * @param p parameter with several components
     * @param tooltip tooltip of the fields
     */
    VectorField(AnariParameter p, Tooltip tooltip) {
        super(4);
        final int count = p.type().nbComponent;
        final String[] parts = split(p.defaultValue());
        defaults = (parts != null && parts.length == count) ? parts : null;
        setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < count; i++) {
            final TextField field = new TextField();
            field.setPrefColumnCount(4);
            field.setMaxWidth(Double.MAX_VALUE);
            field.setPromptText(defaults != null ? defaults[i] : "default");
            field.setTooltip(tooltip);
            field.setOnAction(event -> commit());
            field.focusedProperty().addListener((obs, old, focused) -> {
                //the next field gets the focus after this event : wait before checking
                if (!focused) Platform.runLater(() -> {
                    if (fields.stream().noneMatch(TextField::isFocused)) commit();
                });
            });
            HBox.setHgrow(field, Priority.ALWAYS);
            fields.add(field);
        }
        getChildren().addAll(fields);
    }

    private static String[] split(String text) {
        return (text == null || text.isBlank()) ? null : text.strip().split("[\\s,;]+");
    }

    /**
     * @param action called when a value is entered
     */
    void setOnCommit(Runnable action) {
        commit = action;
    }

    private void commit() {
        if (commit != null) commit.run();
    }

    /**
     * @return fields of the components
     */
    List<TextField> fields() {
        return fields;
    }

    /**
     * Value of the fields : empty if all fields are empty, otherwise the components separated by spaces.
     */
    String getText() {
        if (fields.stream().allMatch(f -> f.getText() == null || f.getText().isBlank())) return "";
        final List<String> parts = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++) {
            final String text = fields.get(i).getText();
            if (text != null && !text.isBlank()) {
                parts.add(text.strip());
            } else if (defaults != null) {
                parts.add(defaults[i]);
            }
        }
        return String.join(" ", parts);
    }

    /**
     * Show a value, or empty fields for null or a value which does not have one number for each field.
     */
    void setText(String text) {
        final String[] parts = split(text);
        for (int i = 0; i < fields.size(); i++) {
            fields.get(i).setText(parts != null && parts.length == fields.size() ? parts[i] : "");
        }
    }

    /**
     * @param style style of all fields
     */
    void setFieldStyle(String style) {
        fields.forEach(f -> f.setStyle(style));
    }
}
