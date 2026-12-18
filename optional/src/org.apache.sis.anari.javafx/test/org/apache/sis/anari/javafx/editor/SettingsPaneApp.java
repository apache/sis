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

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.SplitPane;
import javafx.stage.Stage;
import org.apache.sis.anari.bundle.BundleConfiguration;
import org.apache.sis.anari.javafx.AnariPane;
import org.apache.sis.anari.javafx.bundle.BundleUpdater;

/**
 * Shows {@link SettingsPane} next to a scene with an editable renderer, camera, light and material.
 *
 * @author Johann Sorel
 */
public final class SettingsPaneApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        final AnariPane pane = new AnariPane();
        stage.setTitle("ANARI settings");
        stage.setScene(new Scene(createContent(pane, new EditableSceneHandler()), 1200, 700));
        stage.setOnHidden(event -> pane.dispose());
        stage.show();
    }

    static SplitPane createContent(AnariPane pane, EditableSceneHandler handler) {
        final SettingsPane settings = new SettingsPane(pane);
        settings.addEditor("Renderer", handler.rendererSettings);
        settings.addEditor("Camera", handler.cameraSettings);
        settings.addEditor("Light", handler.lightSettings);
        settings.addEditor("Material", handler.materialSettings);
        final BundleUpdater updater = new BundleUpdater(BundleConfiguration.defaults());
        settings.addLibrary(updater);
        updater.check();
        pane.setHandler(handler);
        return new SplitPane(pane, settings);
    }
}
