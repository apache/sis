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
import java.util.function.IntConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.shape.Circle;

/**
 * Joined toggle buttons of which exactly one is selected.
 *
 * @author Johann Sorel
 */
class PillGroup extends HBox {

    /** Style of the small buttons. */
    static final String SMALL_STYLE = "-fx-font-size: 0.8em; -fx-padding: 2 5 2 5;";

    /** Radius of the mark on a button. */
    private static final double MARK_RADIUS = 2.5;

    private final ToggleGroup group = new ToggleGroup();

    /**
     * @param texts text of each button
     * @param tooltips tooltip of each button, null for none
     * @param style style of the buttons, null for the default style
     * @param selected index of the button selected first
     * @param action called with the index of the button after the user or {@link #select(int)} selected it
     */
    PillGroup(List<String> texts, List<String> tooltips, String style, int selected, IntConsumer action) {
        setAlignment(Pos.CENTER_LEFT);
        final int last = texts.size() - 1;
        for (int i = 0; i <= last; i++) {
            final ToggleButton toggle = new ToggleButton(texts.get(i));
            if (tooltips != null) toggle.setTooltip(new Tooltip(tooltips.get(i)));
            if (style != null) toggle.setStyle(style);
            toggle.setContentDisplay(ContentDisplay.RIGHT);
            toggle.setGraphicTextGap(3);
            toggle.getStyleClass().add(i == 0 ? "left-pill" : (i == last ? "right-pill" : "center-pill"));
            toggle.setUserData(i);
            toggle.setToggleGroup(group);
            getChildren().add(toggle);
        }
        group.selectToggle(group.getToggles().get(selected));
        group.selectedToggleProperty().addListener((obs, old, toggle) -> {
            if (toggle == null) {
                group.selectToggle(old);        // one button is always selected
            } else {
                action.accept((Integer) toggle.getUserData());
            }
        });
    }

    /**
     * Select a button, the action is called if the selection changes.
     */
    final void select(int index) {
        group.selectToggle(group.getToggles().get(index));
    }

    /**
     * @return index of the selected button
     */
    final int getSelectedIndex() {
        return (Integer) group.getSelectedToggle().getUserData();
    }

    /**
     * Show a small dot on a button, for example the button of the type holding the value.
     *
     * @param index index of the marked button, -1 for none
     */
    final void mark(int index) {
        for (int i = 0; i < getChildren().size(); i++) {
            final ToggleButton toggle = (ToggleButton) getChildren().get(i);
            if (i != index) {
                toggle.setGraphic(null);
            } else if (toggle.getGraphic() == null) {
                final Circle dot = new Circle(MARK_RADIUS);
                dot.setStyle("-fx-fill: -fx-accent;");
                toggle.setGraphic(dot);
            }
        }
    }
}
