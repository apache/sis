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
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.VBox;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.introspection.DeviceDescription;
import org.apache.sis.anari.introspection.ObjectSettings;
import org.apache.sis.anari.javafx.AnariPane;
import org.apache.sis.anari.javafx.bundle.BundlePane;
import org.apache.sis.anari.javafx.bundle.BundleUpdater;

/**
 * Settings of an {@link AnariPane} : a tab with the choice of the device and its capabilities,
 * then one tab for each object added with {@link #addEditor addEditor}, for example the renderer,
 * the camera or a material. The editors are updated when the device changes.
 * JavaFX thread only.
 *
 * @author Johann Sorel
 */
public final class SettingsPane extends TabPane {

    private final AnariPane pane;
    private final DeviceChooser deviceChooser;
    private final VBox capabilities = new VBox();
    private final List<ObjectEditor> editors = new ArrayList<>();
    private final Consumer<Device> deviceListener = this::deviceChanged;
    /** Description of the device in use, null if none. */
    private DeviceDescription description;

    /**
     * @param pane the pane to edit
     */
    public SettingsPane(AnariPane pane) {
        this.pane = pane;
        deviceChooser = new DeviceChooser(pane);
        setTabClosingPolicy(TabClosingPolicy.UNAVAILABLE);
        getTabs().add(tab("Device", new VBox(10, deviceChooser, capabilities)));
        pane.addDeviceListener(deviceListener);
    }

    /**
     * Add a tab editing an object.
     *
     * @param title title of the tab
     * @param settings receives the changes, applied by the handler of the pane at its next frame
     * @return the editor
     */
    public ObjectEditor addEditor(String title, ObjectSettings settings) {
        final ObjectEditor editor = new ObjectEditor(settings, pane::repaint);
        editor.setDescription(description);
        editors.add(editor);
        getTabs().add(tab(title, editor));
        return editor;
    }

    /**
     * Add a tab installing the ANARI library. When no library was loaded, the installed one is used at once by the pane.
     *
     * @param updater checks and installations of the library, its {@code onReady} listener is replaced
     * @return the panel of the tab
     */
    public BundlePane addLibrary(BundleUpdater updater) {
        final BundlePane editor = new BundlePane(updater);
        updater.setOnReady(library -> deviceChooser.libraryInstalled());
        getTabs().add(tab("ANARI library", editor));
        return editor;
    }

    /**
     * @return choice of the device
     */
    public DeviceChooser getDeviceChooser() {
        return deviceChooser;
    }

    /**
     * Stop following the pane, for settings which are closed before their pane.
     */
    public void dispose() {
        pane.removeDeviceListener(deviceListener);
        deviceChooser.dispose();
    }

    /**
     * Describe the device, on the rendering thread.
     */
    private void deviceChanged(Device device) {
        final DeviceDescription desc = DeviceDescription.query(device);
        Platform.runLater(() -> {
            description = desc;
            capabilities.getChildren().setAll(new CapabilitiesView(desc));
            editors.forEach(editor -> editor.setDescription(desc));
        });
    }

    private static Tab tab(String title, Node content) {
        final VBox box = new VBox(content);
        box.setPadding(new Insets(12));
        final ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        return new Tab(title, scroll);
    }
}
