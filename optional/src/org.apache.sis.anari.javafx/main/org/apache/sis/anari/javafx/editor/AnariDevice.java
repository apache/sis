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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.Anari;
import org.apache.sis.anari.javafx.AnariPane;

/**
 * An ANARI device library rendering images.
 *
 * @param name library name, the shared library is {@code libanari_library_<name>.so}
 * @param label name for display
 * @param description speed and technology of the device, for display
 * @param state availability on this machine
 * @author Johann Sorel
 */
public record AnariDevice(String name, String label, String description, State state) {

    public enum State {
        /** Installed and working. */
        AVAILABLE("available"),
        /** Installed, test in progress. */
        CHECKING("checking..."),
        /** Library not found. */
        NOT_INSTALLED("not installed"),
        /** Library found but it can not render on this machine. */
        NOT_SUPPORTED("not supported");

        private final String text;

        State(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.javafx.editor");

    /** Name and description of a known device library. */
    private record Info(String label, String description) {}

    /**
     * Known device libraries, in display order. The description starts with the speed :
     * real time (rasterization or GPU ray tracing), interactive, or slow (path tracing converging
     * over many frames), then the technology.
     */
    private static final Map<String, Info> KNOWN = new LinkedHashMap<>();
    static {
        known("helide",     "Helide",           "Interactive · CPU ray casting (Embree), SDK reference, no lights");
        known("helide_gpu", "Helide GPU",       "Real time · GPU rasterization (SDL_gpu, Vulkan), experimental");
        known("halcyon",    "Halcyon",          "Interactive to slow · CPU ray and path tracing (Embree, ISPC)");
        known("visgl",      "VisGL",            "Real time · GPU rasterization (OpenGL, EGL)");
        known("visrtx",     "VisRTX",           "Real time · NVIDIA GPU ray tracing (CUDA, OptiX)");
        known("halogen",    "Halogen",          "Real time · GPU rasterization with Google Filament (Vulkan), shadows");
        known("webgpu",     "WebGPU",           "Real time · GPU rasterization (WebGPU with Google Dawn, Vulkan), experimental, matte materials");
        known("ospray",     "OSPRay",           "Interactive to slow · CPU ray and path tracing (Intel Embree, ISPC)");
        known("barney",     "Barney",           "Real time · multi-GPU ray tracing (CUDA, OptiX)");
        known("cycles",     "Cycles",           "Slow · Blender path tracing on CPU or NVIDIA GPU (OptiX)");
        known("photon",     "Photon",           "Slow · Kokkos path tracing on NVIDIA GPU (CUDA), experimental");
        known("viskores",   "Viskores",         "Interactive · ray tracing with Viskores worklets (CPU, OpenMP), experimental, matte materials, no lights");
        known("rpr",        "Radeon ProRender", "Slow · AMD path tracing on GPU");
        known("hydra",      "Hydra",            "Depends on the delegate · OpenUSD Hydra render delegates");
    }

    private static void known(String name, String label, String description) {
        KNOWN.put(name, new Info(label, description));
    }

    /** Number of lines of the test output logged when a device test fails. */
    private static final int LOGGED_OUTPUT_LINES = 20;

    /** Description of the device libraries the application does not know. */
    private static final String UNKNOWN_DESCRIPTION = "Unknown device";

    /**
     * Libraries which do not render images by themselves : debug layer, null device,
     * empty example device of the SDK, TCP passthrough needing a server.
     */
    private static final Set<String> UTILITIES = Set.of("debug", "sink", "hecore", "remote");

    /**
     * Maximum time for a device test. The first use of a GPU device may compile its shaders, until they
     * are in the driver cache : VisRTX compiles its OptiX modules in about 100 s on a GTX 1070, again
     * after each VisRTX build or driver update. A test stopped before the end does not fill the cache,
     * so a too short time makes the device never available.
     */
    static final long PROBE_TIMEOUT_SECONDS = 300;

    /** Device tests running, stopped when the application exits : they hold GPU memory. */
    private static final Set<Process> RUNNING = ConcurrentHashMap.newKeySet();
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Process process : RUNNING) process.destroyForcibly();
        }, "anari-device-test-cleanup"));
    }

    public boolean available() {
        return state == State.AVAILABLE;
    }

    public AnariDevice withState(State state) {
        return new AnariDevice(name, label, description, state);
    }

    /**
     * List known devices and the other device libraries found on this machine.
     * Installed devices are in {@link State#CHECKING} state, use {@link #probe(String)} to test them.
     */
    public static List<AnariDevice> list() {
        final List<AnariDevice> devices = new ArrayList<>();
        for (Map.Entry<String, Info> entry : KNOWN.entrySet()) {
            final String name = entry.getKey();
            final Info info = entry.getValue();
            devices.add(new AnariDevice(name, info.label(), info.description(),
                    AnariPane.isLibraryAvailable(name) ? State.CHECKING : State.NOT_INSTALLED));
        }
        for (String name : AnariPane.findLibraries()) {
            if (!KNOWN.containsKey(name) && !UTILITIES.contains(name)) {
                devices.add(new AnariDevice(name, name, UNKNOWN_DESCRIPTION, State.CHECKING));
            }
        }
        return devices;
    }

    /**
     * Test if a device library can render on this machine.
     * The test runs in a separate process since a failing device may abort the JVM.
     * This method blocks until the test ends.
     *
     * @return {@link State#AVAILABLE} or {@link State#NOT_SUPPORTED}
     */
    public static State probe(String name) {
        final String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
        final List<String> command = new ArrayList<>(List.of(java));
        //same JavaFX rendering pipeline as this process
        final String prism = System.getProperty("prism.order");
        if (prism != null) command.add("-Dprism.order=" + prism);
        //same ANARI library, for example a bundle given with -Danari.library
        final String anari = System.getProperty("anari.library");
        if (anari != null) command.add("-Danari.library=" + anari);
        command.addAll(launch(AnariDeviceProbe.class));
        command.add(name);
        final ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Path output = null, crash = null;
        try {
            //kept in a file, logged when the test fails
            output = Files.createTempFile("anari-device-test-" + name, ".log");
            builder.redirectOutput(output.toFile());
            //a device aborting the JVM must not leave a file in the current folder
            crash = Files.createTempFile("anari-device-crash-" + name, ".log");
            command.add(1, "-XX:ErrorFile=" + crash);
            final Process process = builder.start();
            RUNNING.add(process);
            try {
                if (!process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    LOGGER.info("ANARI device " + name + " test timed out after " + PROBE_TIMEOUT_SECONDS + " s" + tail(output));
                    return State.NOT_SUPPORTED;
                }
            } finally {
                RUNNING.remove(process);
            }
            final int code = process.exitValue();
            if (code != 0) {
                LOGGER.info("ANARI device " + name + " can not render on this machine, test exit code " + code + tail(output));
                return State.NOT_SUPPORTED;
            }
            return State.AVAILABLE;
        } catch (Exception ex) {
            LOGGER.log(Level.WARNING, "Failed to test ANARI device " + name, ex);
            return State.NOT_SUPPORTED;
        } finally {
            for (Path file : new Path[] {output, crash}) {
                if (file == null) continue;
                try {
                    Files.deleteIfExists(file);
                } catch (IOException ex) {
                    //a temporary file left
                }
            }
        }
    }

    /**
     * @param main class to run in another process
     * @return options running the class with the module path or class path of this process
     */
    static List<String> launch(Class<?> main) {
        final List<String> options = new ArrayList<>();
        final String classPath = System.getProperty("java.class.path", "");
        if (!classPath.isEmpty()) options.addAll(List.of("-cp", classPath));
        final Module module = main.getModule();
        if (module.isNamed()) {
            options.add("--enable-native-access=" + Anari.class.getModule().getName());
            options.addAll(List.of("--module-path", System.getProperty("jdk.module.path", "")));
            options.addAll(List.of("--module", module.getName() + '/' + main.getName()));
        } else {
            options.add("--enable-native-access=ALL-UNNAMED");
            options.add(main.getName());
        }
        return options;
    }

    /**
     * @param output output of a device test
     * @return the last lines of the output, each on a new line, empty if they can not be read
     */
    static String tail(Path output) {
        try {
            final String[] lines = new String(Files.readAllBytes(output), StandardCharsets.UTF_8).split("\\R");
            final StringBuilder text = new StringBuilder();
            for (String line : Arrays.copyOfRange(lines, Math.max(0, lines.length - LOGGED_OUTPUT_LINES), lines.length)) {
                if (!line.isBlank()) text.append(System.lineSeparator()).append("  | ").append(line);
            }
            return text.toString();
        } catch (IOException ex) {
            return "";
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
