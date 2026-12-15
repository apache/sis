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

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import org.opengis.metadata.lineage.ProcessStep;
import org.opengis.parameter.ParameterValueGroup;


/**
 * An operation applied to some given data to achieve whatever analyze or model transformation.
 * {@code Process} instances are created by {@link ProcessDescriptor} and can be executed in an
 * {@link ExecutorService}.
 *
 * <h2>Event notifications</h2>
 * All {@code Process} implementations <strong>must</strong> notify all their {@link ProcessListener}s
 * when the {@link #call()} method is starting and when it is terminating, either successfully, on
 * failure or after being {@linkplain #dismiss() dismissed}. Callers which poll the process instead
 * of registering a listener can get its current state with {@link #getStatus()}.
 *
 * @author Johann Sorel (Geomatys)
 */
public interface Process extends Callable<ParameterValueGroup> {
    /**
     * Description of the process algorithm and its input/output parameters.
     * The returned value is the descriptor that created this {@code Process} instance.
     *
     * @return The process descriptor.
     */
    ProcessDescriptor getDescriptor();

    /**
     * Returns the input values given to the {@link ProcessDescriptor#createProcess(ParameterValueGroup)} method.
     * The {@linkplain ParameterValueGroup#getDescriptor() descriptor} of those parameters is the instance returned by
     * <code>{@linkplain #getDescriptor()}.{@linkplain ProcessDescriptor#getInputDescriptor() getInputDescriptor()}</code>.
     *
     * @return The input parameter values (never {@code null}).
     *
     * @see ProcessDescriptor#getInputDescriptor()
     * @see ProcessStep#getSources()
     */
    ParameterValueGroup getInput();

    /**
     * Executes the process and returns the output in a new {@link ParameterValueGroup}.
     *
     * <div class="note"><b>Note:</b>
     * returning a parameter object may sound strange, since parameters are usually for
     * input values rather than output values. Note however that ISO 19115 does the same,
     * since the {@code ProcessStep} outputs is a collection of {@code Source} objects.
     * In both cases, the outputs may be used as inputs in the next step of a process chain.</div>
     *
     * <p>The following relations shall hold:</p>
     * <ul>
     *   <li>The {@linkplain ParameterValueGroup#getDescriptor() descriptor} of the returned parameters is the same instance than
     *   <code>{@linkplain #getDescriptor()}.{@linkplain ProcessDescriptor#getOutputDescriptor() getOutputDescriptor()}</code>.</li>
     *   <li>When the process is {@linkplain ProcessListener#completed completed}, the {@link ProcessEvent#getOutput()} value shall
     *       be the same than the return value of this {@code call()} method.</li>
     * </ul>
     *
     * <h4>Event notifications</h4>
     * For any {@linkplain #addListener registered listeners}, this method shall invoke the
     * following methods. Note that all notification events except {@code progressing} are
     * mandatory for all {@code Process} implementations.
     * <ul>
     *   <li>{@link ProcessListener#started(ProcessEvent) started} (<em>mandatory</em>) at the beginning of this {@code call()} method;</li>
     *   <li>{@link ProcessListener#progressing(ProcessEvent) progressing} (<em>optional</em>) during the process execution;</li>
     *   <li>When this {@code call()} method is about to exit, exactly <strong>one</strong> of the following:<ul>
     *     <li>{@link ProcessListener#completed(ProcessEvent) completed} on success,</li>
     *     <li>{@link ProcessListener#failed(ProcessEvent) failed} if an error occurred, or</li>
     *     <li>{@link ProcessListener#dismissed(ProcessEvent) dismissed} if the process stopped after a call to {@link #dismiss()}.</li></ul>
     *   </li>
     * </ul>
     *
     * @return The computation results as an parameter value groups.
     * @throws DismissProcessException if the process stopped after a call to {@link #dismiss()}.
     * @throws ProcessException if the process failed.
     *
     * @see ProcessDescriptor#getOutputDescriptor()
     * @see ProcessStep#getOutputs()
     */
    @Override
    ParameterValueGroup call() throws ProcessException;

    /**
     * Requests this process to stop. This method returns immediately, without waiting for the process to stop.
     * The process stops at the next point where it can stop safely, notifies its listeners with
     * {@link ProcessListener#dismissed(ProcessEvent) dismissed}, then {@link #call()} throws a
     * {@link DismissProcessException}.
     *
     * <ul>
     *   <li>If {@link #call()} has not been invoked yet, the process stops as soon as it starts.</li>
     *   <li>If the process has already terminated, this method does nothing.</li>
     *   <li>A process which cannot be stopped, for example a remote process refusing the request,
     *       terminates normally. Callers know whether the process stopped by the final event.</li>
     *   <li>This method can be invoked from any thread.</li>
     * </ul>
     *
     * @see ProcessListener#dismissed(ProcessEvent)
     * @see DismissProcessException
     */
    void dismiss();

    /**
     * Returns the current state of this process.
     * The returned event describes the process at the time of this call.
     * It is unrelated to the events sent to {@linkplain ProcessListener listeners}.
     *
     * <ul>
     *   <li>Before {@link #call()} is invoked, the {@linkplain ProcessEvent#getStatus() status} is
     *       {@link ProcessStatus#ACCEPTED} and the {@linkplain ProcessEvent#getProgress() progress} is {@link Float#NaN}.</li>
     *   <li>After a success, the {@linkplain ProcessEvent#getOutput() output} is the value returned by {@link #call()}.</li>
     *   <li>After a failure or a {@linkplain #dismiss() dismiss}, the {@linkplain ProcessEvent#getException() exception}
     *       is the one thrown by {@link #call()}.</li>
     *   <li>This method can be invoked from any thread while {@link #call()} is running.</li>
     * </ul>
     *
     * @return the current state of this process (never {@code null}).
     */
    ProcessEvent getStatus();

    /**
     * Returns a description of the process, the geographic inputs and outputs and other metadata.
     * Those metadata are suitable to processes on geographic data and may not be applicable to every kind of processes.
     * If this parameter is provided, then:
     * <ul>
     *   <li>{@link ProcessStep#getDate()} is the execution date and time of the process.</li>
     *   <li>{@link ProcessStep#getSources()} are the geographic {@linkplain Process#getInput() process inputs}.</li>
     *   <li>{@link ProcessStep#getOutputs()} are the geographic {@linkplain Process#call() process outputs}.</li>
     *   <li>{@link ProcessStep#getProcessingInformation()} is the {@linkplain Process#getDescriptor() process descriptor}.</li>
     * </ul>
     *
     * @return A description of the process, the geographic inputs and outputs and other metadata.
     */
    ProcessStep getMetadata();

    /**
     * Adds a listener to the list of objects to inform about the process progress.
     *
     * @param listener The listener to add.
     */
    void addListener(ProcessListener listener);

    /**
     * Removes a listener from the list of objects to inform about the process progress.
     *
     * @param listener The listener to remove.
     */
    void removeListener(ProcessListener listener);

    /**
     * Returns all registered listeners, or an empty array if none.
     *
     * @return The registered listeners.
     */
    ProcessListener[] getListeners();
}
