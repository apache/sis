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

import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.javafx.AnariPane;

/**
 * Choice of the ANARI device of an {@link AnariPane}. The installed devices are tested in background,
 * each in its own process since a failing device may abort the JVM. The ones not installed
 * or failing the test can not be selected. The choice follows the device of the pane when it is changed
 * by other means. JavaFX thread only.
 *
 * @author Johann Sorel
 */
public final class DeviceChooser extends ComboBox<AnariDevice> {

    private static final double PREFERRED_WIDTH = 360;
    /** Style of the devices which can not be used : faded, in the colours of the theme. */
    private static final String UNAVAILABLE_STYLE = " -fx-opacity: 0.55;";

    private final AnariPane pane;
    private final Consumer<Device> deviceListener = device -> Platform.runLater(this::deviceInUse);
    /** Receives the messages of the devices which can not be used. */
    private Consumer<String> errorListener = DeviceChooser::showError;
    /** Device in use, null if the pane has none. */
    private AnariDevice currentDevice;
    /** Device requested while its test was in progress. */
    private String pendingDevice;
    /** True while the selection changes are not requests of the user. */
    private boolean switching;

    /**
     * @param pane the pane rendering with the device
     */
    public DeviceChooser(AnariPane pane) {
        this.pane = pane;
        setCellFactory(list -> new DeviceCell(true));
        setButtonCell(new DeviceCell(false));
        setPrefWidth(PREFERRED_WIDTH);
        setPromptText("No device");
        valueProperty().addListener((obs, old, device) -> deviceSelected(device));
        refresh();
        pane.addDeviceListener(deviceListener);
    }

    /**
     * @param listener receives the messages of the devices which can not be used, on the JavaFX thread.
     *        Null to show them in a dialog, which is the default.
     */
    public void setOnError(Consumer<String> listener) {
        errorListener = (listener != null) ? listener : DeviceChooser::showError;
    }

    private static void showError(String message) {
        new Alert(Alert.AlertType.ERROR, message).show();
    }

    /**
     * List again the device libraries and test them, for example after an installation.
     */
    public void refresh() {
        silently(() -> {
            getItems().setAll(AnariDevice.list());
            if (currentDevice != null) {
                final int index = indexOf(currentDevice.name());
                if (index >= 0) getItems().set(index, currentDevice);
            }
            setValue(currentDevice);
        });
        for (AnariDevice device : getItems()) {
            if (device.state() != AnariDevice.State.CHECKING) continue;
            final String name = device.name();
            final Thread thread = new Thread(() -> {
                final AnariDevice.State state = AnariDevice.probe(name);
                Platform.runLater(() -> deviceTested(name, state));
            }, "anari-device-test-" + name);
            thread.setDaemon(true);
            thread.start();
        }
    }

    /**
     * An ANARI library was installed while none was loaded : list its devices and create the device of the pane.
     */
    public void libraryInstalled() {
        refresh();
        final String name = pane.getLibrary();
        pane.setLibrary(name).whenComplete((result, error) -> {
            if (error != null) Platform.runLater(() -> errorListener.accept("Device " + name + " can not be used :\n" + cause(error)));
        });
    }

    private static Throwable cause(Throwable error) {
        return (error instanceof CompletionException && error.getCause() != null) ? error.getCause() : error;
    }

    /**
     * Select a device. If its test is in progress, it is selected once the test succeeds.
     *
     * @param name device library name, for example "helide" or "visrtx"
     * @return false if the device is unknown or not available
     */
    public boolean select(String name) {
        final int index = indexOf(name);
        if (index < 0) return false;
        final AnariDevice device = getItems().get(index);
        switch (device.state()) {
            case AVAILABLE -> setValue(device);
            case CHECKING -> pendingDevice = name;
            default -> { return false; }
        }
        return true;
    }

    /**
     * Stop following the pane, for a component which is closed before its pane.
     */
    public void dispose() {
        pane.removeDeviceListener(deviceListener);
    }

    private int indexOf(String name) {
        final ObservableList<AnariDevice> items = getItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).name().equals(name)) return i;
        }
        return -1;
    }

    /**
     * Change the list or the selection without requesting another device.
     */
    private void silently(Runnable task) {
        final boolean previous = switching;
        switching = true;
        try {
            task.run();
        } finally {
            switching = previous;
        }
    }

    /**
     * Replace the state of a device in the list, the selection is kept.
     */
    private AnariDevice updateState(int index, AnariDevice.State state) {
        final AnariDevice updated = getItems().get(index).withState(state);
        silently(() -> {
            final AnariDevice selected = getValue();
            getItems().set(index, updated);
            setValue(selected != null && selected.name().equals(updated.name()) ? updated : selected);
        });
        return updated;
    }

    /**
     * The pane uses a device, so it is known to work.
     */
    private void deviceInUse() {
        final int index = indexOf(pane.getLibrary());
        if (index < 0) return;
        currentDevice = updateState(index, AnariDevice.State.AVAILABLE);
        silently(() -> setValue(currentDevice));
    }

    private void deviceTested(String name, AnariDevice.State state) {
        final int index = indexOf(name);
        //the device in use works, whatever its test says
        if (index < 0 || (currentDevice != null && currentDevice.name().equals(name))) return;
        final AnariDevice tested = updateState(index, state);
        if (name.equals(pendingDevice)) {
            pendingDevice = null;
            if (tested.available()) setValue(tested);
        }
    }

    private void deviceSelected(AnariDevice device) {
        if (switching || device == null || device.equals(currentDevice)) return;
        if (!device.available()) {
            silently(() -> setValue(currentDevice));
            return;
        }
        pendingDevice = null;
        setDisable(true);
        pane.setLibrary(device.name()).whenComplete((result, error) -> Platform.runLater(() -> {
            setDisable(false);
            if (error == null) {
                currentDevice = device;
                return;
            }
            //the library is installed but can not create a device on this machine
            final int index = indexOf(device.name());
            if (index >= 0) updateState(index, AnariDevice.State.NOT_SUPPORTED);
            silently(() -> setValue(currentDevice));
            errorListener.accept("Device " + device.label() + " can not be used :\n" + cause(error));
        }));
    }

    /**
     * Combobox cell, devices not available are grayed and can not be selected.
     */
    private static final class DeviceCell extends ListCell<AnariDevice> {

        /** Size of the device logos in the list and in the button. */
        private static final double LIST_ICON_SIZE = 26, BUTTON_ICON_SIZE = 18;

        private final boolean inList;

        DeviceCell(boolean inList) {
            this.inList = inList;
        }

        @Override
        protected void updateItem(AnariDevice item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            setGraphic(null);
            if (empty || item == null) {
                setTooltip(null);
                setDisable(false);
                setStyle("");
                return;
            }
            final String name = item.available() ? item.label() : item.label() + "  (" + item.state() + ")";
            setTooltip(new Tooltip(item.description() + "\nlibanari_library_" + item.name() + ".so : " + item.state()));
            final Node icon = DeviceIcon.create(item.name(), inList ? LIST_ICON_SIZE : BUTTON_ICON_SIZE);
            if (!item.available()) icon.setOpacity(0.4);
            if (inList) {
                //in the list : the logo, the name in bold and the description below it
                setDisable(!item.available());
                final Label title = new Label(name);
                title.setStyle("-fx-font-weight: bold;" + (item.available() ? "" : UNAVAILABLE_STYLE));
                final Label description = new Label(item.description());
                description.setStyle("-fx-font-size: 0.85em; -fx-opacity: 0.7;");
                final HBox line = new HBox(8, icon, new VBox(1, title, description));
                line.setAlignment(Pos.CENTER_LEFT);
                setGraphic(line);
            } else {
                //in the button : the logo and the name only
                setGraphic(icon);
                setGraphicTextGap(6);
                setText(name);
                setStyle(item.available() ? "" : UNAVAILABLE_STYLE);
            }
        }
    }
}
