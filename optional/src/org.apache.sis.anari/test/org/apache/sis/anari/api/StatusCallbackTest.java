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
package org.apache.sis.anari.api;

import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Tests that the status callback never throws to the native code : an exception would abort the JVM.
 *
 * @author Johann Sorel
 */
public class StatusCallbackTest {

    /**
     * Codes unknown to the binding, a NULL message and a failing callback do not throw.
     */
    @Test
    public void testNeverThrows() {
        final List<java.lang.Object[]> received = new ArrayList<>();
        final StatusCallback callback = new StatusCallback() {
            @Override
            public void report(Device device, Object source, DataType sourceType, Severity severity, StatusCode code, String message) {
                received.add(new java.lang.Object[]{sourceType, severity, code, message});
                throw new IllegalStateException("callback failure");
            }
        };
        assertDoesNotThrow(() -> callback.call(MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL,
                -12345, 999, 777, MemorySegment.NULL));
        assertEquals(1, received.size());
        assertArrayEquals(new java.lang.Object[]{DataType.UNKNOWN, Severity.INFO, StatusCode.UNKNOWN_ERROR, ""}, received.get(0));
    }

    /**
     * An error without device is kept, it was an exception thrown to the native code.
     */
    @Test
    public void testErrorWithoutDevice() throws Exception {
        final ExceptionCatcher catcher = new ExceptionCatcher(new StatusCallback() {
            @Override
            public void report(Device device, Object source, DataType sourceType, Severity severity, StatusCode code, String message) {
            }
        });
        assertDoesNotThrow(() -> catcher.report(new Device(null, MemorySegment.NULL), new Object(null, null, null, MemorySegment.NULL),
                DataType.DEVICE, Severity.ERROR, StatusCode.UNKNOWN_ERROR, "no device"));
        assertThrows(AnariException.class, () -> catcher.checkException(0));
        //reported once
        assertDoesNotThrow(() -> catcher.checkException(0));
    }
}
