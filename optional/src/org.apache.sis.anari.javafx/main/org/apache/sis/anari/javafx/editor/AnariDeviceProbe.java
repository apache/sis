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

import java.lang.foreign.Arena;
import java.util.concurrent.CountDownLatch;
import javafx.application.Platform;
import org.apache.sis.anari.api.AnariOO;
import org.apache.sis.anari.api.Camera;
import org.apache.sis.anari.api.DataType;
import org.apache.sis.anari.api.Device;
import org.apache.sis.anari.api.Frame;
import org.apache.sis.anari.api.Library;
import org.apache.sis.anari.api.WaitMask;
import org.apache.sis.anari.javafx.AnariPane;

/**
 * Checks that an ANARI device library works on this machine by creating a device
 * and rendering a tiny frame. It runs in a separate process, see {@link AnariDevice#probe(String)},
 * because a device failing in native code may abort the whole JVM.
 *
 * Usage : {@code AnariDeviceProbe <library name>}, exit code is 0 if the device can render.
 *
 * @author Johann Sorel
 */
public final class AnariDeviceProbe {

    /** Time after which the test stops by itself, a little longer than the application waits for it. */
    private static final long MAX_SECONDS = AnariDevice.PROBE_TIMEOUT_SECONDS + 10;

    private AnariDeviceProbe() {
    }

    /**
     * Stop this process when the application which started it is gone, or after the maximum time : a test
     * left running holds the GPU memory of its device (Cycles compiling its GPU kernels may take minutes).
     */
    private static void watchdog() {
        final ProcessHandle parent = ProcessHandle.current().parent().orElse(null);
        final long end = System.nanoTime() + MAX_SECONDS * 1_000_000_000L;
        final Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ex) {
                    return;
                }
                if ((parent != null && !parent.isAlive()) || System.nanoTime() > end) {
                    Runtime.getRuntime().halt(2);
                }
            }
        }, "anari-device-test-watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    public static void main(String[] args) {
        watchdog();
        try {
            //same process context as the application : some devices conflict with the JavaFX rendering pipeline,
            //which is created when the toolkit starts, so no window is needed
            final CountDownLatch started = new CountDownLatch(1);
            Platform.startup(started::countDown);
            started.await();
            final Library library = new AnariOO(AnariPane.getAnari(), Arena.global()).loadLibrary(args[0], null);
            final Device device = library.newDevice("default").commit();
            final Frame frame = device.newFrame()
                    .setSize(4, 4)
                    .setChannelColor(DataType.UFIXED8_RGBA_SRGB)
                    .setRenderer(device.newRenderer("default").commit())
                    .setCamera(device.newCamera(Camera.SubType.PERSPECTIVE).commit())
                    .setWorld(device.newWorld().commit())
                    .commit();
            frame.render();
            frame.ready(WaitMask.WAIT);
            System.exit(0);
        } catch (Throwable ex) {
            ex.printStackTrace();
            System.exit(1);
        }
    }
}
