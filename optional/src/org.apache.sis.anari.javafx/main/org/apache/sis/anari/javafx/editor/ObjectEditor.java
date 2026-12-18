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
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.apache.sis.anari.introspection.DeviceDescription;
import org.apache.sis.anari.introspection.ObjectSettings;

/**
 * Editor of an ANARI object of any type : a choice of its subtype if it can be changed, and its parameters.
 * The changes are stored in the {@link ObjectSettings}, applied by the code owning the object.
 * JavaFX thread only.
 *
 * @author Johann Sorel
 */
public final class ObjectEditor extends VBox {

    private final ObjectSettings settings;
    private final Runnable changed;
    private final ComboBox<String> subtypes = new ComboBox<>();
    private final HBox choice = new HBox(10, new Label("Subtype"), subtypes);
    /** Description of the device in use, null if none. */
    private DeviceDescription description;
    /** True while the list is replaced, the selection changes are not requests. */
    private boolean updating;

    /**
     * @param settings receives the changes
     * @param changed called after each change, for example to request a new frame
     */
    public ObjectEditor(ObjectSettings settings, Runnable changed) {
        super(10);
        this.settings = settings;
        this.changed = changed;
        choice.setAlignment(Pos.CENTER_LEFT);
        subtypes.valueProperty().addListener((obs, old, subtype) -> {
            if (!updating && subtype != null) {
                settings.setSubtype(subtype);
                updateParameters();
                changed.run();
            }
        });
        setDescription(null);
    }

    /**
     * Show the subtypes and parameters of a device. Called each time the device changes,
     * after {@link ObjectSettings#initialize ObjectSettings.initialize}.
     *
     * @param description description of the device in use, null if none
     */
    public void setDescription(DeviceDescription description) {
        this.description = description;
        updating = true;
        try {
            subtypes.getItems().setAll(description == null ? List.of() : description.choices(settings.getType()));
            subtypes.setValue(description == null ? null : settings.getSubtype());
        } finally {
            updating = false;
        }
        updateParameters();
    }

    private void updateParameters() {
        if (description == null) {
            getChildren().setAll(new Label("No device"));
            return;
        }
        final String subtype = settings.getSubtype();
        final ParameterEditor editor = new ParameterEditor(settings.getType(), subtype,
                description.parameters(settings.getType(), subtype),
                settings.getParameters(), settings.getManagedParameters(), changed);
        if (settings.isSelectable()) {
            getChildren().setAll(choice, editor);
        } else {
            getChildren().setAll(editor);
        }
    }
}
