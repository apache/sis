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
package org.apache.sis.gui.coverage;

import java.util.Locale;
import java.util.Objects;
import javafx.scene.control.ChoiceBox;
import javafx.util.StringConverter;
import org.apache.sis.image.Aggregation;
import org.apache.sis.image.Interpolation;
import org.apache.sis.image.ResamplingMethod;
import org.apache.sis.util.resources.Vocabulary;


/**
 * Gives a localized {@link String} instance for a given {@link ResamplingMethod} and conversely.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
final class InterpolationConverter extends StringConverter<ResamplingMethod> {
    /**
     * Creates the controls for choosing an interpolation method on the given canvas.
     *
     * @param  view  the canvas for which to create a button for selecting the interpolation method.
     * @return a button for applying an interpolation method on the given view.
     */
    static ChoiceBox<ResamplingMethod> button(final CoverageCanvas view) {
        final var b = new ChoiceBox<ResamplingMethod>();
        b.setConverter(new InterpolationConverter(view.getLocale()));
        b.getItems().setAll(METHODS);
        b.getSelectionModel().select(view.getResamplingMethod());
        view.resamplingMethodProperty.bind(b.getSelectionModel().selectedItemProperty());
        return b;
    }

    /**
     * The interpolation and aggregation methods supported by this converter.
     */
    private static final ResamplingMethod[] METHODS = {
        Interpolation.NEAREST,
        Interpolation.BILINEAR,
        Interpolation.LANCZOS,
        Aggregation.RASTER_SPACE_WEIGHTING
    };

    /**
     * Keys of localized names for each {@link #METHODS} element.
     */
    private static final short[] VOCABULARIES = {
        Vocabulary.Keys.NearestNeighbor,
        Vocabulary.Keys.BilinearInterpolation,
        0,
        Vocabulary.Keys.RasterSpaceWeighting
    };

    /**
     * The locale to use for string representation.
     */
    private final Locale locale;

    /**
     * Creates a new converter for the given locale.
     */
    private InterpolationConverter(final Locale locale) {
        this.locale = locale;
    }

    /**
     * Returns a string representation of the given item.
     */
    @Override
    public String toString(final ResamplingMethod item) {
        for (int i=0; i<METHODS.length; i++) {
            if (METHODS[i].equals(item)) {
                final short key = VOCABULARIES[i];
                if (key != 0) {
                    return Vocabulary.forLocale(locale).getString(key);
                } else if (item == Interpolation.LANCZOS) {
                    return "Lanczos";
                }
            }
        }
        return Objects.toString(item);
    }

    /**
     * Returns the interpolation for the given text.
     */
    @Override
    public ResamplingMethod fromString(final String text) {
        final Vocabulary vocabulary = Vocabulary.forLocale(locale);
        for (int i=0; i<VOCABULARIES.length; i++) {
            final short key = VOCABULARIES[i];
            final ResamplingMethod item = METHODS[i];
            if ((key != 0 && vocabulary.getString(key).equalsIgnoreCase(text))
                                    || item.toString().equalsIgnoreCase(text))
            {
                return item;
            }
        }
        return null;
    }
}
