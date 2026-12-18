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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Catch severe error to raise java exceptions.
 *
 * @author Johann Sorel
 */
final class ExceptionCatcher extends StatusCallback {

    private final StatusCallback sub;
    private final Map<Long,AnariException> lastExceptions = new HashMap<>();
    /** Receive all messages after the main callback, see {@link Device#addStatusListener(StatusCallback)}. */
    private final List<StatusCallback> listeners = new CopyOnWriteArrayList<>();

    public ExceptionCatcher(StatusCallback sub) {
        this.sub = sub;
    }

    /**
     * Called from native code : must not throw, see {@link StatusCallback#call}.
     * An error without device (for example while the device is created) is kept under the address 0.
     */
    @Override
    public void report(Device device, Object source, DataType sourceType, Severity severity, StatusCode code, String message) {
        if (Severity.FATAL_ERROR.equals(severity) || Severity.ERROR.equals(severity)) {
            final AnariException ex = new AnariException(device, source, sourceType, severity, code, message);
            synchronized (this) {
                lastExceptions.put(device.getPointer().address(), ex);
            }
        }
        //outside the lock : the callback or the log handlers may be slow
        if (sub != null) {
            sub.report(device, source, sourceType, severity, code, message);
        } else {
            AnariOO.LOGGER.log(severity.logLevel, "ANARI:" + severity +" " + code +" " +device + " " + source + " " + sourceType + "\n\t| " + message.replace("\n", "\n\t| "));
        }
        for (StatusCallback listener : listeners) {
            try {
                listener.report(device, source, sourceType, severity, code, message);
            } catch (Throwable ex) {
                AnariOO.LOGGER.log(Level.WARNING, "ANARI status listener failed", ex);
            }
        }
    }

    void addListener(StatusCallback listener) {
        listeners.add(listener);
    }

    void removeListener(StatusCallback listener) {
        listeners.remove(listener);
    }

    public synchronized void checkException(long objectId) throws AnariException {
        final AnariException ex = lastExceptions.remove(objectId);
        if (ex != null) throw ex;
    }

}
