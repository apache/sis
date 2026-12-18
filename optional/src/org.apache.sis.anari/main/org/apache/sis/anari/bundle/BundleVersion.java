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

import java.util.Arrays;
import java.util.Objects;

/**
 * Version of an ANARI bundle, like {@code 2026-11-24} or {@code 1.2.0}.
 * Versions are compared by their numbers, from left to right : {@code 1.10 > 1.9}.
 *
 * @author Johann Sorel
 */
public final class BundleVersion implements Comparable<BundleVersion> {

    private final String text;
    /** Numbers of the version, from left to right. */
    private final long[] numbers;

    /**
     * @param text version as written in the release log
     * @throws IllegalArgumentException if the text has no number or characters other than digits and separators
     */
    public BundleVersion(String text) {
        this.text = Objects.requireNonNull(text).trim();
        if (!this.text.matches("[0-9]+([.\\-_][0-9]+)*")) {
            throw new IllegalArgumentException("Invalid bundle version : " + text);
        }
        numbers = Arrays.stream(this.text.split("[.\\-_]")).mapToLong(Long::parseLong).toArray();
    }

    /**
     * @param text version text, may be null
     * @return the version, null if the text is null or not a version
     */
    public static BundleVersion parse(String text) {
        if (text == null) return null;
        try {
            return new BundleVersion(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Override
    public int compareTo(BundleVersion other) {
        for (int i = 0; i < Math.max(numbers.length, other.numbers.length); i++) {
            final long a = (i < numbers.length) ? numbers[i] : 0;
            final long b = (i < other.numbers.length) ? other.numbers[i] : 0;
            if (a != b) return Long.compare(a, b);
        }
        return 0;
    }

    /**
     * @return true if this version is more recent than the given one
     */
    public boolean isNewerThan(BundleVersion other) {
        return compareTo(other) > 0;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof BundleVersion other && compareTo(other) == 0;
    }

    @Override
    public int hashCode() {
        int end = numbers.length;
        while (end > 0 && numbers[end - 1] == 0) end--;
        return Arrays.hashCode(Arrays.copyOf(numbers, end));
    }

    @Override
    public String toString() {
        return text;
    }
}
