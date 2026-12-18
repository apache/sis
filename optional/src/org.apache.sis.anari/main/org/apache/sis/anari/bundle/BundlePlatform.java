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

import java.nio.file.Path;
import java.util.Locale;

/**
 * Operating system and processor of the ANARI bundles, with the layout of their archives.
 *
 * @param os operating system name used in the release log : linux, windows or macos
 * @param arch processor name used in the archive names, for example x86_64
 * @param archiveSuffix extension of the archives, {@code .tar.gz} or {@code .zip}
 * @param library path of libanari in a bundle
 * @param label name shown to the user
 *
 * @see "https://github.com/Eclesia/anari-sdk-bundles"
 *
 * @author Johann Sorel
 */
public record BundlePlatform(String os, String arch, String archiveSuffix, Path library, String label) {

    /** Bundles published for Linux on x86_64 processors. */
    public static final BundlePlatform LINUX = new BundlePlatform("linux", "x86_64", ".tar.gz",
            Path.of("lib", "libanari.so"), "Linux x86_64");
    /** Bundles published for Windows on x86_64 processors. */
    public static final BundlePlatform WINDOWS = new BundlePlatform("windows", "x86_64", ".zip",
            Path.of("bin", "anari.dll"), "Windows x86_64");
    /** Bundles published for macOS on Apple silicon. */
    public static final BundlePlatform MACOS = new BundlePlatform("macos", "arm64", ".tar.gz",
            Path.of("lib", "libanari.dylib"), "macOS arm64");

    /**
     * @return the platform of this machine, null if no bundle is published for it
     */
    public static BundlePlatform current() {
        final String name = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        final String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        final boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        final boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
        if (name.contains("linux") && x64) return LINUX;
        if (name.contains("windows") && x64) return WINDOWS;
        if ((name.contains("mac") || name.contains("darwin")) && arm64) return MACOS;
        return null;
    }

    /**
     * @param version version of a release
     * @return name of the archive of this version, also the name of its top folder followed by the suffix
     */
    public String archiveName(BundleVersion version) {
        return folderName(version) + archiveSuffix;
    }

    /**
     * @param version version of a release
     * @return name of the top folder of the archive of this version
     */
    public String folderName(BundleVersion version) {
        return "anari-" + os + '-' + arch + '-' + version;
    }

    /**
     * @return prefix of the folder names of this platform, followed by the version
     */
    String folderPrefix() {
        return "anari-" + os + '-' + arch + '-';
    }
}
