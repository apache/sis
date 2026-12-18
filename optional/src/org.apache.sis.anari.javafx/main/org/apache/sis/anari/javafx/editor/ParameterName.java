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

import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleExpression;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;

/**
 * Name of a parameter or of a group in the tree of parameters : the lines from the parent,
 * the arrow showing or hiding the children, the label and a dot when a value is set.
 *
 * <ul>
 *   <li>The lines extend by half of the vertical gap above and below the cell, to join the lines of the next rows.</li>
 *   <li>The label, the arrow and the line to this node are centered on the editor,
 *       also when another cell of the row is taller.</li>
 *   <li>The arrow can be used with the keyboard : left hides the children, right shows them,
 *       space or enter switches. A click on the label of a node with children also switches.</li>
 *   <li>The dot is hollow when a value is set on a hidden child.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
final class ParameterName extends HBox {

    /** Left offset of the children, for each parent. */
    private static final double INDENT = 16;

    /** Width of the space of the arrow, also used by the nodes without children to align the labels. */
    private static final double ARROW_WIDTH = 12;

    /** Half of the arrow height, the line to the children starts below. */
    private static final double ARROW_HALF_HEIGHT = 5;

    /** Radius of the dot shown when a value is set. */
    private static final double DOT_RADIUS = 3;

    private static final String LINE_STYLE = "-fx-stroke: -fx-box-border;";

    /** Same triangle as the arrow of the JavaFX trees. */
    private static final String ARROW_STYLE = "-fx-background-color: -fx-mark-color;"
            + "-fx-shape: \"M 0 -3.5 L 4 0 L 0 3.5 z\"; -fx-padding: 0.333333em 0.229em;";

    /** Style of the arrow when it has the focus. */
    private static final String FOCUSED_STYLE = "-fx-background-color: -fx-focus-color, -fx-control-inner-background;"
            + "-fx-background-insets: 0, 1; -fx-background-radius: 2, 1;";

    private static final String SET_STYLE = "-fx-fill: -fx-accent; -fx-stroke: -fx-accent;";
    private static final String HIDDEN_SET_STYLE = "-fx-fill: transparent; -fx-stroke: -fx-accent;";

    /** Whether the children are shown. */
    private boolean expanded = true;
    private final Runnable toggled;
    /** Arrow showing whether the children are shown, null if no children. */
    private final Region arrow;
    private final StackPane disclosure = new StackPane();
    /** Line from the arrow to the children, null if no children. */
    private final Line down;
    /** Shown when a value is set on this parameter or on a hidden child. */
    private final Circle dot = new Circle(DOT_RADIUS);

    /**
     * @param node the parameter or group
     * @param label label of the name, with its style and tooltip
     * @param firstLine editor on which the name is centered, null for the whole row
     * @param vgap vertical gap between the rows
     * @param toggled called after the children are shown or hidden
     */
    ParameterName(ParameterNode node, Label label, Region firstLine, double vgap, Runnable toggled) {
        super(2);
        this.toggled = toggled;
        final int depth = node.depth();
        final Pane guides = new Pane();
        guides.setMinWidth(depth * INDENT + ARROW_WIDTH);
        guides.setPrefWidth(depth * INDENT + ARROW_WIDTH);
        final DoubleExpression height = guides.heightProperty();
        final DoubleExpression lineHeight = (firstLine != null) ? firstLine.heightProperty() : height;
        final DoubleExpression middle = Bindings.createDoubleBinding(() -> Math.floor(lineHeight.get() / 2) + 0.5, lineHeight);
        final double top = -vgap / 2;
        final DoubleExpression bottom = height.add(vgap / 2);
        //lines of the parents which have more children below, then the line to this node
        ParameterNode ancestor = node;
        for (int level = depth - 1; level >= 0; level--) {
            final double x = lineX(level);
            if (ancestor == node) {
                guides.getChildren().add(line(x, top, x, node.isLast() ? middle : bottom));
                final double end = depth * INDENT + (node.children.isEmpty() ? ARROW_WIDTH - 2 : 0);
                guides.getChildren().add(line(x, middle, end, middle));
            } else if (!ancestor.isLast()) {
                guides.getChildren().add(line(x, top, x, bottom));
            }
            ancestor = ancestor.parent();
        }
        disclosure.setPrefWidth(ARROW_WIDTH);
        disclosure.setMinWidth(ARROW_WIDTH);
        disclosure.setMaxHeight(USE_PREF_SIZE);
        if (node.children.isEmpty()) {
            down = null;
            arrow = null;
        } else {
            final double x = lineX(depth);
            down = line(x, middle.add(ARROW_HALF_HEIGHT), x, bottom);
            guides.getChildren().add(down);
            arrow = new Region();
            arrow.setStyle(ARROW_STYLE);
            arrow.setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
            arrow.setRotate(90);
            disclosure.getChildren().add(arrow);
            disclosure.setPrefHeight(ARROW_WIDTH);
            disclosure.setCursor(Cursor.HAND);
            disclosure.setFocusTraversable(true);
            disclosure.setOnMouseClicked(event -> toggle(!expanded));
            disclosure.focusedProperty().addListener((obs, old, focused) -> disclosure.setStyle(focused ? FOCUSED_STYLE : ""));
            disclosure.setOnKeyPressed(event -> {
                switch (event.getCode()) {
                    case LEFT  -> toggle(false);
                    case RIGHT -> toggle(true);
                    case SPACE, ENTER -> toggle(!expanded);
                    default -> {return;}
                }
                event.consume();
            });
            label.setCursor(Cursor.HAND);
            label.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY) toggle(!expanded);
            });
        }
        disclosure.translateYProperty().bind(middle.subtract(disclosure.heightProperty().divide(2)));
        final HBox arrowBox = new HBox(disclosure);
        arrowBox.setStyle("-fx-padding: 0 0 0 " + depth * INDENT + ";");
        arrowBox.setAlignment(Pos.TOP_LEFT);
        arrowBox.setPickOnBounds(false);
        final StackPane tree = new StackPane(guides, arrowBox);
        tree.setMinWidth(USE_PREF_SIZE);
        label.translateYProperty().bind(middle.subtract(label.heightProperty().divide(2)));
        dot.setVisible(false);
        dot.setManaged(false);
        dot.layoutYProperty().bind(middle);
        dot.layoutXProperty().bind(label.layoutXProperty().add(label.widthProperty()).add(DOT_RADIUS + 3));
        setAlignment(Pos.TOP_LEFT);
        setMaxHeight(Double.MAX_VALUE);
        getChildren().addAll(tree, label, dot);
    }

    /**
     * Show or hide the children.
     */
    private void toggle(boolean expand) {
        if (arrow == null || expand == expanded) return;
        expanded = expand;
        arrow.setRotate(expanded ? 90 : 0);
        down.setVisible(expanded);
        toggled.run();
        disclosure.requestFocus();      // the rows were laid out again, the arrow lost the focus
    }

    /**
     * @return position of the vertical line below the arrow of a node at the given depth, centered on a pixel
     */
    private static double lineX(int depth) {
        return Math.floor(depth * INDENT + ARROW_WIDTH / 2) - 0.5;
    }

    private static Line line(double x1, double y1, double x2, DoubleExpression y2) {
        final Line line = line(x1, y1, x2, 0);
        line.endYProperty().bind(y2);
        return line;
    }

    private static Line line(double x1, DoubleExpression y1, double x2, DoubleExpression y2) {
        final Line line = line(x1, 0, x2, 0);
        line.startYProperty().bind(y1);
        line.endYProperty().bind(y2);
        return line;
    }

    private static Line line(double x1, double y1, double x2, double y2) {
        final Line line = new Line(x1, y1, x2, y2);
        line.setStyle(LINE_STYLE);
        line.setManaged(false);
        return line;
    }

    /**
     * @return whether the children are shown
     */
    boolean isExpanded() {
        return expanded;
    }

    /**
     * Show the dot of a set value.
     *
     * @param set whether a value is set on this parameter
     * @param hiddenSet whether a value is set on a hidden child
     */
    void setModified(boolean set, boolean hiddenSet) {
        dot.setVisible(set || hiddenSet);
        dot.setStyle(set ? SET_STYLE : HIDDEN_SET_STYLE);
    }
}
