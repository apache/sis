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

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.LongConsumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Extraction of the bundle archives : gzip compressed tar archives (ustar, with the GNU long names and the
 * pax paths) keeping the symbolic links of the libraries, and zip archives.
 *
 * <ul>
 *   <li>Entries and symbolic links leading outside of the target folder are refused.</li>
 *   <li>The permissions of the tar entries are applied on the file systems supporting them.</li>
 *   <li>Other tar entry types (devices, pipes) are skipped.</li>
 * </ul>
 *
 * @see "POSIX.1-2001 pax interchange format"
 *
 * @author Johann Sorel
 */
final class ArchiveExtractor {

    /** Size of the tar blocks. */
    private static final int BLOCK = 512;
    /** Tar entry types. */
    private static final byte FILE = '0', OLD_FILE = 0, HARD_LINK = '1', SYMBOLIC_LINK = '2', DIRECTORY = '5',
            CONTIGUOUS = '7', GNU_LONG_NAME = 'L', GNU_LONG_LINK = 'K', PAX = 'x', PAX_GLOBAL = 'g';

    private final Path target;
    /** Receives the number of compressed bytes read, for the progress. */
    private final LongConsumer progress;

    /**
     * @param target folder receiving the entries
     * @param progress receives the number of archive bytes read so far
     */
    ArchiveExtractor(Path target, LongConsumer progress) {
        this.target = target.toAbsolutePath().normalize();
        this.progress = progress;
    }

    /**
     * Extract an archive, the format is given by the file name.
     *
     * @param archive a {@code .tar.gz}, {@code .tgz} or {@code .zip} file
     */
    void extract(Path archive) throws IOException {
        final String name = archive.getFileName().toString();
        try (InputStream file = new CountingInput(Files.newInputStream(archive), progress)) {
            if (name.endsWith(".zip")) {
                unzip(new ZipInputStream(new BufferedInputStream(file)));
            } else if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) {
                untar(new DataInputStream(new BufferedInputStream(new GZIPInputStream(new BufferedInputStream(file), 1 << 16))));
            } else {
                throw new IOException("Unsupported archive format : " + name);
            }
        }
    }

    /**
     * @param name path of an entry in the archive
     * @return the file of this entry, inside the target folder
     * @throws IOException if the entry leads outside the target folder
     */
    private Path resolve(String name) throws IOException {
        final Path path = target.resolve(name).normalize();
        if (!path.startsWith(target)) throw new IOException("Archive entry outside of the folder : " + name);
        return path;
    }

    private void unzip(ZipInputStream zip) throws IOException {
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
            final Path path = resolve(entry.getName());
            if (entry.isDirectory()) {
                Files.createDirectories(path);
            } else {
                Files.createDirectories(path.getParent());
                Files.copy(zip, path, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private void untar(DataInputStream tar) throws IOException {
        final byte[] header = new byte[BLOCK];
        String longName = null, longLink = null;
        while (true) {
            try {
                tar.readFully(header);
            } catch (EOFException ex) {
                return;
            }
            if (isZero(header)) return;
            final byte type = header[156];
            final long size = size(header);
            if (type == GNU_LONG_NAME || type == GNU_LONG_LINK || type == PAX || type == PAX_GLOBAL) {
                final byte[] data = readData(tar, size);
                if (type == GNU_LONG_NAME) {
                    longName = text(data, 0, data.length);
                } else if (type == GNU_LONG_LINK) {
                    longLink = text(data, 0, data.length);
                } else if (type == PAX) {
                    final String[] pax = pax(data);
                    if (pax[0] != null) longName = pax[0];
                    if (pax[1] != null) longLink = pax[1];
                }
                continue;
            }
            final String name = (longName != null) ? longName : name(header);
            final String link = (longLink != null) ? longLink : text(header, 157, 100);
            longName = null;
            longLink = null;
            final Path path = resolve(name);
            switch (type) {
                case FILE, OLD_FILE, CONTIGUOUS -> {
                    Files.createDirectories(path.getParent());
                    copy(tar, path, size);
                    skipPadding(tar, size);
                    permissions(path, header);
                }
                case DIRECTORY -> {
                    Files.createDirectories(path);
                    skip(tar, size);
                }
                case SYMBOLIC_LINK -> {
                    //the link must lead inside the folder, relative to the folder of the link
                    final Path resolved = path.getParent().resolve(link).normalize();
                    if (!resolved.startsWith(target)) throw new IOException("Symbolic link outside of the folder : " + name + " -> " + link);
                    Files.createDirectories(path.getParent());
                    Files.deleteIfExists(path);
                    Files.createSymbolicLink(path, Path.of(link));
                    skip(tar, size);
                }
                case HARD_LINK -> {
                    //a copy of an entry already extracted
                    Files.createDirectories(path.getParent());
                    Files.copy(resolve(link), path, StandardCopyOption.REPLACE_EXISTING);
                    skip(tar, size);
                }
                default -> skip(tar, size);
            }
        }
    }

    /**
     * Copy the data of an entry in a file.
     */
    private static void copy(DataInputStream tar, Path path, long size) throws IOException {
        final byte[] buffer = new byte[1 << 16];
        try (OutputStream out = Files.newOutputStream(path)) {
            long remaining = size;
            while (remaining > 0) {
                final int n = tar.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (n < 0) throw new EOFException("Truncated archive at " + path.getFileName());
                out.write(buffer, 0, n);
                remaining -= n;
            }
        }
    }

    private static byte[] readData(DataInputStream tar, long size) throws IOException {
        if (size > Integer.MAX_VALUE / 2) throw new IOException("Tar header data too large : " + size);
        final byte[] data = new byte[(int) size];
        tar.readFully(data);
        skipPadding(tar, size);
        return data;
    }

    private static void skip(DataInputStream tar, long size) throws IOException {
        long remaining = size + padding(size);
        while (remaining > 0) {
            final long n = tar.skip(remaining);
            if (n <= 0) {
                if (tar.read() < 0) throw new EOFException("Truncated archive");
                remaining--;
            } else {
                remaining -= n;
            }
        }
    }

    private static void skipPadding(DataInputStream tar, long size) throws IOException {
        tar.readFully(new byte[(int) padding(size)]);
    }

    private static long padding(long size) {
        return (BLOCK - size % BLOCK) % BLOCK;
    }

    /**
     * @return the path of an ustar entry : the prefix, then the name
     */
    private static String name(byte[] header) {
        final String name = text(header, 0, 100);
        final boolean ustar = text(header, 257, 6).startsWith("ustar");
        final String prefix = ustar ? text(header, 345, 155) : "";
        return prefix.isEmpty() ? name : prefix + '/' + name;
    }

    /**
     * @return the size of the entry data, octal or base-256 for the large values
     */
    private static long size(byte[] header) throws IOException {
        if ((header[124] & 0x80) != 0) {
            long value = 0;
            for (int i = 125; i < 136; i++) value = (value << 8) | (header[i] & 0xFF);
            return value;
        }
        return octal(header, 124, 12);
    }

    private static long octal(byte[] header, int offset, int length) throws IOException {
        final String text = text(header, offset, length).strip();
        if (text.isEmpty()) return 0;
        try {
            return Long.parseLong(text, 8);
        } catch (NumberFormatException ex) {
            throw new IOException("Invalid tar header number : " + text);
        }
    }

    /**
     * @return the text of a field, up to its first NUL character
     */
    private static String text(byte[] data, int offset, int length) {
        int end = offset;
        while (end < offset + length && end < data.length && data[end] != 0) end++;
        return new String(data, offset, end - offset, StandardCharsets.UTF_8);
    }

    /**
     * @return path and link path of pax records {@code "<length> <key>=<value>\n"}, null when absent
     */
    private static String[] pax(byte[] data) {
        final String[] result = new String[2];
        int position = 0;
        while (position < data.length) {
            int space = position;
            while (space < data.length && data[space] != ' ') space++;
            if (space >= data.length) break;
            final int length;
            try {
                length = Integer.parseInt(new String(data, position, space - position, StandardCharsets.UTF_8));
            } catch (NumberFormatException ex) {
                break;
            }
            if (length <= 0 || position + length > data.length) break;
            final String record = new String(data, space + 1, position + length - space - 2, StandardCharsets.UTF_8);
            final int equal = record.indexOf('=');
            if (equal > 0) {
                final String key = record.substring(0, equal), value = record.substring(equal + 1);
                if (key.equals("path")) result[0] = value;
                if (key.equals("linkpath")) result[1] = value;
            }
            position += length;
        }
        return result;
    }

    private static boolean isZero(byte[] block) {
        for (final byte b : block) {
            if (b != 0) return false;
        }
        return true;
    }

    /**
     * Apply the permissions of a tar entry, when the file system supports them.
     */
    private static void permissions(Path path, byte[] header) {
        try {
            final long mode = octal(header, 100, 8);
            final Set<PosixFilePermission> permissions = EnumSet.noneOf(PosixFilePermission.class);
            final PosixFilePermission[] bits = {
                PosixFilePermission.OTHERS_EXECUTE, PosixFilePermission.OTHERS_WRITE, PosixFilePermission.OTHERS_READ,
                PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.GROUP_WRITE, PosixFilePermission.GROUP_READ,
                PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_READ};
            for (int i = 0; i < bits.length; i++) {
                if ((mode & (1L << i)) != 0) permissions.add(bits[i]);
            }
            //the owner can always read and replace the files
            permissions.add(PosixFilePermission.OWNER_READ);
            permissions.add(PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(path, permissions);
        } catch (IOException | UnsupportedOperationException ex) {
            //file system without POSIX permissions : the default ones
        }
    }

    /**
     * Input stream reporting the number of bytes read.
     */
    private static final class CountingInput extends FilterInputStream {
        private final LongConsumer listener;
        private long count;

        CountingInput(InputStream in, LongConsumer listener) {
            super(in);
            this.listener = listener;
        }

        @Override
        public int read() throws IOException {
            final int b = super.read();
            if (b >= 0) listener.accept(++count);
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            final int n = super.read(b, off, len);
            if (n > 0) listener.accept(count += n);
            return n;
        }

        @Override
        public long skip(long n) throws IOException {
            final long skipped = super.skip(n);
            if (skipped > 0) listener.accept(count += skipped);
            return skipped;
        }
    }
}
