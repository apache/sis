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
 * State of a {@linkplain Process process} at the time of a {@linkplain ProcessEvent event}.
 * All values except {@link #PAUSED} are the job status codes of OGC API - Processes.
 *
 * @author Johann Sorel (Geomatys)
 *
 * @see ProcessEvent#getStatus()
 * @see Process#getStatus()
 * @see "OGC 18-062r2 section 7.12.2"
 */
public enum ProcessStatus {
    /**
     * The process has been created but {@link Process#call()} has not been invoked yet.
     */
    ACCEPTED,

    /**
     * The process is executing.
     * This is the status of events given to {@link ProcessListener#started(ProcessEvent) started},
     * {@link ProcessListener#progressing(ProcessEvent) progressing} and
     * {@link ProcessListener#resumed(ProcessEvent) resumed}.
     */
    RUNNING,

    /**
     * The process is suspended and will continue later.
     * This is the status of events given to {@link ProcessListener#paused(ProcessEvent) paused}.
     */
    PAUSED,

    /**
     * The process has completed successfully.
     * This is the status of events given to {@link ProcessListener#completed(ProcessEvent) completed}.
     */
    SUCCESSFUL,

    /**
     * The process has terminated because of an error.
     * This is the status of events given to {@link ProcessListener#failed(ProcessEvent) failed}.
     */
    FAILED,

    /**
     * The process has stopped after a call to {@link Process#dismiss()}.
     * This is the status of events given to {@link ProcessListener#dismissed(ProcessEvent) dismissed}.
     */
    DISMISSED;

    /**
     * Returns whether this status is final, meaning that the process will not change state anymore.
     *
     * @return {@code true} for {@link #SUCCESSFUL}, {@link #FAILED} and {@link #DISMISSED}.
     */
    public boolean isFinal() {
        return this == SUCCESSFUL || this == FAILED || this == DISMISSED;
    }
}
