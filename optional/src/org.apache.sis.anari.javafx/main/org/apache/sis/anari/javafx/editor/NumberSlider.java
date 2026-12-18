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
import javafx.geometry.Pos;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.introspection.AnariParameter;

/**
 * Slider next to the text field of a number parameter, the field shows the value of the slider.
 * The field keeps the editing rules of the other parameters : an empty field leaves the parameter
 * to its default value, and the slider is then at the default value. A double click on the slider
 * goes back to the default value.
 *
 * <ul>
 *   <li>The range is the minimum and maximum given by the device. A missing bound is guessed from
 *       the default value, and moved when a value outside of the range is typed in the field.</li>
 *   <li>Parameters with several components, and parameters without range whose default value is
 *       very large, have no slider.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
final class NumberSlider extends HBox {

    /** Default values beyond this magnitude are not a usable slider bound, for example 1E20 used as infinity. */
    private static final double MAX_GUESSED_BOUND = 1E6;

    /** Smallest span of a guessed range, for integer and floating point types. */
    private static final double MIN_INTEGER_SPAN = 10, MIN_FLOAT_SPAN = 1;

    /** Number of significant digits of the values set with the slider. */
    private static final int SIGNIFICANT_DIGITS = 3;

    /** Range of the slider, whether each bound is given by the device. */
    record Range(double minimum, double maximum, boolean fixedMinimum, boolean fixedMaximum) {}

    private final Slider slider;
    private final TextField field;
    private final boolean integral;
    private final Range range;
    /** Position of the slider when no value is set. */
    private final double defaultValue;
    /** True while the slider and the field are updated from each other. */
    private boolean syncing;

    /**
     * @param commit stores the text of the field, called after each move of the slider
     */
    private NumberSlider(AnariParameter p, Range range, TextField field, Runnable commit) {
        super(6);
        this.field = field;
        this.range = range;
        integral = isIntegral(p.type());
        defaultValue = parse(p.defaultValue(), range.minimum());
        slider = new Slider(range.minimum(), range.maximum(), defaultValue);
        if (integral) {
            slider.setMajorTickUnit(1);
            slider.setMinorTickCount(0);
            slider.setSnapToTicks(true);
            slider.setBlockIncrement(1);
        } else {
            slider.setBlockIncrement((range.maximum() - range.minimum()) / 100);
        }
        slider.setTooltip(field.getTooltip());
        slider.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(slider, Priority.ALWAYS);
        field.setPrefColumnCount(7);
        field.setMaxWidth(USE_PREF_SIZE);
        setAlignment(Pos.CENTER_LEFT);
        setMaxWidth(Double.MAX_VALUE);
        getChildren().addAll(slider, field);
        showText(field.getText());
        slider.valueProperty().addListener((obs, o, value) -> {
            if (syncing) return;
            syncing = true;
            try {
                field.setText(format(value.doubleValue()));
            } finally {
                syncing = false;
            }
            commit.run();
        });
        field.textProperty().addListener((obs, o, text) -> {
            if (!syncing) showText(text);
        });
        //a double click goes back to the default value
        slider.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                field.setText("");
                commit.run();
            }
        });
    }

    /**
     * Create a slider for a parameter.
     *
     * @param p the parameter edited by the field
     * @param field text field of the parameter, with its tooltip
     * @param commit stores the text of the field
     * @return the slider with the field, or null if the parameter has no slider
     */
    static NumberSlider create(AnariParameter p, TextField field, Runnable commit) {
        final Range range = range(p);
        return (range == null) ? null : new NumberSlider(p, range, field, commit);
    }

    /**
     * Compute the range of the slider of a parameter.
     *
     * @return the range, or null if the parameter has no slider
     */
    static Range range(AnariParameter p) {
        final DataType type = p.type();
        if (!p.isEditable() || type == DataType.BOOL || type == DataType.STRING || type.nbComponent != 1) {
            return null;
        }
        final double minimum = parse(p.minimum(), Double.NaN);
        final double maximum = parse(p.maximum(), Double.NaN);
        final boolean fixedMinimum = Double.isFinite(minimum);
        final boolean fixedMaximum = Double.isFinite(maximum);
        final double def = parse(p.defaultValue(), Double.NaN);
        if (!(fixedMinimum && fixedMaximum) && Math.abs(def) > MAX_GUESSED_BOUND) {
            return null;
        }
        final double span = isIntegral(type) ? MIN_INTEGER_SPAN : MIN_FLOAT_SPAN;
        double lower = minimum;
        if (!fixedMinimum) {
            lower = (def < 0) ? 2 * def : 0;
            if (type.name().startsWith("U")) lower = 0;
            if (fixedMaximum && lower >= maximum) lower = maximum - span;
        }
        double upper = maximum;
        if (!fixedMaximum) {
            upper = lower + Math.max(2 * ((Double.isNaN(def) ? lower : def) - lower), span);
        }
        return (lower < upper) ? new Range(lower, upper, fixedMinimum, fixedMaximum) : null;
    }

    private static boolean isIntegral(DataType type) {
        return type.primitiveClass != float.class && type.primitiveClass != double.class;
    }

    /**
     * @return the number written in the text, or the fallback if the text is null or not a number
     */
    private static double parse(String text, double fallback) {
        if (text == null || text.isBlank()) return fallback;
        try {
            final double value = Double.parseDouble(text.strip());
            return Double.isNaN(value) ? fallback : value;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /**
     * Write a value of the slider, rounded to the precision of the slider.
     */
    String format(double value) {
        if (integral) return Long.toString(Math.round(value));
        final double span = slider.getMax() - slider.getMin();
        final int decimals = Math.max(0, SIGNIFICANT_DIGITS - (int) Math.floor(Math.log10(span)));
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /**
     * Move the slider to the value written in the field, extending the guessed bounds if needed.
     */
    private void showText(String text) {
        final double value = parse(text, defaultValue);
        syncing = true;
        try {
            if (!range.fixedMinimum() && value < slider.getMin()) slider.setMin(value);
            if (!range.fixedMaximum() && value > slider.getMax()) slider.setMax(value);
            slider.setValue(value);
        } finally {
            syncing = false;
        }
    }
}
