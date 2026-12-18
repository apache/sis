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

/**
 * {@snippet lang=c :
 * typedef unsigned ANARIWaitMask;
 * }
 *
 * @author Johann Sorel
 */
public enum WaitMask {
    /**
     * Return immediately with the current status, without blocking.
     */
    NO_WAIT(0),
    /**
     * Block the calling thread until the operation has completed.
     */
    WAIT(1);
    public final int code;

    private WaitMask(int code) {
        this.code = code;
    }

    /**
     * Look up the enum constant matching the given native {@code ANARIWaitMask} value.
     */
    public static WaitMask forCode(int code) {
        for (WaitMask dt : WaitMask.values()) {
            if (dt.code == code) return dt;
        }
        throw new IllegalArgumentException("Unknown code " + code);
    }
}
