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

import org.apache.sis.anari.bundle.BundleVersion;
import org.apache.sis.anari.javafx.bundle.BundleUpdater.State;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link BundleUpdater}.
 *
 * @author Johann Sorel
 */
public class BundleUpdaterTest {

    private static final BundleVersion OLD = new BundleVersion("2026-11-24"), NEW = new BundleVersion("2026-12-16");

    @Test
    public void testEvaluate() {
        assertEquals(State.MISSING,          BundleUpdater.evaluate(false, null, false, NEW,  false));
        assertEquals(State.NO_RELEASE,       BundleUpdater.evaluate(false, null, false, null, false));
        assertEquals(State.CHECK_FAILED,     BundleUpdater.evaluate(false, null, false, null, true));
        assertEquals(State.CHECK_FAILED,     BundleUpdater.evaluate(true,  OLD,  false, null, true));
        assertEquals(State.UPDATE_AVAILABLE, BundleUpdater.evaluate(true,  OLD,  false, NEW,  false));
        assertEquals(State.UP_TO_DATE,       BundleUpdater.evaluate(true,  NEW,  false, NEW,  false));
        assertEquals(State.UP_TO_DATE,       BundleUpdater.evaluate(true,  NEW,  false, null, false));
        assertEquals(State.UNKNOWN_VERSION,  BundleUpdater.evaluate(true,  null, false, NEW,  false));
    }

    /**
     * A bundle waiting for a restart is not proposed again, but a more recent one is.
     */
    @Test
    public void testRestart() {
        assertEquals(State.RESTART_NEEDED,   BundleUpdater.evaluate(true, NEW,  true, NEW,  false));
        assertEquals(State.RESTART_NEEDED,   BundleUpdater.evaluate(true, null, true, NEW,  false));
        assertEquals(State.RESTART_NEEDED,   BundleUpdater.evaluate(true, NEW,  true, null, true));
        assertEquals(State.UPDATE_AVAILABLE, BundleUpdater.evaluate(true, OLD,  true, NEW,  false));
    }
}
