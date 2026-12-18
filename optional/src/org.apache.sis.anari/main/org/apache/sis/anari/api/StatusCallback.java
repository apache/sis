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
import java.util.logging.Level;

/**
 * Errors and other messages (warnings, validation messages, debug information etc.)
 * from the device are reported via a status callback.
 *
 * {@snippet lang=c :
 * typedef void (*ANARIStatusCallback)(const void* userPtr, ANARIDevice device, ANARIObject source, ANARIDataType sourceType, ANARIStatusSeverity severity, ANARIStatusCode code, const char* message);
 * }
 *
 * The callback is called from native code, possibly from threads of the device : an exception thrown
 * by {@link #report report} would abort the JVM, it is logged instead.
 *
 * @author Johann Sorel
 */
public abstract class StatusCallback {

    /**
     * Native entry point, never throws.
     */
    public final void call(MemorySegment userPtr, MemorySegment device, MemorySegment source, int sourceType, int severity, int code, MemorySegment message) {
        try {
            report(new Device(null, device),
                   new Object(null, null, null, source),
                   dataType(sourceType),
                   severity(severity),
                   statusCode(code),
                   AnariOO.isNull(message) ? "" : AnariOO.toString(message));
        } catch (Throwable ex) {
            try {
                AnariOO.LOGGER.log(Level.WARNING, "ANARI status callback failed", ex);
            } catch (Throwable ignore) {
                //nothing more can be done, an exception must not go back to native code
            }
        }
    }

    /**
     * @return the type for the code, {@link DataType#UNKNOWN} for codes not known by the binding
     */
    static DataType dataType(int code) {
        try {
            return DataType.forCode(code);
        } catch (IllegalArgumentException ex) {
            return DataType.UNKNOWN;
        }
    }

    /**
     * @return the severity for the code, {@link Severity#INFO} for codes not known by the binding
     */
    static Severity severity(int code) {
        try {
            return Severity.forCode(code);
        } catch (IllegalArgumentException ex) {
            return Severity.INFO;
        }
    }

    /**
     * @return the status for the code, {@link StatusCode#UNKNOWN_ERROR} for codes not known by the binding
     */
    static StatusCode statusCode(int code) {
        try {
            return StatusCode.forCode(code);
        } catch (IllegalArgumentException ex) {
            return StatusCode.UNKNOWN_ERROR;
        }
    }

    /**
     * Receives a status message. Called from native code, possibly from the threads of the device.
     */
    public abstract void report(Device device, Object source, DataType sourceType, Severity severity, StatusCode code, String message);

}
