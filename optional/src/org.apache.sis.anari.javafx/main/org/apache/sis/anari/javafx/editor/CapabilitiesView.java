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
import java.util.Locale;
import java.util.Map;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.introspection.DeviceDescription;

/**
 * Capabilities of a device : its extensions and the subtypes of each object type.
 * What is not in the ANARI specification (Khronos KHR extensions included) is in blue italics.
 *
 * @author Johann Sorel
 */
public final class CapabilitiesView extends VBox {

    /** Style of what is not in the ANARI specification, also used by {@link ParameterEditor}. */
    static final String SPECIFIC_STYLE = "-fx-font-style: italic; -fx-text-fill: -fx-focus-color;";
    static final String SPECIFIC_TOOLTIP = "Not in the ANARI specification : specific to this device or its vendor";

    /**
     * @param description description of the device to show
     */
    public CapabilitiesView(DeviceDescription description) {
        super(8);
        final Label legend = new Label("not in the ANARI specification");
        legend.setStyle(SPECIFIC_STYLE);

        final List<String> extensions = description.extensions();
        getChildren().addAll(legend, header("Extensions (" + extensions.size() + ")"));
        if (extensions.isEmpty()) {
            getChildren().add(new Label("The device does not list its extensions."));
        } else {
            final ListView<String> list = new ListView<>();
            list.getItems().setAll(extensions);
            list.setPrefHeight(Math.min(240, extensions.size() * 24 + 4));
            list.setCellFactory(view -> new ListCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty ? null : item);
                    final boolean specific = !empty && item != null && !DeviceDescription.isStandard(item);
                    setStyle(specific ? SPECIFIC_STYLE : "");
                    setTooltip(specific ? new Tooltip(SPECIFIC_TOOLTIP) : null);
                }
            });
            getChildren().add(list);
        }

        getChildren().add(header("Object types"));
        final Map<DataType, List<String>> subtypes = description.subtypes();
        if (subtypes.isEmpty()) {
            getChildren().add(new Label("The device does not list its object types."));
        }
        for (Map.Entry<DataType, List<String>> entry : subtypes.entrySet()) {
            final FlowPane names = new FlowPane(8, 2);
            for (String subtype : entry.getValue()) {
                final Label name = new Label(subtype);
                if (!DeviceDescription.isStandard(entry.getKey(), subtype)) {
                    name.setStyle(SPECIFIC_STYLE);
                    name.setTooltip(new Tooltip(SPECIFIC_TOOLTIP));
                }
                names.getChildren().add(name);
            }
            final Label type = new Label(typeName(entry.getKey()));
            type.setStyle("-fx-font-weight: bold;");
            getChildren().add(new VBox(2, type, names));
        }
    }

    private static Label header(String text) {
        final Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 1.05em; -fx-padding: 6 0 0 0;");
        return label;
    }

    /**
     * @return readable name of an object type, for example "Spatial field"
     */
    private static String typeName(DataType type) {
        final String name = type.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
