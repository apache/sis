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
package org.apache.sis.anari.bundle;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.sis.anari.Anari;

/**
 * Folder of the ANARI bundles installed on this machine, one sub-folder per version.
 * The folder may contain other files, they are never changed. A bundle is downloaded and extracted in a temporary
 * sub-folder, then moved in place : an interrupted installation leaves no partial bundle.
 *
 * @author Johann Sorel
 */
public final class BundleStore {

    private static final Logger LOGGER = Logger.getLogger("org.apache.sis.anari.bundle");

    /** System property giving the ANARI library to load. */
    private static final String LIBRARY_PROPERTY = "anari.library";
    /** Suffix of the folder of an installation in progress, after the name of the bundle. */
    private static final String WORK_SUFFIX = ".part";

    /**
     * Receives the progress of an installation.
     */
    @FunctionalInterface
    public interface Progress {
        /**
         * @param phase what is done, for example "Downloading"
         * @param fraction progress of the phase in [0,1], negative when unknown
         */
        void progress(String phase, double fraction);
    }

    private final Path root;
    private final BundlePlatform platform;

    /**
     * @param root folder of the bundles
     * @param platform platform of the bundles
     */
    public BundleStore(Path root, BundlePlatform platform) {
        this.root = Objects.requireNonNull(root);
        this.platform = Objects.requireNonNull(platform);
    }

    public Path root() {
        return root;
    }

    public BundlePlatform platform() {
        return platform;
    }

    /**
     * @return the complete bundles of this platform in the store, in no particular order
     */
    public List<InstalledBundle> installed() {
        final List<InstalledBundle> bundles = new ArrayList<>();
        if (!Files.isDirectory(root)) return bundles;
        try (DirectoryStream<Path> folders = Files.newDirectoryStream(root, platform.folderPrefix() + "*")) {
            for (final Path folder : folders) {
                final Path library = folder.resolve(platform.library());
                if (!Files.isDirectory(folder) || !Files.isRegularFile(library)) continue;
                BundleVersion version = InstalledBundle.readVersion(folder);
                if (version == null) {
                    version = BundleVersion.parse(folder.getFileName().toString().substring(platform.folderPrefix().length()));
                }
                bundles.add(new InstalledBundle(folder, version, library));
            }
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Can not list the ANARI bundles of " + root, ex);
        }
        return bundles;
    }

    /**
     * @return the most recent complete bundle in the store, null if none
     */
    public InstalledBundle newest() {
        InstalledBundle newest = null;
        for (final InstalledBundle bundle : installed()) {
            if (bundle.version() == null) continue;
            if (newest == null || bundle.version().isNewerThan(newest.version())) newest = bundle;
        }
        return newest;
    }

    /**
     * Search the ANARI library of this folder : the one of the most recent bundle, otherwise a library
     * directly in the folder, or at the place it has in a bundle ({@code lib} folder on Linux).
     *
     * @return the ANARI library, null if none
     */
    public Path library() {
        final InstalledBundle newest = newest();
        if (newest != null) return newest.library();
        for (final Path library : new Path[] {root.resolve(platform.library().getFileName()), root.resolve(platform.library())}) {
            if (Files.isRegularFile(library)) return library;
        }
        return null;
    }

    /**
     * Use the {@linkplain #library() library of this folder}, by setting the {@code anari.library} system property.
     * Must be called before the ANARI library is loaded. Does nothing if this folder has no library, or if the property
     * already gives an existing file : the choice made at the launch of the application has priority.
     *
     * @return the ANARI library which will be loaded, existing or not
     * @see Anari#configuredLibrary()
     */
    public Path activate() {
        final String current = System.getProperty(LIBRARY_PROPERTY);
        if (current == null || !Files.isRegularFile(Path.of(current))) {
            final Path library = library();
            if (library != null) System.setProperty(LIBRARY_PROPERTY, library.toString());
        }
        return Anari.configuredLibrary();
    }

    /**
     * @param library a libanari
     * @return whether this library is in a bundle of this store
     */
    public boolean contains(Path library) {
        return library.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize());
    }

    /**
     * Download and install a release. Blocks until done, call from a background thread.
     *
     * @param release the release of this platform to install
     * @param listener receives the progress, may be null
     * @param cancelled tells whether the installation must stop
     * @return the installed bundle
     * @throws IllegalArgumentException if the release is not for the platform of this store
     * @throws IOException if the download or the extraction failed, or was cancelled
     */
    public InstalledBundle install(BundleRelease release, Progress listener, BooleanSupplier cancelled)
            throws IOException, InterruptedException
    {
        if (!release.isFor(platform)) {
            throw new IllegalArgumentException(release.url() + " is not a bundle for " + platform.label());
        }
        final Progress progress = (listener != null) ? listener : (phase, fraction) -> {};
        final String name = platform.folderName(release.version());
        //everything is written in this folder, the other files of the root are not touched
        final Path work = root.resolve(name + WORK_SUFFIX);
        Files.createDirectories(root);
        deleteTree(work);
        Files.createDirectory(work);
        try {
            final Path archive = work.resolve(release.archiveName());
            download(release, archive, progress, cancelled);
            final long size = Files.size(archive);
            final Path content = work.resolve("content");
            progress.progress("Extracting", 0);
            new ArchiveExtractor(content, read -> progress.progress("Extracting", (double) read / size)).extract(archive);
            final Path extracted = content.resolve(name);
            if (!Files.isRegularFile(extracted.resolve(platform.library()))) {
                throw new IOException("The archive " + release.archiveName() + " has no " + name + '/' + platform.library());
            }
            final Path folder = root.resolve(name);
            deleteTree(folder);
            Files.move(extracted, folder, StandardCopyOption.ATOMIC_MOVE);
            progress.progress("Installed", 1);
            return new InstalledBundle(folder, release.version(), folder.resolve(platform.library()));
        } finally {
            deleteTree(work);
        }
    }

    private static void download(BundleRelease release, Path archive, Progress progress, BooleanSupplier cancelled)
            throws IOException, InterruptedException
    {
        progress.progress("Downloading", -1);
        try (RemoteFile file = RemoteFile.open(release.url()); OutputStream out = Files.newOutputStream(archive)) {
            final byte[] buffer = new byte[1 << 16];
            long done = 0;
            int n;
            while ((n = file.input().read(buffer)) >= 0) {
                if (cancelled.getAsBoolean()) throw new InterruptedIOException("Download cancelled");
                out.write(buffer, 0, n);
                done += n;
                progress.progress("Downloading", (file.length() > 0) ? (double) done / file.length() : -1);
            }
            if (file.length() > 0 && done != file.length()) {
                throw new IOException("Incomplete download : " + done + " bytes of " + file.length());
            }
        }
    }

    /**
     * Delete the bundles older than the given one, and the leftovers of interrupted installations.
     * Call only when the deleted bundles are not loaded, by this application or another one.
     *
     * @param kept the bundle in use
     */
    public void removeOlderThan(InstalledBundle kept) {
        try {
            for (final InstalledBundle bundle : installed()) {
                if (kept.version() != null && bundle.version() != null && kept.version().isNewerThan(bundle.version())) {
                    LOGGER.info("Removing the obsolete ANARI bundle " + bundle.folder());
                    deleteTree(bundle.folder());
                }
            }
            if (!Files.isDirectory(root)) return;
            try (DirectoryStream<Path> folders = Files.newDirectoryStream(root, platform.folderPrefix() + '*' + WORK_SUFFIX)) {
                for (final Path folder : folders) deleteTree(folder);
            }
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Can not remove the obsolete ANARI bundles of " + root, ex);
        }
    }

    /**
     * Delete a file or a folder with its content, symbolic links are deleted, not followed.
     */
    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return;
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path folder, IOException error) throws IOException {
                if (error != null) throw error;
                Files.delete(folder);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
