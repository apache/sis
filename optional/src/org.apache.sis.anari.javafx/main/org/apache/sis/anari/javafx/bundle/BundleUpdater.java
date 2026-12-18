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
package org.apache.sis.anari.javafx.bundle;

import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import org.apache.sis.anari.bundle.BundleCatalog;
import org.apache.sis.anari.bundle.BundleConfiguration;
import org.apache.sis.anari.bundle.BundlePlatform;
import org.apache.sis.anari.bundle.BundleRelease;
import org.apache.sis.anari.bundle.BundleStore;
import org.apache.sis.anari.bundle.BundleVersion;
import org.apache.sis.anari.bundle.InstalledBundle;
import org.apache.sis.anari.Anari;
import org.apache.sis.anari.javafx.AnariPane;

/**
 * Checks the release log of the ANARI bundles and installs a bundle : the bundle of this platform when
 * no ANARI library is found, or a more recent version of the installed bundle.
 *
 * <ul>
 *   <li>The check and the installation run in background, the properties change on the JavaFX thread.</li>
 *   <li>A bundle installed while no ANARI library is loaded is used at once, otherwise at the next start.</li>
 *   <li>The configuration can be changed at any time, except during an installation. It is not saved : the application
 *       saves it if needed, and gives it back at its next start.</li>
 *   <li>The library of the folder is used when {@link Anari#configuredLibrary()} does not exist,
 *       or when the user changes the folder.</li>
 * </ul>
 *
 * @author Johann Sorel
 */
public final class BundleUpdater {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.javafx.bundle");

    /** Shortest time between two progress updates, in nanoseconds. */
    private static final long PROGRESS_PERIOD = 100_000_000L;

    /**
     * State of the ANARI library and of its updates.
     */
    public enum State {
        /** The library and the releases are being checked. */
        CHECKING,
        /** No ANARI library is found, a bundle can be installed. */
        MISSING,
        /** A more recent bundle than the installed one is available. */
        UPDATE_AVAILABLE,
        /** The installed bundle is the most recent one. */
        UP_TO_DATE,
        /** The library is not a released bundle (a local build), its version is unknown. */
        UNKNOWN_VERSION,
        /** No bundle is published for this platform. */
        NO_RELEASE,
        /** The release log can not be read. */
        CHECK_FAILED,
        /** A bundle is being downloaded and extracted. */
        INSTALLING,
        /** A bundle was installed and is in use. */
        INSTALLED,
        /** A bundle was installed, it will be used at the next start. */
        RESTART_NEEDED,
        /** The installation failed or was cancelled. */
        INSTALL_FAILED
    }

    private final ReadOnlyObjectWrapper<State> state = new ReadOnlyObjectWrapper<>(this, "state", State.CHECKING);
    private final ReadOnlyObjectWrapper<BundleRelease> latest = new ReadOnlyObjectWrapper<>(this, "latest");
    private final ReadOnlyObjectWrapper<Path> library = new ReadOnlyObjectWrapper<>(this, "library");
    private final ReadOnlyObjectWrapper<BundleVersion> version = new ReadOnlyObjectWrapper<>(this, "version");
    private final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper(this, "progress", -1);
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper(this, "message", "");
    private final ReadOnlyObjectWrapper<BundleConfiguration> configuration = new ReadOnlyObjectWrapper<>(this, "configuration");
    /** Platform of this machine, null if no bundle is published for it. */
    private final BundlePlatform platform = BundlePlatform.current();
    /** Whether the installation in progress must stop. */
    private final AtomicBoolean cancelled = new AtomicBoolean();
    /** Receives the library installed and loadable at once, JavaFX thread. */
    private Consumer<Path> onReady;
    /** Library to use at the next start since another one is loaded, null if none. */
    private Path pending;
    /** Whether the user chose another folder and its library is not checked yet : it replaces the one in use. */
    private boolean folderChanged;
    /** Number of the last check, the results of the previous ones are ignored. */
    private int lastCheck;
    /** Time of the last progress update, installation thread only. */
    private long lastProgress;

    /**
     * Create an updater, {@link #check()} does the first check.
     *
     * @param configuration folder of the library and location of the releases
     */
    public BundleUpdater(BundleConfiguration configuration) {
        this.configuration.set(Objects.requireNonNull(configuration));
    }

    /**
     * @return folder of the library and location of the releases
     */
    public ReadOnlyObjectProperty<BundleConfiguration> configurationProperty() {
        return configuration.getReadOnlyProperty();
    }

    /**
     * Change the folder of the library or the location of the releases, then check them.
     * Must be called on the JavaFX thread.
     *
     * @throws IllegalStateException if an installation is in progress
     */
    public void setConfiguration(BundleConfiguration value) {
        final BundleConfiguration previous = configuration.get();
        if (value.equals(previous)) return;
        if (state.get() == State.INSTALLING) throw new IllegalStateException("An installation is in progress");
        configuration.set(value);
        folderChanged |= !value.folder().equals(previous.folder());
        startCheck();
    }

    /**
     * @param listener receives the libanari installed or chosen while no ANARI library is loaded,
     *        on the JavaFX thread : the views can use it at once
     */
    public void setOnReady(Consumer<Path> listener) {
        onReady = listener;
    }

    /**
     * @return state of the library and of its updates
     */
    public ReadOnlyObjectProperty<State> stateProperty() {
        return state.getReadOnlyProperty();
    }

    /**
     * @return the most recent release for this platform, null if unknown or none
     */
    public ReadOnlyObjectProperty<BundleRelease> latestProperty() {
        return latest.getReadOnlyProperty();
    }

    /**
     * @return the ANARI library in use or which will be loaded, existing or not
     */
    public ReadOnlyObjectProperty<Path> libraryProperty() {
        return library.getReadOnlyProperty();
    }

    /**
     * @return version of the library bundle, null if not a released bundle
     */
    public ReadOnlyObjectProperty<BundleVersion> versionProperty() {
        return version.getReadOnlyProperty();
    }

    /**
     * @return progress of the installation in [0,1], negative when unknown
     */
    public ReadOnlyDoubleProperty progressProperty() {
        return progress.getReadOnlyProperty();
    }

    /**
     * @return explanation of the state : error, phase of the installation
     */
    public ReadOnlyStringProperty messageProperty() {
        return message.getReadOnlyProperty();
    }

    /**
     * @return the platform of this machine, null if no bundle is published for it
     */
    public BundlePlatform platform() {
        return platform;
    }

    /**
     * Check the library and read the release log, in background. Must be called on the JavaFX thread.
     */
    public void check() {
        if (state.get() != State.INSTALLING) startCheck();
    }

    /**
     * Results of a check.
     */
    private record Check(Path stored, BundleVersion storedVersion, BundleRelease release, String error) {}

    private void startCheck() {
        final int number = ++lastCheck;
        final BundleConfiguration source = configuration.get();
        state.set(State.CHECKING);
        message.set("");
        if (library.get() == null) library.set(Anari.configuredLibrary());
        start("anari-bundle-check", () -> {
            final Path stored = (platform != null) ? new BundleStore(source.folder(), platform).library() : null;
            final BundleVersion storedVersion = version(stored);
            BundleRelease release = null;
            String error = null;
            if (platform != null) {
                try {
                    release = BundleCatalog.fetch(source.releases()).latest(platform);
                } catch (Exception ex) {
                    LOGGER.log(Level.INFO, "Can not read the ANARI release log " + source.releases(), ex);
                    error = "The list of releases can not be read : " + (ex.getMessage() != null ? ex.getMessage() : ex);
                }
            }
            final Check result = new Check(stored, storedVersion, release, error);
            Platform.runLater(() -> {
                if (number == lastCheck) checked(result);
            });
        });
    }

    private void checked(Check result) {
        final Path stored = result.stored;
        boolean ready = false;
        if (folderChanged) pending = null;
        if (stored != null && !stored.equals(Anari.configuredLibrary()) && (folderChanged || !Files.isRegularFile(Anari.configuredLibrary()))) {
            if (AnariPane.isAnariLoaded()) {
                pending = stored;
            } else {
                System.setProperty("anari.library", stored.toString());
                ready = true;
            }
        }
        folderChanged = false;
        library.set(Anari.configuredLibrary());
        final BundleVersion used = version(library.get());
        version.set(used);
        latest.set(result.release);
        //a library waiting for a restart is the one to compare with the releases
        final State value = evaluate(isLibraryPresent(), (pending != null) ? result.storedVersion : used, pending != null,
                                     result.release == null ? null : result.release.version(), result.error != null);
        message.set(switch (value) {
            case CHECK_FAILED -> result.error;
            case NO_RELEASE -> "No ANARI bundle is published for " + (platform != null ? platform.label()
                    : System.getProperty("os.name") + ' ' + System.getProperty("os.arch"));
            case RESTART_NEEDED -> "Restart the application to use " + pending;
            default -> "";
        });
        state.set(value);
        if (ready && onReady != null) onReady.accept(library.get());
    }

    /**
     * @param present whether an ANARI library exists
     * @param installed version of the library in use or used at the next start, null if it is not a released bundle
     * @param pending whether a restart is needed to use the library
     * @param released most recent release, null if none
     * @param failed whether the releases could not be read
     */
    static State evaluate(boolean present, BundleVersion installed, boolean pending, BundleVersion released, boolean failed) {
        if (installed != null && released != null && released.isNewerThan(installed)) return State.UPDATE_AVAILABLE;
        if (pending) return State.RESTART_NEEDED;
        if (failed) return State.CHECK_FAILED;
        if (!present) return (released != null) ? State.MISSING : State.NO_RELEASE;
        return (installed != null) ? State.UP_TO_DATE : State.UNKNOWN_VERSION;
    }

    /**
     * @return version of the bundle of a library, null if it is not a released bundle
     */
    private BundleVersion version(Path library) {
        if (library == null || platform == null || !Files.isRegularFile(library)) return null;
        final InstalledBundle bundle = InstalledBundle.of(library, platform);
        return (bundle == null) ? null : bundle.version();
    }

    /**
     * @return whether the ANARI library file exists
     */
    public boolean isLibraryPresent() {
        final Path path = library.get();
        return path != null && Files.isRegularFile(path);
    }

    /**
     * Download and install the most recent release, in background. Must be called on the JavaFX thread.
     */
    public void install() {
        final BundleRelease release = latest.get();
        if (release == null || platform == null || state.get() == State.INSTALLING) return;
        final BundleStore store = new BundleStore(configuration.get().folder(), platform);
        //a check in progress must not replace the state of the installation
        lastCheck++;
        cancelled.set(false);
        progress.set(-1);
        message.set("Downloading ANARI " + release.version());
        state.set(State.INSTALLING);
        start("anari-bundle-install", () -> {
            try {
                final InstalledBundle bundle = store.install(release, this::progress, cancelled::get);
                Platform.runLater(() -> installed(bundle));
            } catch (Exception ex) {
                final boolean cancel = ex instanceof InterruptedIOException || ex instanceof InterruptedException;
                if (!cancel) LOGGER.log(Level.WARNING, "Failed to install the ANARI bundle " + release.url(), ex);
                Platform.runLater(() -> {
                    message.set(cancel ? "The installation was cancelled." : "The installation failed : " + ex.getLocalizedMessage());
                    state.set(State.INSTALL_FAILED);
                });
            }
        });
    }

    /**
     * Stop the installation in progress.
     */
    public void cancel() {
        cancelled.set(true);
    }

    /**
     * Report the progress, at most every {@link #PROGRESS_PERIOD}, on the installation thread.
     */
    private void progress(String phase, double fraction) {
        final long now = System.nanoTime();
        if (fraction >= 0 && fraction < 1 && now - lastProgress < PROGRESS_PERIOD) return;
        lastProgress = now;
        final String text = phase + " ANARI " + latest.get().version()
                + ((fraction >= 0) ? String.format(" (%d %%)", Math.round(fraction * 100)) : "");
        Platform.runLater(() -> {
            if (state.get() != State.INSTALLING) return;
            progress.set(fraction);
            message.set(text);
        });
    }

    /**
     * A bundle was installed : it is used at once if no ANARI library is loaded yet.
     */
    private void installed(InstalledBundle bundle) {
        progress.set(1);
        if (AnariPane.isAnariLoaded()) {
            //the library in use can not be unloaded
            pending = bundle.library();
            message.set("ANARI " + bundle.version() + " is installed, restart the application to use it.");
            state.set(State.RESTART_NEEDED);
        } else {
            System.setProperty("anari.library", bundle.library().toString());
            library.set(bundle.library());
            version.set(bundle.version());
            message.set("ANARI " + bundle.version() + " is installed.");
            state.set(State.INSTALLED);
            if (onReady != null) onReady.accept(bundle.library());
        }
    }

    private static void start(String name, Runnable task) {
        final Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }
}
