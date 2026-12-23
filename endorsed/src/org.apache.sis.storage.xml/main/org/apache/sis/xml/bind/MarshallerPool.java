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
package org.apache.sis.xml.bind;

import java.util.Map;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.Unmarshaller;
import org.apache.sis.xml.XML;


/**
 * Creates and configures {@link Marshaller} or {@link Unmarshaller} objects for use with Apache <abbr>SIS</abbr>.
 * Users fetch (un)marshallers by calls to the {@link #acquireMarshaller()} or {@link #acquireUnmarshaller()} methods,
 * and can restitute the (un)marshaller to the pool after usage like below:
 *
 * {@snippet lang="java" :
 *     Marshaller marshaller = pool.acquireMarshaller();
 *     marshaller.marchall(...);
 *     pool.recycle(marshaller);
 *     }
 *
 * The (un)marshallers created by this class can optionally by configured with the SIS-specific
 * properties defined in the {@link XML} class, in addition to <abbr>JAXB</abbr> standard properties.
 *
 * <p>The same {@code MarshallerPool} instance can be safely used by many threads without synchronization
 * on the part of the caller. Subclasses should make sure that any overridden methods remain safe to call
 * from multiple threads.</p>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 *
 * @see XML
 *
 * @since SIS 1.8
 */
public class MarshallerPool extends org.apache.sis.xml.MarshallerPool {
    /**
     * Creates a new factory using the <abbr>SIS</abbr> default {@code JAXBContext} instance.
     * The {@code properties} map is optional. If non-null, then the keys can be {@link XML} constants or the
     * names of any other properties recognized by <em>both</em> {@code Marshaller} and {@code Unmarshaller}
     * implementations.
     *
     * <p><b>Tip:</b> if the properties for the {@code Marshaller} differ from the properties
     * for the {@code Unmarshaller}, then consider overriding the {@link #createMarshaller()}
     * or {@link #createUnmarshaller()} methods instead.</p>
     *
     * @param  properties  the properties to be given to the (un)marshaller, or {@code null} if none.
     * @throws JAXBException if the JAXB context cannot be created.
     */
    public MarshallerPool(final Map<String,?> properties) throws JAXBException {
        super(properties);
    }

    /**
     * Creates a new factory using the given <abbr>JAXB</abbr> context.
     * The {@code properties} map is optional. If non-null, then the keys can be {@link XML} constants or the
     * names of any other properties recognized by <em>both</em> {@code Marshaller} and {@code Unmarshaller}
     * implementations.
     *
     * <p><b>Tip:</b> if the properties for the {@code Marshaller} differ from the properties
     * for the {@code Unmarshaller}, then consider overriding the {@link #createMarshaller()}
     * or {@link #createUnmarshaller()} methods instead.</p>
     *
     * @param  context     the <abbr>JAXB</abbr> context.
     * @param  properties  the properties to be given to the (un)marshaller, or {@code null} if none.
     * @throws JAXBException if the marshaller pool cannot be created.
     */
    public MarshallerPool(final JAXBContext context, final Map<String,?> properties) throws JAXBException {
        super(context, properties);
    }

    /**
     * Returns a JAXB marshaller from the pool. If there is no marshaller currently available
     * in the pool, then this method will {@linkplain #createMarshaller() create} a new one.
     *
     * <p>This method should be used as below:</p>
     *
     * {@snippet lang="java" :
     *     Marshaller marshaller = pool.acquireMarshaller();
     *     marshaller.marchall(...);
     *     pool.recycle(marshaller);
     *     }
     *
     * Note that {@link #recycle(Marshaller)} shall not be invoked in case of exception,
     * because the marshaller may be in an invalid state.
     *
     * @return a marshaller configured for formatting <abbr>OGC</abbr>/<abbr>ISO</abbr> XML.
     * @throws JAXBException if an error occurred while creating and configuring a marshaller.
     */
    @Override
    public Marshaller acquireMarshaller() throws JAXBException {
        return super.acquireMarshaller();
    }

    /**
     * Returns a JAXB unmarshaller from the pool. If there is no unmarshaller currently available
     * in the pool, then this method will {@linkplain #createUnmarshaller() create} a new one.
     *
     * <p>This method should be used as below:</p>
     *
     * {@snippet lang="java" :
     *     Unmarshaller unmarshaller = pool.acquireUnmarshaller();
     *     Unmarshaller.unmarchall(...);
     *     pool.recycle(unmarshaller);
     *     }
     *
     * Note that {@link #recycle(Unmarshaller)} shall not be invoked in case of exception,
     * because the unmarshaller may be in an invalid state.
     *
     * @return a unmarshaller configured for parsing <abbr>OGC</abbr>/<abbr>ISO</abbr> XML.
     * @throws JAXBException if an error occurred while creating and configuring the unmarshaller.
     */
    @Override
    public Unmarshaller acquireUnmarshaller() throws JAXBException {
        return super.acquireUnmarshaller();
    }

    /**
     * Declares a marshaller as available for reuse.
     * The caller should not use anymore the given marshaller after this method call,
     * since the marshaller may be re-used by another thread at any time after recycle.
     *
     * <p><b>Cautions:</b></p>
     * <ul>
     *   <li>Do not invoke this method if the marshaller threw an exception, since the
     *       marshaller may be in an invalid state. In particular, this method should not
     *       be invoked in a {@code finally} block.</li>
     *   <li>Do not invoke this method twice for the same marshaller, unless the marshaller
     *       has been obtained by a new call to {@link #acquireMarshaller()}.
     *       In case of doubt, it is better to not recycle the marshaller at all.</li>
     * </ul>
     *
     * Note that this method does not close any output stream.
     * Closing the marshaller stream is caller's or JAXB responsibility.
     *
     * @param  marshaller  the marshaller to return to the pool.
     */
    @Override
    public void recycle(final Marshaller marshaller) {
        super.recycle(marshaller);
    }

    /**
     * Declares a unmarshaller as available for reuse.
     * The caller should not use anymore the given unmarshaller after this method call,
     * since the unmarshaller may be re-used by another thread at any time after recycle.
     *
     * <p><b>Cautions:</b></p>
     * <ul>
     *   <li>Do not invoke this method if the unmarshaller threw an exception, since the
     *       unmarshaller may be in an invalid state. In particular, this method should not
     *       be invoked in a {@code finally} block.</li>
     *   <li>Do not invoke this method twice for the same unmarshaller, unless the unmarshaller
     *       has been obtained by a new call to {@link #acquireUnmarshaller()}.
     *       In case of doubt, it is better to not recycle the unmarshaller at all.</li>
     * </ul>
     *
     * Note that this method does not close any input stream.
     * Closing the unmarshaller stream is caller's or JAXB responsibility.
     *
     * @param  unmarshaller  the unmarshaller to return to the pool.
     */
    @Override
    public void recycle(final Unmarshaller unmarshaller) {
        super.recycle(unmarshaller);
    }

    /**
     * Creates an configures a new <abbr>JAXB</abbr> marshaller.
     * This method is invoked only when no existing marshaller is available in the pool.
     * Subclasses can override this method if they need to change the marshaller configuration.
     *
     * @return a new marshaller configured for formatting <abbr>OGC</abbr>/<abbr>ISO</abbr> XML.
     * @throws JAXBException if an error occurred while creating and configuring the marshaller.
     *
     * @see #context
     * @see #acquireMarshaller()
     */
    @Override
    protected Marshaller createMarshaller() throws JAXBException {
        return super.createMarshaller();
    }

    /**
     * Creates an configures a new <abbr>JAXB</abbr> unmarshaller.
     * This method is invoked only when no existing unmarshaller is available in the pool.
     * Subclasses can override this method if they need to change the unmarshaller configuration.
     *
     * @return a new unmarshaller configured for parsing <abbr>OGC</abbr>/<abbr>ISO</abbr> XML.
     * @throws JAXBException if an error occurred while creating and configuring the unmarshaller.
     *
     * @see #context
     * @see #acquireUnmarshaller()
     */
    @Override
    protected Unmarshaller createUnmarshaller() throws JAXBException {
        return super.createUnmarshaller();
    }
}
