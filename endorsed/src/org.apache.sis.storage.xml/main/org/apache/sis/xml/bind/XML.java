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

import java.time.ZoneId;
import java.util.Map;
import java.util.Locale;
import java.util.TimeZone;
import java.util.logging.Filter;
import java.net.URL;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import javax.xml.transform.Source;
import javax.xml.transform.Result;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import org.apache.sis.util.Version;


/**
 * Provides convenience methods for marshalling and unmarshalling objects using <abbr>JAXB</abbr>.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.8
 */
public final class XML {
    /**
     * Specifies the locale to use for marshalling localizable objects.
     * The value for this property shall be an instance of {@link Locale} or a
     * {@link CharSequence} recognized by {@link org.apache.sis.util.Locales#parse(String)}.
     * See {@link org.apache.sis.xml.XML#LOCALE} (in the base module) for more information.
     */
    public static final String LOCALE = org.apache.sis.xml.XML.LOCALE;

    /**
     * Specifies the timezone to use for marshalling dates and times.
     * The value for this property shall be an instance of {@link ZoneId}, {@link TimeZone}, or a
     * {@link CharSequence} recognized by {@link ZoneId#of(String)} or {@link TimeZone#getTimeZone(String)}.
     * See {@link org.apache.sis.xml.XML#TIMEZONE} (in the base module) for more information.
     */
    public static final String TIMEZONE = org.apache.sis.xml.XML.TIMEZONE;

    /**
     * Specifies the root <abbr>URL</abbr>s of some schemas.
     * The value for this property shall be an instance of {@link Map Map&lt;String,String&gt;}.
     * See {@link org.apache.sis.xml.XML#SCHEMAS} (in the base module) for more information.
     */
    public static final String SCHEMAS = org.apache.sis.xml.XML.SCHEMAS;

    /**
     * Specifies the GML version of the document to be marshalled or unmarshalled.
     * The value can be {@link String} or {@link Version} object.
     * See {@link org.apache.sis.xml.XML#GML_VERSION} (in the base module) for more information.
     */
    public static final String GML_VERSION = org.apache.sis.xml.XML.GML_VERSION;

    /**
     * Specifies the metadata version of the document to be marshalled or unmarshalled.
     * The value can be {@link String} or {@link Version} object.
     * See {@link org.apache.sis.xml.XML#METADATA_VERSION} (in the base module) for more information.
     */
    public static final String METADATA_VERSION = org.apache.sis.xml.XML.METADATA_VERSION;

    /**
     * Specifies whether the unmarshalling process should accept any metadata or GML supported version
     * if the user did not specify an explicit version. The value can be a {@link Boolean} instance,
     * or {@code "true"} or {@code "false"} as a {@link String}.
     * See {@link org.apache.sis.xml.XML#LENIENT_UNMARSHAL} (in the base module) for more information.
     */
    public static final String LENIENT_UNMARSHAL = org.apache.sis.xml.XML.LENIENT_UNMARSHAL;

    /**
     * Allows client code to replace {@code xlink} or {@code uuidref} attributes by the actual data.
     * The value for this property shall be an instance of {@link ReferenceResolver}.
     * See {@link org.apache.sis.xml.XML#RESOLVER} (in the base module) for more information.
     */
    public static final String RESOLVER = org.apache.sis.xml.XML.RESOLVER;

    /**
     * Controls the behaviors of the (un)marshalling process when an element cannot be processed,
     * or alter the element values. The value for this property shall be an instance of {@link ValueConverter}.
     * See {@link org.apache.sis.xml.XML#CONVERTER} (in the base module) for more information.
     */
    public static final String CONVERTER = org.apache.sis.xml.XML.CONVERTER;

    /**
     * Allows marshallers to substitute some code lists by the simpler {@code <gco:CharacterString>} element.
     * The value for this property shall be a {@code String[]} array.
     * See {@link org.apache.sis.xml.XML#STRING_SUBSTITUTES} (in the base module) for more information.
     */
    public static final String STRING_SUBSTITUTES = org.apache.sis.xml.XML.STRING_SUBSTITUTES;

    /**
     * Specifies a listener to be notified when a non-fatal error occurred during the (un)marshalling.
     * The value for this property shall be an instance of {@link Filter}.
     * See {@link org.apache.sis.xml.XML#WARNING_FILTER} (in the base module) for more information.
     */
    public static final String WARNING_FILTER = org.apache.sis.xml.XML.WARNING_FILTER;

    /**
     * Do not allow instantiation on this class.
     */
    private XML() {
    }

    /**
     * Marshal the given object into a string.
     *
     * @param  object  the root of content tree to be marshalled.
     * @return the XML representation of the given object.
     * @throws JAXBException if an error occurred during the marshalling.
     */
    public static String marshal(final Object object) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.marshal(object);
    }

    /**
     * Marshal the given object into a stream.
     *
     * @param  object  the root of content tree to be marshalled.
     * @param  output  the stream where to write.
     * @throws JAXBException if an error occurred during the marshalling.
     */
    public static void marshal(final Object object, final OutputStream output) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        org.apache.sis.xml.XML.marshal(object, output);
    }

    /**
     * Marshal the given object into a file.
     *
     * @param  object  the root of content tree to be marshalled.
     * @param  output  the file to be written.
     * @throws JAXBException if an error occurred during the marshalling.
     */
    public static void marshal(final Object object, final File output) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        org.apache.sis.xml.XML.marshal(object, output);
    }

    /**
     * Marshal the given object into a path.
     *
     * @param  object  the root of content tree to be marshalled.
     * @param  output  the file to be written.
     * @throws JAXBException if an error occurred during the marshalling.
     */
    public static void marshal(final Object object, final Path output) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        org.apache.sis.xml.XML.marshal(object, output);
    }

    /**
     * Marshal the given object to a stream, <abbr>DOM</abbr> or other destinations.
     * This is the most flexible marshalling method provided in this {@code XML} class.
     * The destination is specified by the {@code output} argument implementation, for example
     * {@link javax.xml.transform.stream.StreamResult} for writing to a file or output stream.
     * The optional {@code properties} map can contain any key documented in this {@code XML} class,
     * together with the keys documented in the <i>supported properties</i> section of the
     * {@link Marshaller} class.
     *
     * @param  object      the root of content tree to be marshalled.
     * @param  output      the file to be written.
     * @param  properties  an optional map of properties to give to the marshaller, or {@code null} if none.
     * @throws JAXBException if a property has an illegal value, or if an error occurred during the marshalling.
     */
    public static void marshal(final Object object, final Result output, final Map<String,?> properties) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        org.apache.sis.xml.XML.marshal(object, output, properties);
    }

    /**
     * Unmarshal an object from the given string.
     * Note that the given argument is the XML document itself,
     * <strong>not</strong> a URL to a XML document.
     *
     * @param  xml  the XML representation of an object.
     * @return the object unmarshalled from the given input.
     * @throws JAXBException if an error occurred during the unmarshalling.
     */
    public static Object unmarshal(final String xml) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(xml);
    }

    /**
     * Unmarshal an object from the given stream.
     *
     * @param  input  the stream from which to read a XML representation.
     * @return the object unmarshalled from the given input.
     * @throws JAXBException if an error occurred during the unmarshalling.
     */
    public static Object unmarshal(final InputStream input) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(input);
    }

    /**
     * Unmarshal an object from the given <abbr>URL</abbr>.
     *
     * @param  input  the URL from which to read a XML representation.
     * @return the object unmarshalled from the given input.
     * @throws JAXBException if an error occurred during the unmarshalling.
     */
    public static Object unmarshal(final URL input) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(input);
    }

    /**
     * Unmarshal an object from the given file.
     *
     * @param  input  the file from which to read a XML representation.
     * @return the object unmarshalled from the given input.
     * @throws JAXBException if an error occurred during the unmarshalling.
     */
    public static Object unmarshal(final File input) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(input);
    }

    /**
     * Unmarshal an object from the given path.
     *
     * @param  input  the path from which to read a XML representation.
     * @return the object unmarshalled from the given input.
     * @throws JAXBException if an error occurred during the unmarshalling.
     */
    public static Object unmarshal(final Path input) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(input);
    }

    /**
     * Unmarshal an object from the given stream, <abbr>DOM</abbr> or other sources.
     * Together with the {@linkplain #unmarshal(Source, Class, Map) Unmarshal by Declared Type} variant,
     * this is the most flexible unmarshalling method provided in this {@code XML} class.
     * The source is specified by the {@code input} argument implementation, for example
     * {@link javax.xml.transform.stream.StreamSource} for reading from a file or input stream.
     * The optional {@code properties} map can contain any key documented in this {@code XML} class,
     * together with the keys documented in the <i>supported properties</i> section of the
     * {@link Unmarshaller} class.
     *
     * @param  input       the file from which to read a XML representation.
     * @param  properties  an optional map of properties to give to the unmarshaller, or {@code null} if none.
     * @return the object unmarshalled from the given input.
     * @throws JAXBException if a property has an illegal value, or if an error occurred during the unmarshalling.
     */
    public static Object unmarshal(final Source input, final Map<String,?> properties) throws JAXBException {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(input, properties);
    }

    /**
     * Unmarshal an object from the given stream, DOM or other sources.
     * Together with the {@linkplain #unmarshal(Source, Map) Unmarshal Global Root Element} variant,
     * this is the most flexible unmarshalling method provided in this {@code XML} class.
     * The source is specified by the {@code input} argument implementation, for example
     * {@link javax.xml.transform.stream.StreamSource} for reading from a file or input stream.
     * The optional {@code properties} map can contain any key documented in this {@code XML} class,
     * together with the keys documented in the <i>supported properties</i> section of the
     * {@link Unmarshaller} class.
     *
     * @param  <T>           compile-time value of the {@code declaredType} argument.
     * @param  input         the file from which to read a XML representation.
     * @param  declaredType  the JAXB mapped class of the object to unmarshal.
     * @param  properties    an optional map of properties to give to the unmarshaller, or {@code null} if none.
     * @return the object unmarshalled from the given input, wrapped in a JAXB element.
     * @throws JAXBException if a property has an illegal value, or if an error occurred during the unmarshalling.
     */
    public static <T> JAXBElement<T> unmarshal(final Source input, final Class<T> declaredType, final Map<String,?> properties)
            throws JAXBException
    {
        // Redirection for now, different implementation in a future version.
        return org.apache.sis.xml.XML.unmarshal(input, declaredType, properties);
    }
}
