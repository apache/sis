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
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.apache.sis.anari.api.DataType;

/**
 * Small toggle buttons choosing the type of a parameter accepting several types, and the area showing the editor of that type.
 * The buttons and the editor are in separate columns, so the editors of all parameters are aligned.
 *
 * <ul>
 *   <li>Choosing a type only shows its editor : the value stays the one set last, in any type.</li>
 *   <li>The button of the type holding the value has a dot.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
final class TypeSelector extends PillGroup {

    private final List<DataType> types;
    /** Area showing the editor of the selected type. */
    private final StackPane editor = new StackPane();

    /**
     * @param types types accepted by the parameter
     * @param editors editor of each type
     * @param tooltips tooltip of each type
     * @param name label of the parameter name, its tooltip is the one of the selected type
     * @param selected index of the type shown first
     */
    TypeSelector(List<DataType> types, List<Region> editors, List<Tooltip> tooltips, Label name, int selected) {
        super(types.stream().map(TypeSelector::shortName).toList(),
              types.stream().map(DataType::name).toList(), SMALL_STYLE, selected,
              index -> {
                  ((StackPane) editors.get(index).getParent()).getChildren().forEach(n -> n.setVisible(n == editors.get(index)));
                  name.setTooltip(tooltips.get(index));
              });
        this.types = types;
        editor.setAlignment(Pos.CENTER_LEFT);
        editor.setMaxWidth(Double.MAX_VALUE);
        editor.getChildren().addAll(editors);
        for (int i = 0; i < editors.size(); i++) {
            editors.get(i).setVisible(i == selected);
        }
        name.setTooltip(tooltips.get(selected));
    }

    /**
     * @return area showing the editor of the selected type
     */
    Region editor() {
        return editor;
    }

    /**
     * Show which type holds the value.
     *
     * @param type type of the value, null if no value is set
     */
    void markValue(DataType type) {
        mark(types.indexOf(type));
    }

    /**
     * Short text of a type, for example {@code f32} for {@code FLOAT32} or {@code f32x3} for {@code FLOAT32_VEC3}.
     */
    static String shortName(DataType type) {
        if (type == DataType.STRING) return "str";
        return type.name().toLowerCase(Locale.ROOT)
                .replace("float", "f").replace("uint", "u").replace("int", "i").replace("_vec", "x");
    }
}
