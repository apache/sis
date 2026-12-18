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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests {@link AnariDevice}.
 *
 * @author Johann Sorel
 */
public class AnariDeviceTest {

    /**
     * The last lines of a failed device test are logged, the blank ones omitted.
     */
    @Test
    public void testTail(@TempDir Path folder) throws Exception {
        final List<String> lines = new ArrayList<>();
        for (int i = 1; i <= 30; i++) lines.add(i == 25 ? "" : "line " + i);
        final Path output = Files.write(folder.resolve("test.log"), lines);
        final String tail = AnariDevice.tail(output);
        assertFalse(tail.contains("line 10" + System.lineSeparator()), tail);
        assertTrue(tail.contains("  | line 11"), tail);
        assertTrue(tail.endsWith("  | line 30"), tail);
        assertEquals(19, tail.split(System.lineSeparator()).length - 1, "20 lines, one blank");
        assertEquals("", AnariDevice.tail(folder.resolve("missing.log")));
    }

    /**
     * The test process runs the class with the same path as this process.
     */
    @Test
    public void testLaunch() {
        final List<String> options = AnariDevice.launch(AnariDeviceProbe.class);
        if (AnariDeviceProbe.class.getModule().isNamed()) {
            assertTrue(options.contains("--enable-native-access=org.apache.sis.anari"), options.toString());
            assertEquals("org.apache.sis.anari.javafx/org.apache.sis.anari.javafx.editor.AnariDeviceProbe", options.getLast());
        } else {
            assertTrue(options.contains("--enable-native-access=ALL-UNNAMED"), options.toString());
            assertEquals("org.apache.sis.anari.javafx.editor.AnariDeviceProbe", options.getLast());
        }
    }
}
