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
package org.apache.sis.buildtools.gradle;

import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.io.File;
import java.io.FileFilter;
import java.io.FileNotFoundException;
import java.io.UncheckedIOException;
import java.io.IOException;
import org.gradle.api.Task;
import org.gradle.api.Project;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;


/**
 * Creates a ZIP file containing the Apache SIS binary distribution.
 * The created file contains:
 *
 * <ul>
 *   <li>the content of the <code>optional/src/org.apache.sis.gui/bundle</code> directory;</li>
 *   <li>the content of the <code>endorsed/build/libs</code> and <code>optional/build/libs</code> directories.</li>
 * </ul>
 *
 * Assemblies are created only for the module having a {@code bundle} sub-directory in source code.
 * That module is hard-coded for now (a future version could perform a search if desired).
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @author  Quentin Bialota (Geomatys)
 */
final class Assembler extends ZipWriter.Apache {
    /**
     * The module on which to apply this task.
     */
    private static final String GUI_MODULE = "org.apache.sis.gui";

    /**
     * The name of the sub-directory inside the ZIP file where the JAR files will be located.
     * Note that we will not write in the real directory, but only in the directory structure
     * which is reproduced in the ZIP file.
     */
    private static final String LIB_DIRECTORY = "lib/";

    /**
     * Suffix of JAR files. This is the part to remove from filenames for getting the module names.
     */
    private static final String JAR_SUFFIX = ".jar";

    /**
     * Subdirectory of {@link #LIB_DIRECTORY} where to put applications and modules with optional dependencies.
     * We keep applications in a separated directory because we need to put only one of them in the module-path.
     * Other modules are in separated directories because they have a large number of dependencies and we don't
     * want to inflate the size of the <abbr>ZIP</abbr> files with them.
     */
    private final Map<String, Set<String>> subdirs;

    /**
     * Modules to include, or {@code null} for including all of them except the ones in {@link #excludes}.
     */
    private Set<String> includes;

    /**
     * Modules to exclude.
     */
    private final Set<String> excludes;

    /**
     * Creates a helper object for creating the assembly.
     *
     * @param  project  the project for which to create an assembly.
     * @param  out      output stream of the ZIP file to create.
     */
    private Assembler(final Project project, final ZipArchiveOutputStream out) {
        super(project, out);
        excludes = new HashSet<>();
        subdirs  = Map.of(
            "app/",  Set.of("org.apache.sis.console", GUI_MODULE),
            "AWS/",  Set.of("org.apache.sis.cloud.aws"),
            "UCAR/", Set.of("org.apache.sis.storage.netcdf",
                            "org.apache.sis.profile.japan"));
    }

    /**
     * Creates the distribution file.
     *
     * @param  task  the assembler task (in Gradle 8.2.1, it appears to be an opaque decorator that we cannot cast).
     */
    static void create(final Task task) {
        final Project project = task.getProject();
        final File sourceDirectory = getBundleSourceDirectory(project, GUI_MODULE);
        if (sourceDirectory.isDirectory()) try {
            File target = fileRelativeToBuild(project, BUNDLE_DIRECTORY);
            mkdir(target);
            String filename = FINALNAME_PREFIX + project.getVersion();
            target = new File(target, filename + ".zip");
            filename += '/';
            final String libDir = filename + LIB_DIRECTORY;
            try (final var out = new ZipArchiveOutputStream(target)) {
                final var c = new Assembler(project, out);
                c.writeDirectory(sourceDirectory, null, filename);
                c.subdirs.values().forEach(c.excludes::addAll);
                c.copyCompiledJARs(libDir);
                c.excludes.clear();
                c.subdirs.forEach((subdir, modules) -> {
                    c.includes = modules;
                    try {
                        c.copyCompiledJARs(libDir + subdir);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Copies endorsed and optional <abbr>JAR</abbr> files compiled by the Apache <abbr>SIS</abbr> project.
     * If {@ink #includes} is null, then this method copies all JAR files except the {@link #excludes},
     * together with the dependencies found in the {@code optional/build/libs} directory.
     * Otherwise, this method copies only the specified modules, without dependencies.
     *
     * @param  libDir  name of the "lib" directory inside the ZIP file.
     * @throws IOException if an error occurred while copying a file.
     */
    private void copyCompiledJARs(final String libDir) throws IOException {
        writeDirectory(fileRelativeToBuild(LIBS_DIRECTORY), filter(true), libDir);
        final File endorsed = new File(new File(new File(project.getRootDir(), ENDORSED_SUBPROJECT), BUILD_DIRECTORY), LIBS_DIRECTORY);
        final File[] deps = endorsed.listFiles(filter(false));
        if (deps == null) {
            throw new FileNotFoundException("Missing directory: " + endorsed);
        }
        for (final File dep : deps) {
            writeFile(dep, libDir);
        }
    }

    /**
     * Returns a filter for selecting the JAR files to include in the ZIP file.
     * Modules in the {@link #excludes} set are never included.
     *
     * @param  includeDependencies  whether to include JAR files which are not Apache SIS modules.
     * @return filter for selecting the JAR files to include.
     */
    private FileFilter filter(final boolean includeDependencies) {
        return (path) -> {
            final String fileName = path.getName();
            if (fileName.endsWith(JAR_SUFFIX)) {
                final String moduleName = fileName.substring(0, fileName.length() - JAR_SUFFIX.length());
                if (!excludes.contains(moduleName)) {
                    if (includeDependencies || moduleName.startsWith("org.apache.sis.")) {
                        return (includes == null) || includes.contains(moduleName);
                    }
                }
            }
            return false;
        };
    }
}
