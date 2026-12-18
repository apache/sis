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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.introspection.AnariParameter;
import org.apache.sis.anari.mapping.ColorConversion;

/**
 * Color picker next to the fields of a color parameter. The values of the parameter are linear :
 * the picker shows their sRGB encoded color, and the picked color is converted to linear values.
 *
 * <ul>
 *   <li>A parameter is a color if it has 3 or 4 floating point components, and its name contains
 *       {@code color} or {@code albedo}, or is {@code emissive} or {@code background},
 *       or its range is 0 to 1 for all components.</li>
 *   <li>Values above 1, for example an emissive color, are shown clamped in the picker.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
final class ColorField extends HBox {

    /** Number of decimals of the values set with the picker. */
    private static final int DECIMALS = 4;

    private final ColorPicker picker = new ColorPicker();
    private final VectorField vector;
    private final boolean alpha;
    /** Color shown when no value is set. */
    private final String defaultValue;
    /** True while the picker shows the value of the fields. */
    private boolean syncing;

    /**
     * @param p the color parameter
     * @param vector fields of the components
     * @param commit stores the value of the fields
     */
    private ColorField(AnariParameter p, VectorField vector, Runnable commit) {
        super(6);
        this.vector = vector;
        alpha = p.type().nbComponent == 4;
        defaultValue = p.defaultValue();
        picker.setStyle("-fx-color-label-visible: false;");
        picker.setTooltip(new Tooltip("Pick a color : the values are linear, the picker shows their sRGB color."));
        picker.setFocusTraversable(false);
        setAlignment(Pos.CENTER_LEFT);
        setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(vector, Priority.ALWAYS);
        getChildren().addAll(picker, vector);
        showText();
        picker.valueProperty().addListener((obs, old, color) -> {
            if (syncing || color == null) return;
            vector.setText(format(color));
            commit.run();
        });
        for (TextField field : vector.fields()) {
            field.textProperty().addListener((obs, old, text) -> showText());
        }
    }

    /**
     * Create a color picker for a parameter.
     *
     * @return the picker with the fields, or null if the parameter is not a color
     */
    static ColorField create(AnariParameter p, VectorField vector, Runnable commit) {
        return isColor(p) ? new ColorField(p, vector, commit) : null;
    }

    static boolean isColor(AnariParameter p) {
        final DataType type = p.type();
        if (!p.isEditable() || (type.nbComponent != 3 && type.nbComponent != 4)
                || (type.primitiveClass != float.class && type.primitiveClass != double.class)) {
            return false;
        }
        final String name = p.name().substring(p.name().lastIndexOf(ParameterNode.SEPARATOR) + 1).toLowerCase(Locale.ROOT);
        return name.contains("color") || name.contains("albedo") || name.equals("emissive") || name.equals("background")
                || (isUnitBound(p.minimum(), 0, type.nbComponent) && isUnitBound(p.maximum(), 1, type.nbComponent));
    }

    /**
     * @return whether the text has the given number of components, all equal to the given value
     */
    private static boolean isUnitBound(String text, double value, int count) {
        if (text == null) return false;
        final String[] parts = text.strip().split("[\\s,;]+");
        if (parts.length != count) return false;
        try {
            for (String part : parts) {
                if (Double.parseDouble(part) != value) return false;
            }
        } catch (NumberFormatException ex) {
            return false;
        }
        return true;
    }

    /**
     * Show in the picker the color of the fields, or the default color if the fields are empty or invalid.
     */
    private void showText() {
        final String text = vector.getText();
        Color color = parse(text.isEmpty() ? defaultValue : text);
        if (color == null) color = Color.WHITE;
        syncing = true;
        try {
            picker.setValue(color);
        } finally {
            syncing = false;
        }
    }

    /**
     * @return the sRGB color of linear values, null if the text is not a color
     */
    private Color parse(String text) {
        if (text == null || text.isBlank()) return null;
        final String[] parts = text.strip().split("[\\s,;]+");
        if (parts.length != (alpha ? 4 : 3)) return null;
        final float[] c = new float[4];
        c[3] = 1;
        try {
            for (int i = 0; i < parts.length; i++) {
                c[i] = (float) Math.max(0, Math.min(1, Double.parseDouble(parts[i])));
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        final java.awt.Color srgb = ColorConversion.linearToSrgb(new java.awt.Color(c[0], c[1], c[2], c[3]));
        final float[] s = srgb.getRGBComponents(null);
        return Color.color(s[0], s[1], s[2], s[3]);
    }

    /**
     * @return the linear values of a sRGB color, separated by spaces
     */
    private String format(Color color) {
        final java.awt.Color linear = ColorConversion.srgbToLinear(new java.awt.Color(
                (float) color.getRed(), (float) color.getGreen(), (float) color.getBlue(), (float) color.getOpacity()));
        final float[] c = linear.getRGBComponents(null);
        final StringBuilder text = new StringBuilder();
        for (int i = 0; i < (alpha ? 4 : 3); i++) {
            if (i > 0) text.append(' ');
            text.append(BigDecimal.valueOf(c[i]).setScale(DECIMALS, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
        }
        return text.toString();
    }
}
