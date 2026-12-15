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
package org.apache.sis.process;


/**
 * Thrown by {@link Process#call()} when the process stopped after a call to {@link Process#dismiss()}.
 *
 * @author Mehdi Sidhoum (Geomatys).
 */
public class DismissProcessException extends ProcessException {

    /**
     * Creates a new exception with the specified detail message.
     *
     * @param message The details message, or {@code null}.
     * @param process The process that failed, or {@code null}.
     */
    public DismissProcessException(String message, Process process) {
        super(message, process);
    }

    /**
     * Creates a new exception with the specified detail message and cause.
     *
     * @param message The details message, or {@code null}.
     * @param process The process that failed, or {@code null}.
     * @param cause   The cause, or {@code null}.
     */
    public DismissProcessException(String message, Process process, Throwable cause) {
        super(message, process, cause);
    }


}
