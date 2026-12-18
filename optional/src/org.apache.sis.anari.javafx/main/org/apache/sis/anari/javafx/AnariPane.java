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
package org.apache.sis.anari.javafx;

import java.lang.foreign.Arena;
import java.nio.ByteBuffer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import org.apache.sis.anari.Anari;
import org.apache.sis.anari.api.AnariOO;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Frame;
import org.apache.sis.anari.api.FrameChannel;
import org.apache.sis.anari.api.Library;

/**
 * JavaFX node showing the frames rendered by an {@link AnariHandler}.
 *
 * The device is created and used on a rendering thread owned by the pane : the handler device methods,
 * {@link AnariHandler#repaint repaint} and the device changes run on it. The rendered pixels are copied
 * in a pixel buffer reused between frames, on the JavaFX thread. Call {@link #dispose()} when the pane
 * is not used anymore, to release the device and stop the rendering thread.
 *
 * @author Johann Sorel
 */
public final class AnariPane extends StackPane {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.javafx");

    /** Device library used when none is specified. */
    public static final String DEFAULT_LIBRARY = "helide";
    private static final String LIBRARY_PREFIX = "libanari_library_";
    private static final String LIBRARY_SUFFIX = ".so";

    /**
     * The ANARI library, loaded on first use : the pane class can be used to search the device
     * libraries even when the ANARI library can not be loaded. A failed loading is tried again
     * at the next use, for example once the library is installed. Guarded by the class.
     */
    private static Anari anari;

    /**
     * Device libraries loaded by all panes, never unloaded : some devices do not support it.
     * Access synchronized on the map.
     */
    private static final Map<String, Library> LIBRARIES = new HashMap<>();

    private final ImageView imageView = new ImageView();
    /** Rendering thread, a daemon : the application can exit without disposing the pane. */
    private final ExecutorService service = Executors.newSingleThreadExecutor(r -> {
        final Thread thread = new Thread(r, "anari-render");
        thread.setDaemon(true);
        return thread;
    });

    private final AtomicBoolean needRepaint = new AtomicBoolean(false);
    private final TimerState timer = new TimerState();

    /** Size of the pane, updated on the JavaFX thread, read by the rendering thread. */
    private volatile int viewWidth, viewHeight;

    private volatile String libraryName = DEFAULT_LIBRARY;
    /** Set when the pane is disposed, no frame is rendered anymore. */
    private volatile boolean disposed;
    /** Device and handler, rendering thread only. */
    private Device device;
    private AnariHandler handler;
    /** Receive the devices in use, called on the rendering thread. */
    private final List<Consumer<Device>> deviceListeners = new CopyOnWriteArrayList<>();

    /** Pixels of the last rendered frame waiting to be displayed, guarded by {@link #stagingLock}. */
    private final Object stagingLock = new Object();
    private byte[] staging = new byte[0];
    private int stagingWidth, stagingHeight;
    private double fitWidth, fitHeight;
    /**
     * Relative difference of shape below which a frame is stretched to the pane: the frames rendered smaller while
     * the view moves differ by the rounding of their size. A frame of another shape is centered in the pane by the stack pane.
     */
    private static final double ASPECT_TOLERANCE = 0.02;
    private boolean stagingFresh;
    /** Whether a display of the staging pixels is posted on the JavaFX thread. */
    private final AtomicBoolean displayPosted = new AtomicBoolean();
    /** Pixels shown by the image view, JavaFX thread only. */
    private PixelBuffer<ByteBuffer> pixelBuffer;

    public AnariPane() {
        //frame rows go from the bottom
        imageView.setScaleY(-1);
        getChildren().add(imageView);
        widthProperty().addListener((obs, old, value) -> viewWidth = (int) value.doubleValue());
        heightProperty().addListener((obs, old, value) -> viewHeight = (int) value.doubleValue());
    }

    /**
     * @return width of the pane in pixels, can be called from any thread
     */
    public int getViewWidth() {
        return viewWidth;
    }

    /**
     * @return height of the pane in pixels, can be called from any thread
     */
    public int getViewHeight() {
        return viewHeight;
    }

    /**
     * Set the handler rendering the frames. {@link AnariHandler#initialize(AnariPane)} is called on the
     * calling thread, the device is created and given to the handler on the rendering thread.
     * If the device can not be created, the pane stays empty until another library is set with
     * {@link #setLibrary(String)}.
     *
     * @return completed when the handler has a device, or failed with the cause
     */
    public CompletableFuture<Void> setHandler(AnariHandler handler) {
        handler.initialize(this);
        final CompletableFuture<Void> result = new CompletableFuture<>();
        submit(result, () -> {
            if (this.handler != null && device != null) {
                this.handler.release(device);
            }
            this.handler = handler;
            if (device == null) {
                createDevice(libraryName);
            } else {
                handler.initialize(device);
                notifyDevice();
            }
        });
        return result;
    }

    /**
     * Add a listener called on the rendering thread when the handler is initialized with a device, once the
     * handler is initialized. It is also called soon if a device is already in use. Can be called from any thread.
     *
     * @param listener receives the device in use, which must be used only on the rendering thread
     */
    public void addDeviceListener(Consumer<Device> listener) {
        submit(new CompletableFuture<>(), () -> {
            deviceListeners.add(listener);
            if (device != null) notifyDevice(listener);
        });
    }

    /**
     * Remove a listener added with {@link #addDeviceListener addDeviceListener}.
     */
    public void removeDeviceListener(Consumer<Device> listener) {
        submit(new CompletableFuture<>(), () -> deviceListeners.remove(listener));
    }

    private void notifyDevice() {
        deviceListeners.forEach(this::notifyDevice);
    }

    private void notifyDevice(Consumer<Device> listener) {
        try {
            listener.accept(device);
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Device listener failed", ex);
        }
    }

    /**
     * Run a task on the rendering thread, then request a frame.
     */
    private void submit(CompletableFuture<Void> result, ThrowingTask task) {
        if (disposed) {
            result.completeExceptionally(new IllegalStateException("The pane is disposed"));
            return;
        }
        try {
            service.execute(() -> {
                try {
                    task.run();
                    result.complete(null);
                } catch (Throwable ex) {
                    result.completeExceptionally(ex);
                }
                repaint();
            });
        } catch (RejectedExecutionException ex) {
            result.completeExceptionally(ex);
        }
    }

    @FunctionalInterface
    private interface ThrowingTask {
        void run() throws Throwable;
    }

    private static Library loadLibrary(String name) throws Throwable {
        synchronized (LIBRARIES) {
            Library lib = LIBRARIES.get(name);
            if (lib == null) {
                lib = new AnariOO(getAnari(), Arena.global()).loadLibrary(name, null);
                LIBRARIES.put(name, lib);
            }
            return lib;
        }
    }

    /**
     * @return name of the device library in use
     */
    public String getLibrary() {
        return libraryName;
    }

    /**
     * Change the device library, for example "helide" or "visrtx".
     *
     * The change is made on the rendering thread : the handler releases its objects
     * for the current device, then it is initialized with a device of the new library.
     * If the new library can not be used, the previous one is restored.
     * Before a handler is set, this method only selects the library to use.
     *
     * @param name library name, the shared library is {@code libanari_library_<name>.so}
     * @return completed when the new device is in use, or failed with the cause
     */
    public CompletableFuture<Void> setLibrary(String name) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        submit(result, () -> {
            if (handler == null) {
                libraryName = name;
                return;
            }
            if (name.equals(libraryName) && device != null) {
                return;
            }
            final String previous = libraryName;
            final boolean hadDevice = device != null;
            try {
                switchDevice(name);
            } catch (Throwable ex) {
                if (hadDevice) {
                    try {
                        switchDevice(previous);
                    } catch (Throwable restore) {
                        ex.addSuppressed(restore);
                    }
                }
                throw ex;
            }
        });
        return result;
    }

    /**
     * Release current device and create a new one, called on the rendering thread.
     */
    private void switchDevice(String name) throws Throwable {
        if (device != null) {
            handler.release(device);
            device.release();
            device = null;
        }
        createDevice(name);
    }

    /**
     * Create a device of the given library and give it to the handler, called on the rendering thread.
     */
    private void createDevice(String name) throws Throwable {
        final Device dev = loadLibrary(name).newDevice("default").commit();
        device = dev;
        libraryName = name;
        handler.initialize(dev);
        notifyDevice();
    }

    /**
     * Release the handler objects and the device, then stop the rendering thread.
     * The pane can not render anymore. Can be called from any thread, more than once.
     *
     * @return completed when the device is released
     */
    public CompletableFuture<Void> dispose() {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        if (disposed) {
            result.complete(null);
            return result;
        }
        disposed = true;
        try {
            service.execute(() -> {
                try {
                    if (handler != null) {
                        if (device != null) handler.release(device);
                        handler.release(this);
                    }
                    if (device != null) device.release();
                    result.complete(null);
                } catch (Throwable ex) {
                    result.completeExceptionally(ex);
                } finally {
                    handler = null;
                    device = null;
                }
            });
        } catch (RejectedExecutionException ex) {
            result.complete(null);
        }
        service.shutdown();
        if (Platform.isFxApplicationThread()) {
            imageView.setImage(null);
            pixelBuffer = null;
        }
        return result;
    }

    /**
     * @return true once {@link #dispose()} has been called
     */
    public boolean isDisposed() {
        return disposed;
    }

    /**
     * Load the ANARI library given by {@link Anari#configuredLibrary()} on the first call.
     * A native library can not be unloaded : once loaded, a change of the configured library
     * is used by the next application run only.
     *
     * @return the loaded ANARI library
     * @throws IllegalArgumentException if the ANARI library is not found, the loading is tried again at the next call
     */
    public static synchronized Anari getAnari() {
        if (anari == null) {
            anari = Anari.load(Anari.configuredLibrary());
        }
        return anari;
    }

    /**
     * @return whether the ANARI library is loaded in this process
     */
    public static synchronized boolean isAnariLoaded() {
        return anari != null;
    }

    /**
     * @return folders searched for device libraries : the folder of libanari, then LD_LIBRARY_PATH
     */
    public static List<Path> getLibrarySearchPath() {
        final Set<Path> folders = new LinkedHashSet<>();
        final Path parent = Anari.configuredLibrary().getParent();
        if (parent != null) folders.add(parent);
        final String env = System.getenv("LD_LIBRARY_PATH");
        if (env != null) {
            for (String part : env.split(":")) {
                if (!part.isBlank()) folders.add(Path.of(part));
            }
        }
        return new ArrayList<>(folders);
    }

    /**
     * @return true if the shared library of given device library exists in the search path
     */
    public static boolean isLibraryAvailable(String name) {
        for (Path folder : getLibrarySearchPath()) {
            if (Files.isRegularFile(folder.resolve(LIBRARY_PREFIX + name + LIBRARY_SUFFIX))) return true;
        }
        return false;
    }

    /**
     * @return names of the device libraries found in the search path
     */
    public static List<String> findLibraries() {
        final Set<String> names = new LinkedHashSet<>();
        for (Path folder : getLibrarySearchPath()) {
            if (!Files.isDirectory(folder)) continue;
            try (Stream<Path> files = Files.list(folder)) {
                files.map(p -> p.getFileName().toString())
                     .filter(n -> n.startsWith(LIBRARY_PREFIX) && n.endsWith(LIBRARY_SUFFIX))
                     .map(n -> n.substring(LIBRARY_PREFIX.length(), n.length() - LIBRARY_SUFFIX.length()))
                     .sorted()
                     .forEach(names::add);
            } catch (IOException ex) {
                //unreadable folder, skip it
            }
        }
        return new ArrayList<>(names);
    }

    /**
     * Request a frame, requests made while a frame is rendered give one more frame.
     * Can be called from any thread.
     */
    public void repaint() {
        if (disposed) return;
        if (needRepaint.compareAndSet(false, true)) {
            try {
                service.execute(this::render);
            } catch (RejectedExecutionException ex) {
                //disposed meanwhile
            }
        }
    }

    /**
     * Render a frame and copy its pixels for the display, on the rendering thread.
     */
    private void render() {
        if (!needRepaint.getAndSet(false)) return;
        final AnariHandler h = handler;
        //not laid out yet, or no device : nothing to render
        final int width = viewWidth, height = viewHeight;
        if (h == null || device == null || width < 1 || height < 1) return;
        try {
            timer.pulse();
            final Frame frame = h.repaint(timer, width, height);
            //the displayed image does not change
            if (frame == null) return;
            //the device gives the pixel type, which may differ from the requested one (floats for example)
            final FrameChannel channel = frame.mapChannel("channel.color");
            try {
                h.frameRendered(channel);
                //the handler can replace the pixels, for example with post-processing effects
                final FrameChannel shown = h.postProcess(frame, channel);
                if (!shown.isConvertible() || shown.width() < 1 || shown.height() < 1) {
                    LOGGER.fine(() -> "Frame pixels can not be displayed : " + shown);
                    return;
                }
                synchronized (stagingLock) {
                    final int size = shown.width() * shown.height() * 4;
                    if (staging.length != size) staging = new byte[size];
                    shown.toBgraPre(staging);
                    h.drawOver(staging, shown.width(), shown.height());
                    stagingWidth = shown.width();
                    stagingHeight = shown.height();
                    //the frame can be smaller than the pane, it is stretched; a frame of another shape is shown whole
                    final double aspect = shown.width() / (double) shown.height();
                    if (Math.abs(aspect * height / width - 1) <= ASPECT_TOLERANCE) {
                        fitWidth = width;
                        fitHeight = height;
                    } else {
                        fitWidth = Math.min(width, height * aspect);
                        fitHeight = fitWidth / aspect;
                    }
                    stagingFresh = true;
                }
            } finally {
                frame.unmap("channel.color");
            }
            if (!displayPosted.getAndSet(true)) {
                Platform.runLater(this::display);
            }
        } catch (Throwable ex) {
            LOGGER.log(Level.WARNING, "Failed to render a frame", ex);
        }
    }

    /**
     * Copy the last rendered pixels in the pixel buffer of the image view, on the JavaFX thread.
     * The pixel buffer is reused while the frame size does not change.
     */
    private void display() {
        displayPosted.set(false);
        if (disposed) return;
        synchronized (stagingLock) {
            if (!stagingFresh) return;
            stagingFresh = false;
            final int length = stagingWidth * stagingHeight * 4;
            if (pixelBuffer == null || pixelBuffer.getWidth() != stagingWidth || pixelBuffer.getHeight() != stagingHeight) {
                final ByteBuffer buffer = ByteBuffer.allocate(length);
                buffer.put(0, staging, 0, length);
                pixelBuffer = new PixelBuffer<>(stagingWidth, stagingHeight, buffer, PixelFormat.getByteBgraPreInstance());
                imageView.setImage(new WritableImage(pixelBuffer));
            } else {
                //the buffer is modified in the callback, as required by JavaFX
                pixelBuffer.updateBuffer(pb -> {
                    pb.getBuffer().put(0, staging, 0, length);
                    return null;
                });
            }
            imageView.setFitWidth(fitWidth);
            imageView.setFitHeight(fitHeight);
        }
    }
}
