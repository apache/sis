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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.introspection.AnariParameter;
import org.apache.sis.anari.introspection.DeviceDescription;
import org.apache.sis.anari.introspection.ParameterOverrides;

/**
 * Editor of the parameters of an ANARI object, built from the device introspection.
 * One line per parameter, the name on the left and the editor on the right, editors aligned.
 * The description, type, default value and range are in the tooltip.
 * Parameters not in the ANARI specification are in blue italics, the ones set by the application in bold.
 * An empty field, the default button or the first choice of a list leaves the parameter
 * to its default value, or to the value set by the application.
 *
 * <ul>
 *   <li>A parameter named {@code parent:child}, or {@code parentChild} if no name contains {@code ':'},
 *       is shown under {@code parent} with a left offset and a line from the parent.
 *       An arrow shows or hides the children.</li>
 *   <li>A parameter accepting several types has small toggle buttons choosing the type to edit, setting one clears the others.</li>
 *   <li>A number has a slider, a color has a color picker, a vector has one field for each component.</li>
 *   <li>A parameter with a value has a dot after its name and a button going back to the default value.</li>
 *   <li>The problems reported by the device are shown with a warning sign on the parameter,
 *       or above the parameters for the problems of the object.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
public final class ParameterEditor extends GridPane {

    /** Widest parameter name, longer ones are shortened (the tooltip has the full name). */
    private static final double MAX_NAME_WIDTH = 190;

    private static final String ERROR_STYLE = "-fx-border-color: red;";
    /** Style of the parameters set by the application. */
    private static final String MANAGED_STYLE = "-fx-font-weight: bold;";
    private static final String WARNING_STYLE = "-fx-text-fill: #c87000; -fx-font-weight: bold;";
    private static final String RESET_STYLE = "-fx-font-size: 0.85em; -fx-padding: 0 4 0 4;";
    private static final String DEFAULT_CHOICE = "(default)";

    private final ParameterOverrides overrides;
    private final Runnable changed;
    /** Editors of the parameters, with the action showing that no value is set. */
    private final List<Row> rows = new ArrayList<>();
    /** Lines of the parameters and groups, in the tree order. */
    private final List<Entry> entries = new ArrayList<>();
    /** Names in the tree, which tell whether the children are shown. */
    private final Map<ParameterNode, ParameterName> names = new HashMap<>();
    /** Legend, buttons acting on all parameters and problems of the object. */
    private final VBox header = new VBox(4);
    /** Problems of the object, or of parameters which are not shown. */
    private final Label banner = new Label();
    private final Button resetAll = new Button("Reset all");
    /** Columns of the type buttons, the editors and the status, the type column is omitted if not used. */
    private int typeColumn = -1, editorColumn = 1, statusColumn = 2;
    /** True while an editor is cleared, its changes are not requests. */
    private boolean clearing;

    private record Row(AnariParameter parameter, Runnable clear) {}

    /**
     * Line of a parameter or of a group.
     *
     * @param shown types of the parameter which are shown, empty for a group
     * @param selector buttons choosing the type, null if the parameter has a single type
     * @param editor editor of the value, null for a group
     * @param warning shows the problem of the parameter, null for a group
     * @param reset goes back to the default value, null for a group
     */
    private record Entry(ParameterNode node, ParameterName name, List<AnariParameter> shown, TypeSelector selector,
            Region editor, Label warning, Button reset)
    {
        /** @return name of the parameter, null for a group */
        String parameterName() {
            return shown.isEmpty() ? null : shown.getFirst().name();
        }
    }

    /**
     * @param objectType type of the object having the parameters, for example {@link DataType#CAMERA}
     * @param subtype subtype of the object, null for types without subtypes like the device
     * @param parameters parameters given by the device
     * @param overrides receives the edited values, and gives the problems reported by the device
     * @param managed names of the parameters set by the application
     * @param changed called after each change of a value
     */
    public ParameterEditor(DataType objectType, String subtype, List<AnariParameter> parameters,
            ParameterOverrides overrides, Set<String> managed, Runnable changed) {
        this.overrides = overrides;
        this.changed = changed;
        setHgap(10);
        setVgap(4);
        if (parameters.isEmpty()) {
            add(new Label("The device does not describe its parameters."), 0, 0, 2, 1);
            return;
        }
        final List<ParameterNode> roots = ParameterNode.roots(parameters);
        if (hasSeveralTypes(roots)) {
            typeColumn = 1;
            editorColumn = 2;
            statusColumn = 3;
        }
        final ColumnConstraints names = new ColumnConstraints();
        names.setMaxWidth(MAX_NAME_WIDTH);
        names.setMinWidth(USE_PREF_SIZE);
        final ColumnConstraints editors = new ColumnConstraints();
        editors.setHgrow(Priority.ALWAYS);
        editors.setFillWidth(true);
        editors.setMinWidth(120);
        if (typeColumn >= 0) {
            getColumnConstraints().setAll(names, new ColumnConstraints(), editors, new ColumnConstraints());
        } else {
            getColumnConstraints().setAll(names, editors, new ColumnConstraints());
        }
        createHeader(objectType, subtype, parameters, managed);
        for (ParameterNode node : roots) {
            createEntries(node, objectType, subtype, managed);
        }
        layoutRows();
        refresh();
        overrides.setProblemListener(() -> Platform.runLater(this::refresh));
    }

    /**
     * @return whether a parameter has buttons choosing its type
     */
    private static boolean hasSeveralTypes(List<ParameterNode> nodes) {
        for (ParameterNode node : nodes) {
            if (node.variants.stream().filter(AnariParameter::isEditable).count() > 1 || hasSeveralTypes(node.children)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Create the legend of the markings, the buttons acting on all parameters and the banner of the problems.
     */
    private void createHeader(DataType objectType, String subtype, List<AnariParameter> parameters, Set<String> managed) {
        boolean anySpecific = false, anySet = false;
        for (AnariParameter p : parameters) {
            anySpecific |= !DeviceDescription.isStandardParameter(objectType, subtype, p.name());
            anySet |= managed.contains(p.name());
        }
        final FlowPane legend = new FlowPane(12, 2);
        legend.setAlignment(Pos.CENTER_LEFT);
        legend.setStyle("-fx-font-size: 0.9em;");
        legend.setMinWidth(0);
        legend.setPrefWrapLength(0);
        if (anySpecific) {
            final Label specific = new Label("not in the ANARI specification");
            specific.setStyle(CapabilitiesView.SPECIFIC_STYLE);
            legend.getChildren().add(specific);
        }
        if (anySet) {
            final Label application = new Label("set by the application");
            application.setStyle(MANAGED_STYLE);
            legend.getChildren().add(application);
        }
        final Circle dot = new Circle(3);
        dot.setStyle("-fx-fill: -fx-accent;");
        final Label value = new Label("value set", dot);
        legend.getChildren().add(value);
        HBox.setHgrow(legend, Priority.ALWAYS);
        final HBox toolbar = new HBox(12, legend);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        resetAll.setMinWidth(USE_PREF_SIZE);
        resetAll.setTooltip(new Tooltip("Remove all the values set here : the parameters go back to their default value"));
        resetAll.setOnAction(event -> resetAll());
        toolbar.getChildren().add(resetAll);
        banner.setWrapText(true);
        banner.setStyle(WARNING_STYLE);
        banner.managedProperty().bind(banner.visibleProperty());
        header.setStyle("-fx-padding: 0 0 4 0;");
        header.getChildren().addAll(toolbar, banner);
    }

    /**
     * Create the line of a node and the lines of its children.
     */
    private void createEntries(ParameterNode node, DataType objectType, String subtype, Set<String> managed) {
        final List<AnariParameter> variants = node.variants;
        final Label name = new Label(node.label());
        name.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        final Entry entry;
        if (variants.isEmpty()) {
            name.setTooltip(new Tooltip(node.groupDescription()));
            entry = new Entry(node, new ParameterName(node, name, null, getVgap(), this::toggled),
                              List.of(), null, null, null, null);
        } else {
            //objects and arrays are shown only if the parameter has no other type
            final List<AnariParameter> editable = variants.stream().filter(AnariParameter::isEditable).toList();
            final List<AnariParameter> shown = editable.isEmpty() ? List.of(variants.getFirst()) : editable;
            final String parameterName = shown.getFirst().name();
            final boolean set = managed.contains(parameterName);
            final boolean specific = !DeviceDescription.isStandardParameter(objectType, subtype, parameterName);
            name.setStyle((specific ? CapabilitiesView.SPECIFIC_STYLE : "") + (set ? MANAGED_STYLE : ""));
            final List<Region> editors = new ArrayList<>();
            final List<Tooltip> tooltips = new ArrayList<>();
            int selected = 0;
            for (AnariParameter p : shown) {
                final String text = tooltip(p, set) + (specific ? "\n" + CapabilitiesView.SPECIFIC_TOOLTIP : "");
                final Tooltip tooltip = new Tooltip(text);
                tooltip.setWrapText(true);
                tooltip.setMaxWidth(400);
                final Region editor = editor(p, tooltip, text);
                editor.setMaxWidth(Double.MAX_VALUE);
                if (overrides.get(p.name(), p.type()) != null) selected = editors.size();
                editors.add(editor);
                tooltips.add(tooltip);
            }
            final TypeSelector selector;
            final Region editor;
            if (shown.size() == 1) {
                selector = null;
                editor = editors.getFirst();
                name.setTooltip(tooltips.getFirst());
            } else {
                selector = new TypeSelector(shown.stream().map(AnariParameter::type).toList(), editors, tooltips, name, selected);
                editor = selector.editor();
            }
            final Label warning = new Label("\u26A0");
            warning.setStyle(WARNING_STYLE);
            warning.setTooltip(new Tooltip());
            warning.setVisible(false);
            final Button reset = new Button("\u21BA");
            reset.setStyle(RESET_STYLE);
            reset.setFocusTraversable(false);
            reset.setTooltip(new Tooltip("Back to the default value"));
            reset.setVisible(false);
            final ParameterName tree = new ParameterName(node, name, editor, getVgap(), this::toggled);
            entry = new Entry(node, tree, shown, selector, editor, warning, reset);
            reset.setOnAction(event -> reset(entry));
        }
        names.put(node, entry.name);
        entries.add(entry);
        for (ParameterNode child : node.children) {
            createEntries(child, objectType, subtype, managed);
        }
    }

    /**
     * Called after children were shown or hidden.
     */
    private void toggled() {
        layoutRows();
        refresh();
    }

    /**
     * Put the header and the lines of the parameters whose parents are expanded in the grid.
     */
    private void layoutRows() {
        getChildren().clear();
        int row = 0;
        add(header, 0, row++, getColumnConstraints().size(), 1);
        for (Entry entry : entries) {
            if (!isShown(entry.node)) continue;
            add(entry.name, 0, row);
            if (entry.editor != null) {
                GridPane.setValignment(entry.editor, VPos.TOP);
                add(entry.editor, editorColumn, row);
                if (entry.selector != null) {
                    GridPane.setValignment(entry.selector, VPos.TOP);
                    entry.selector.minHeightProperty().bind(entry.editor.heightProperty());
                    entry.selector.setMaxHeight(USE_PREF_SIZE);
                    add(entry.selector, typeColumn, row);
                }
                final HBox status = new HBox(2, entry.warning, entry.reset);
                status.setAlignment(Pos.CENTER_LEFT);
                status.minHeightProperty().bind(entry.editor.heightProperty());
                status.setMaxHeight(USE_PREF_SIZE);
                GridPane.setValignment(status, VPos.TOP);
                add(status, statusColumn, row);
            }
            row++;
        }
    }

    /**
     * @return whether all the parents of the node are expanded
     */
    private boolean isShown(ParameterNode node) {
        for (ParameterNode parent = node.parent(); parent != null; parent = parent.parent()) {
            if (!names.get(parent).isExpanded()) return false;
        }
        return true;
    }

    /**
     * Show the values which are set, the problems reported by the device and enable the reset buttons.
     */
    private void refresh() {
        final Map<String, String> problems = overrides.getProblems();
        final Set<String> shownProblems = new HashSet<>();
        boolean anySet = false;
        for (Entry entry : entries) {
            final String name = entry.parameterName();
            final boolean set = name != null && overrides.get(name) != null;
            anySet |= set;
            entry.name.setModified(set, !entry.name.isExpanded() && hasValue(entry.node.children));
            if (name == null) continue;
            entry.reset.setVisible(set);
            if (entry.selector != null) {
                entry.selector.markValue(set ? entry.shown.stream().map(AnariParameter::type)
                        .filter(t -> overrides.get(name, t) != null).findFirst().orElse(null) : null);
            }
            final String problem = problems.get(name);
            final boolean visible = problem != null && isShown(entry.node);
            entry.warning.setVisible(visible);
            if (visible) {
                entry.warning.getTooltip().setText(problem);
                shownProblems.add(name);
            }
        }
        resetAll.setDisable(!anySet);
        final List<String> others = new ArrayList<>();
        problems.forEach((name, problem) -> {
            if (!shownProblems.contains(name)) {
                others.add(name.equals(ParameterOverrides.OBJECT_PROBLEM) ? problem : name + " : " + problem);
            }
        });
        banner.setText("\u26A0 " + String.join("\n", others));
        banner.setVisible(!others.isEmpty());
    }

    /**
     * @return whether a value is set on one of the nodes or their children
     */
    private boolean hasValue(List<ParameterNode> nodes) {
        for (ParameterNode node : nodes) {
            if ((!node.variants.isEmpty() && overrides.get(node.variants.getFirst().name()) != null) || hasValue(node.children)) {
                return true;
            }
        }
        return false;
    }

    private static String tooltip(AnariParameter p, boolean managed) {
        final StringBuilder text = new StringBuilder(p.name()).append(" : ").append(p.type().name());
        if (p.required()) text.append(", required");
        if (!p.description().isEmpty()) text.append('\n').append(p.description());
        if (p.defaultValue() != null) text.append("\nDefault : ").append(p.defaultValue());
        if (p.minimum() != null) text.append("\nMinimum : ").append(p.minimum());
        if (p.maximum() != null) text.append("\nMaximum : ").append(p.maximum());
        if (!p.values().isEmpty()) text.append("\nValues : ").append(String.join(", ", p.values()));
        if (managed) text.append("\nSet by the application, a value here replaces it.");
        if (!p.isEditable()) text.append("\nThis type can not be edited here.");
        return text.toString();
    }

    /**
     * Store a value, and clear the editors of the same parameter with another type.
     */
    private void store(AnariParameter p, String text) {
        if (clearing) return;
        overrides.set(p.name(), p.type(), text);
        clearEditors(p.name(), p);
        refresh();
        changed.run();
    }

    /**
     * Remove the value, unless it was set with another type.
     */
    private void remove(AnariParameter p) {
        if (clearing || overrides.get(p.name(), p.type()) == null) return;
        overrides.remove(p.name());
        refresh();
        changed.run();
    }

    /**
     * Remove the value of a parameter and clear its editors.
     */
    private void reset(Entry entry) {
        final String name = entry.parameterName();
        clearEditors(name, null);
        overrides.remove(name);
        refresh();
        changed.run();
    }

    /**
     * Remove all values and clear all editors.
     */
    private void resetAll() {
        boolean removed = false;
        for (Entry entry : entries) {
            final String name = entry.parameterName();
            if (name != null && overrides.get(name) != null) {
                clearEditors(name, null);
                overrides.remove(name);
                removed = true;
            }
        }
        refresh();
        if (removed) changed.run();
    }

    /**
     * Show the default value in the editors of a parameter.
     *
     * @param name name of the parameter
     * @param keep editor which is not cleared, null for none
     */
    private void clearEditors(String name, AnariParameter keep) {
        clearing = true;
        try {
            for (Row row : rows) {
                if (row.parameter != keep && row.parameter.name().equals(name)) row.clear.run();
            }
        } finally {
            clearing = false;
        }
    }

    /**
     * Store a value written as text, or remove the value if the text is blank.
     *
     * @return the reason why the text is not valid, or null if it was stored or removed
     */
    private String commitText(AnariParameter p, String text) {
        if (text == null || text.isBlank()) {
            remove(p);
            return null;
        }
        try {
            p.validate(text);
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
        if (!text.equals(overrides.get(p.name(), p.type()))) store(p, text);
        return null;
    }

    /**
     * Show or hide the error of an invalid value.
     *
     * @param tooltip tooltip of the editor
     * @param tooltipText text of the tooltip without error
     * @param error the error, null if none
     * @param fields fields showing the error
     */
    private static void showError(Tooltip tooltip, String tooltipText, String error, List<? extends Node> fields) {
        tooltip.setText(error == null ? tooltipText : tooltipText + "\n\nInvalid value : " + error);
        fields.forEach(field -> field.setStyle(error == null ? "" : ERROR_STYLE));
    }

    /**
     * @param tooltip tooltip of the editor, shows the error of an invalid value
     * @param tooltipText text of the editor tooltip, restored after an invalid value
     */
    private Region editor(AnariParameter p, Tooltip tooltip, String tooltipText) {
        if (!p.isEditable()) {
            final Label label = new Label("not editable");
            label.setDisable(true);
            label.setTooltip(tooltip);
            return label;
        }
        final String current = overrides.get(p.name(), p.type());
        if (p.type() == DataType.BOOL) {
            final BooleanSwitch choice = new BooleanSwitch(p, current, value -> {
                if (value == null) {
                    remove(p);
                } else {
                    store(p, value);
                }
            });
            choice.getChildren().forEach(button -> ((Labeled) button).setTooltip(tooltip));
            rows.add(new Row(p, choice::clear));
            return choice;
        }
        if (!p.values().isEmpty()) {
            final ComboBox<String> choice = new ComboBox<>();
            choice.getItems().add(p.defaultValue() == null ? DEFAULT_CHOICE : DEFAULT_CHOICE + " " + p.defaultValue());
            choice.getItems().addAll(p.values());
            choice.setTooltip(tooltip);
            choice.getSelectionModel().select(current == null ? 0 : Math.max(0, choice.getItems().indexOf(current)));
            choice.getSelectionModel().selectedIndexProperty().addListener((obs, o, n) -> {
                if (n.intValue() <= 0) {
                    remove(p);
                } else {
                    store(p, choice.getItems().get(n.intValue()));
                }
            });
            rows.add(new Row(p, () -> choice.getSelectionModel().select(0)));
            return choice;
        }
        if (p.type() != DataType.STRING && p.type().nbComponent > 1) {
            final VectorField vector = new VectorField(p, tooltip);
            vector.setText(current);
            final Runnable commit = () -> showError(tooltip, tooltipText, commitText(p, vector.getText()), vector.fields());
            vector.setOnCommit(commit);
            rows.add(new Row(p, () -> {
                vector.setText(null);
                showError(tooltip, tooltipText, null, vector.fields());
            }));
            final ColorField color = ColorField.create(p, vector, commit);
            return (color != null) ? color : vector;
        }
        final TextField field = new TextField(current == null ? "" : current);
        field.setPromptText(p.defaultValue() == null ? "default" : p.defaultValue());
        field.setTooltip(tooltip);
        final Runnable commit = () -> showError(tooltip, tooltipText, commitText(p, field.getText()), List.of(field));
        field.setOnAction(e -> commit.run());
        field.focusedProperty().addListener((obs, o, focused) -> {
            if (!focused) commit.run();
        });
        rows.add(new Row(p, () -> {
            field.clear();
            showError(tooltip, tooltipText, null, List.of(field));
        }));
        final NumberSlider slider = NumberSlider.create(p, field, commit);
        return (slider != null) ? slider : field;
    }
}
