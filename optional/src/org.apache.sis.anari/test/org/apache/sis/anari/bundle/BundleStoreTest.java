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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests {@link BundleStore} and the classes it uses, with a release log and bundles on the disk.
 *
 * @author Johann Sorel
 */
public class BundleStoreTest {

    /** A server folder, with the release log and the archives. */
    @TempDir
    public Path server;

    /** Folder of the store. */
    @TempDir
    public Path root;

    private BundleStore store() {
        return new BundleStore(root, BundlePlatform.LINUX);
    }

    /**
     * Write a tar entry.
     *
     * @param type '0' for a file, '2' for a symbolic link
     */
    private static void entry(ByteArrayOutputStream tar, String name, char type, String link, String content) {
        final byte[] header = new byte[512];
        final byte[] data = content.getBytes(StandardCharsets.UTF_8);
        put(header, 0, name);
        put(header, 100, "0000755");
        put(header, 124, String.format("%011o", data.length));
        header[156] = (byte) type;
        put(header, 157, link);
        tar.writeBytes(header);
        tar.writeBytes(data);
        tar.writeBytes(new byte[(512 - data.length % 512) % 512]);
    }

    private static void put(byte[] header, int offset, String text) {
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(bytes, 0, header, offset, bytes.length);
    }

    private void archive(String version, ByteArrayOutputStream tar) throws IOException {
        tar.writeBytes(new byte[1024]);
        try (GZIPOutputStream out = new GZIPOutputStream(Files.newOutputStream(server.resolve("anari-linux-x86_64-" + version + ".tar.gz")))) {
            tar.writeTo(out);
        }
    }

    /**
     * Write a bundle whose library is a symbolic link, like the published ones.
     */
    private void publish(String version) throws IOException {
        final String folder = "anari-linux-x86_64-" + version;
        final ByteArrayOutputStream tar = new ByteArrayOutputStream();
        entry(tar, folder + "/MANIFEST.txt", '0', "", "Version : " + version + "\n");
        entry(tar, folder + "/lib/libanari.so.0", '0', "", "library " + version);
        entry(tar, folder + "/lib/libanari.so", '2', "libanari.so.0", "");
        archive(version, tar);
    }

    /**
     * @return the most recent release of a log written in the server folder
     */
    private BundleRelease latest(String... lines) throws Exception {
        final Path log = Files.write(server.resolve("releases.log"), List.of(lines));
        return BundleCatalog.fetch(log.toUri()).latest(BundlePlatform.LINUX);
    }

    private List<String> content() throws IOException {
        try (Stream<Path> files = Files.list(root)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    /**
     * The download urls may be relative to the release log.
     */
    @Test
    public void testLatest() throws Exception {
        final BundleRelease release = latest("# comment",
                "linux;1.9;anari-linux-x86_64-1.9.tar.gz",
                "linux;1.10;anari-linux-x86_64-1.10.tar.gz",
                "linux;1.11;anari-linux-aarch64-1.11.tar.gz",
                "windows;2.0;anari-windows-x86_64-2.0.zip",
                "linux;malformed");
        assertEquals("1.10", release.version().toString());
        assertEquals(server.resolve("anari-linux-x86_64-1.10.tar.gz").toUri(), release.url());
        assertEquals(URI.create("https://example.org/b/anari-linux-x86_64-1.0.tar.gz"),
                latest("linux;1.0;https://example.org/b/anari-linux-x86_64-1.0.tar.gz").url());
        assertNull(latest("windows;2.0;anari-windows-x86_64-2.0.zip"));
    }

    @Test
    public void testInstall() throws Exception {
        publish("1.0");
        assertNull(store().library());
        final InstalledBundle bundle = store().install(latest("linux;1.0;anari-linux-x86_64-1.0.tar.gz"), null, () -> false);
        assertEquals(root.resolve("anari-linux-x86_64-1.0/lib/libanari.so"), bundle.library());
        assertEquals("library 1.0", Files.readString(bundle.library()));
        assertTrue(Files.isSymbolicLink(bundle.library()));
        assertEquals(bundle.library(), store().library());
        assertEquals(List.of("anari-linux-x86_64-1.0"), content());
        assertEquals("1.0", InstalledBundle.of(bundle.library(), BundlePlatform.LINUX).version().toString());
    }

    /**
     * The folder is chosen by the user, it may contain other files with similar names.
     */
    @Test
    public void testOtherFilesKept() throws Exception {
        publish("1.0");
        publish("1.1");
        Files.writeString(root.resolve("anari-linux-x86_64-1.0.tar.gz"), "downloaded by the user");
        Files.writeString(root.resolve("movie.part"), "user file");
        Files.writeString(root.resolve("file.download"), "user file");
        Files.createDirectory(root.resolve("anari-linux-x86_64-0.9"));      //not a complete bundle
        Files.createDirectory(root.resolve("anari-linux-x86_64-0.8.part"));
        store().install(latest("linux;1.0;anari-linux-x86_64-1.0.tar.gz"), null, () -> false);
        final InstalledBundle newest = store().install(latest("linux;1.1;anari-linux-x86_64-1.1.tar.gz"), null, () -> false);
        store().removeOlderThan(newest);
        assertEquals(List.of("anari-linux-x86_64-0.9", "anari-linux-x86_64-1.0.tar.gz", "anari-linux-x86_64-1.1",
                "file.download", "movie.part"), content());
        assertEquals("downloaded by the user", Files.readString(root.resolve("anari-linux-x86_64-1.0.tar.gz")));
    }

    /**
     * A failed or cancelled installation keeps the installed bundle and leaves no file.
     */
    @Test
    public void testFailures() throws Exception {
        publish("1.0");
        final BundleRelease release = latest("linux;1.0;anari-linux-x86_64-1.0.tar.gz");
        store().install(release, null, () -> false);
        assertThrows(InterruptedIOException.class, () -> store().install(release, null, () -> true));
        Files.writeString(server.resolve("anari-linux-x86_64-1.0.tar.gz"), "not an archive");
        assertThrows(IOException.class, () -> store().install(release, null, () -> false));
        assertEquals(List.of("anari-linux-x86_64-1.0"), content());
        assertEquals("library 1.0", Files.readString(store().library()));
        final BundleRelease windows = new BundleRelease("windows", new BundleVersion("1.0"), URI.create("file:/anari-windows-x86_64-1.0.zip"));
        assertThrows(IllegalArgumentException.class, () -> store().install(windows, null, () -> false));
    }

    /**
     * Entries and links leading outside of the folder are refused.
     */
    @Test
    public void testOutsideEntries() throws Exception {
        final BundleRelease release = latest("linux;1.0;anari-linux-x86_64-1.0.tar.gz");
        final ByteArrayOutputStream file = new ByteArrayOutputStream();
        entry(file, "../../../escaped.txt", '0', "", "x");
        archive("1.0", file);
        assertThrows(IOException.class, () -> store().install(release, null, () -> false));
        final ByteArrayOutputStream link = new ByteArrayOutputStream();
        entry(link, "anari-linux-x86_64-1.0/lib/libanari.so", '2', "/etc/passwd", "");
        archive("1.0", link);
        assertThrows(IOException.class, () -> store().install(release, null, () -> false));
        assertEquals(List.of(), content());
        assertFalse(Files.exists(root.resolveSibling("escaped.txt")));
    }

    /**
     * A folder with a library which is not a downloaded bundle.
     */
    @Test
    public void testLocalLibrary() throws Exception {
        final Path nested = Files.writeString(Files.createDirectory(root.resolve("lib")).resolve("libanari.so"), "local");
        assertEquals(nested, store().library());
        final Path direct = Files.writeString(root.resolve("libanari.so"), "local");
        assertEquals(direct, store().library());
    }

    @Test
    public void testConfiguration() {
        final BundleConfiguration configuration = new BundleConfiguration(root, URI.create("file:/releases.log"));
        assertEquals(root.resolve("other"), configuration.withFolder(root.resolve("a/../other")).folder());
        assertEquals("https://example.org/log", configuration.withReleases(URI.create("https://example.org/log")).releases().toString());
        assertThrows(IllegalArgumentException.class, () -> configuration.withReleases(URI.create("releases.log")));
    }
}
