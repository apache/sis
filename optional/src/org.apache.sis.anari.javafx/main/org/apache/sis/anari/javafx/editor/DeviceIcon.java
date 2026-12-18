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

import java.io.InputStream;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * Small logo of an ANARI device. An image {@code devices/<name>.png} next to this class is used
 * if it exists, otherwise a badge with the color of the device vendor and short initials.
 * Must be used on the JavaFX thread.
 *
 * @author Johann Sorel
 */
public final class DeviceIcon {

    /** Badge of a device : initials and vendor color. */
    private record Badge(String text, String color) {}

    private static final String KHRONOS = "#cc3333";
    private static final String NVIDIA = "#5f9a00";
    private static final Map<String, Badge> BADGES = Map.ofEntries(
            Map.entry("helide",     new Badge("He", KHRONOS)),
            Map.entry("halcyon",    new Badge("Hc", KHRONOS)),
            Map.entry("helide_gpu", new Badge("HG", KHRONOS)),
            Map.entry("visrtx",     new Badge("RTX", NVIDIA)),
            Map.entry("visgl",      new Badge("GL", NVIDIA)),
            Map.entry("barney",     new Badge("Ba", NVIDIA)),
            Map.entry("ospray",     new Badge("OS", "#0071c5")),     //Intel
            Map.entry("cycles",     new Badge("Cy", "#e87d0d")),     //Blender
            Map.entry("photon",     new Badge("Ph", "#6a1b9a")),
            Map.entry("halogen",    new Badge("Hg", "#4285f4")),     //Filament, Google
            Map.entry("webgpu",     new Badge("WG", "#005a9c")),     //W3C
            Map.entry("viskores",   new Badge("Vk", "#1f6f8b")),
            Map.entry("rpr",        new Badge("PR", "#d81f26")),     //AMD
            Map.entry("hydra",      new Badge("USD", "#3d6f9e")));   //OpenUSD

    private DeviceIcon() {
    }

    /**
     * @param name device library name
     * @param size width and height in pixels
     * @return a new node showing the device logo
     */
    public static Node create(String name, double size) {
        try (InputStream in = DeviceIcon.class.getResourceAsStream("devices/" + name + ".png")) {
            if (in != null) {
                final ImageView view = new ImageView(new Image(in, size, size, true, true));
                view.setFitWidth(size);
                view.setFitHeight(size);
                return view;
            }
        } catch (Exception ex) {
            //use the badge
        }
        Badge badge = BADGES.get(name);
        if (badge == null) {
            final String initials = name.length() > 2 ? name.substring(0, 2) : name;
            badge = new Badge(Character.toUpperCase(initials.charAt(0)) + initials.substring(1), "#707070");
        }
        final Rectangle background = new Rectangle(size, size, Color.web(badge.color()));
        background.setArcWidth(size * 0.4);
        background.setArcHeight(size * 0.4);
        final Label text = new Label(badge.text());
        text.setTextFill(Color.WHITE);
        //three letters need a smaller font to fit
        text.setFont(Font.font(null, FontWeight.BOLD, size * (badge.text().length() > 2 ? 0.36 : 0.46)));
        final StackPane icon = new StackPane(background, text);
        icon.setMinSize(size, size);
        icon.setMaxSize(size, size);
        return icon;
    }
}
