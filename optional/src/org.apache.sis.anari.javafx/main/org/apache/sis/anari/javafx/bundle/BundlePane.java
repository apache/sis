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
package org.apache.sis.anari.javafx.bundle;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import org.apache.sis.anari.bundle.BundleConfiguration;
import org.apache.sis.anari.bundle.BundleRelease;
import org.apache.sis.anari.bundle.BundleVersion;

/**
 * Panel of the ANARI library : the folder where it is installed and the location of the releases, both editable,
 * the library in use, the most recent release for this platform, and its installation. JavaFX thread only.
 *
 * @author Johann Sorel
 */
public final class BundlePane extends VBox {

    private static final double PROGRESS_WIDTH = 300;
    private static final String LABEL_STYLE = "-fx-font-weight: bold;";
    private static final String NOTE_STYLE = "-fx-font-size: 0.9em; -fx-opacity: 0.7;";
    private static final String ERROR_STYLE = "-fx-border-color: red;";

    private final BundleUpdater updater;
    private final TextField folder = new TextField();
    private final TextField releases = new TextField();
    private final Button browse = new Button("Browse…");
    private final Button reset = new Button("Default");
    private final Label library = value();
    private final Label version = value();
    private final Label latest = value();
    private final Label status = value();
    private final ProgressBar progress = new ProgressBar();
    private final Button check = new Button("Check for updates");
    private final Button install = new Button();
    private final Button cancel = new Button("Cancel");

    /**
     * @param updater the checks and installations shown by this panel
     */
    public BundlePane(BundleUpdater updater) {
        super(12);
        this.updater = updater;
        editable(folder, text -> configuration().withFolder(Path.of(text)));
        editable(releases, text -> configuration().withReleases(URI.create(text)));
        browse.setOnAction(event -> browse());
        reset.setTooltip(new Tooltip(BundleConfiguration.DEFAULT_RELEASES.toString()));
        reset.setOnAction(event -> updater.setConfiguration(configuration().withReleases(BundleConfiguration.DEFAULT_RELEASES)));
        final GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(8);
        grid.addRow(0, name("Library folder"), row(folder, browse));
        grid.addRow(1, name("Download URL"), row(releases, reset));
        grid.addRow(2, name("Library in use"), library);
        grid.addRow(3, name("Version"), version);
        grid.addRow(4, name("Latest release"), latest);
        progress.setPrefWidth(PROGRESS_WIDTH);
        progress.progressProperty().bind(updater.progressProperty());
        check.setOnAction(event -> updater.check());
        install.setOnAction(event -> updater.install());
        cancel.setOnAction(event -> updater.cancel());
        final HBox buttons = new HBox(10, check, install, cancel, progress);
        buttons.setAlignment(Pos.CENTER_LEFT);
        final Label note = value();
        note.setText("Each version is installed in its own sub-folder of the library folder, the most recent one is used."
                + " The download URL is the list of the releases, with lines <os>;<version>;<archive url>."
                + " A library installed or chosen while another one is loaded is used after a restart.");
        note.setStyle(NOTE_STYLE);
        getChildren().addAll(grid, new Separator(), status, buttons, note);
        updater.configurationProperty().addListener((obs, old, value) -> showConfiguration());
        updater.stateProperty().addListener((obs, old, value) -> refresh());
        updater.messageProperty().addListener((obs, old, value) -> refresh());
        updater.libraryProperty().addListener((obs, old, value) -> refresh());
        showConfiguration();
        refresh();
    }

    private BundleConfiguration configuration() {
        return updater.configurationProperty().get();
    }

    private void showConfiguration() {
        folder.setText(configuration().folder().toString());
        releases.setText(configuration().releases().toString());
        for (final TextField field : new TextField[] {folder, releases}) {
            field.setStyle("");
            field.setTooltip(null);
        }
    }

    /**
     * Take the text of a field when the user validates it or leaves the field. An invalid text is kept, with a red border.
     */
    private void editable(TextField field, Function<String, BundleConfiguration> parser) {
        final Runnable commit = () -> {
            //disabled fields lose the focus when an installation starts
            if (updater.stateProperty().get() == BundleUpdater.State.INSTALLING) return;
            final BundleConfiguration value;
            try {
                final String text = field.getText().strip();
                if (text.isEmpty()) throw new IllegalArgumentException("A value is required");
                value = parser.apply(text);
            } catch (IllegalArgumentException ex) {
                field.setStyle(ERROR_STYLE);
                field.setTooltip(new Tooltip(ex.getMessage()));
                return;
            }
            field.setStyle("");
            field.setTooltip(null);
            updater.setConfiguration(value);
        };
        field.setOnAction(event -> commit.run());
        field.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) commit.run();
        });
    }

    private void browse() {
        final DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Folder of the ANARI library");
        //the folder may not exist yet
        Path initial = configuration().folder();
        while (initial != null && !Files.isDirectory(initial)) initial = initial.getParent();
        if (initial != null) chooser.setInitialDirectory(initial.toFile());
        final File selected = chooser.showDialog(getScene().getWindow());
        if (selected != null) updater.setConfiguration(configuration().withFolder(selected.toPath()));
    }

    private static HBox row(TextField field, Button button) {
        button.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(field, Priority.ALWAYS);
        final HBox row = new HBox(8, field, button);
        GridPane.setHgrow(row, Priority.ALWAYS);
        return row;
    }

    private static Label name(String text) {
        final Label label = new Label(text);
        label.setStyle(LABEL_STYLE);
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    private static Label value() {
        final Label label = new Label();
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    /**
     * Show the state of the updater.
     */
    private void refresh() {
        final BundleUpdater.State state = updater.stateProperty().get();
        final Path path = updater.libraryProperty().get();
        final boolean present = updater.isLibraryPresent();
        library.setText((path == null) ? "-" : path + (present ? "" : "  (not found)"));
        final BundleVersion installed = updater.versionProperty().get();
        version.setText(!present ? "Not installed"
                : (installed != null) ? installed.toString() : "Unknown : not a released bundle, for example a local build");
        final BundleRelease release = updater.latestProperty().get();
        if (state == BundleUpdater.State.CHECKING) {
            latest.setText("Checking…");
        } else if (release != null) {
            latest.setText(release.version() + " for " + updater.platform().label());
        } else {
            latest.setText("None known");
        }
        status.setText(switch (state) {
            case CHECKING -> "Checking the releases…";
            case MISSING -> "The ANARI library is not installed.";
            case UPDATE_AVAILABLE -> "A more recent bundle is available.";
            case UP_TO_DATE -> "The installed bundle is the most recent one.";
            case UNKNOWN_VERSION -> "The library in use is not a released bundle."
                    + (release != null ? " The released bundle can be installed." : "");
            default -> updater.messageProperty().get();
        });
        final boolean installing = state == BundleUpdater.State.INSTALLING;
        final boolean installable = release != null && switch (state) {
            case MISSING, UPDATE_AVAILABLE, UNKNOWN_VERSION, INSTALL_FAILED -> true;
            default -> false;
        };
        install.setText(release == null ? "Install"
                : (state == BundleUpdater.State.UPDATE_AVAILABLE ? "Update to " : "Install ") + "ANARI " + release.version());
        install.setDisable(!installable);
        check.setDisable(installing || state == BundleUpdater.State.CHECKING);
        for (final Node node : new Node[] {folder, releases, browse, reset}) {
            node.setDisable(installing);
        }
        for (final Node node : new Node[] {cancel, progress}) {
            node.setVisible(installing);
            node.setManaged(installing);
        }
    }
}
