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
package org.apache.sis.setup;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import javax.sql.DataSource;
import java.sql.SQLException;
import org.apache.sis.system.Shutdown;
import org.apache.sis.system.Environment;
import org.apache.sis.util.internal.shared.MetadataServices;


/**
 * Provides system-wide configuration of the Apache <abbr>SIS</abbr> library.
 * Methods in this class can be used for overriding <abbr>SIS</abbr> default values.
 * Those methods can be used in final applications, but should not be used by libraries
 * in order to avoid interfering with user's settings.
 *
 * <h2>Methods having a system-wide effect on Apache <abbr>SIS</abbr> configuration</h2>
 * The following methods have system-wide effects on Apache <abbr>SIS</abbr> configuration,
 * but are not yet controlled through this {@code Configuration} class:
 *
 * <ul>
 *   <li>{@link org.apache.sis.util.logging.MonolineFormatter#install()}</li>
 *   <li>{@link org.apache.sis.util.logging.PerformanceLevel#setMinDuration(long, TimeUnit)}</li>
 * </ul>
 *
 * The following properties are defined by the standard Java environment.
 * Apache SIS reads those properties but does not modify them:
 *
 * <ul>
 *   <li>{@link Locale#getDefault()} (sometimes using {@link Locale.Category})</li>
 *   <li>{@link java.nio.charset.Charset#defaultCharset()}</li>
 *   <li>{@link java.util.TimeZone#getDefault()}</li>
 *   <li>{@link System#lineSeparator()}</li>
 *   <li>{@link java.io.File#pathSeparator}</li>
 *   <li>{@link java.io.File#separator}</li>
 * </ul>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 * @since SIS 1.0
 */
public final class Configuration {
    /**
     * The default configuration instance. We use instances instead of static methods in case we want
     * different configuration modes in a future Apache SIS version (for example a "strict" mode versus
     * a "lenient" mode), of for allowing configurations to be saved in a file and restored.
     */
    private static final Configuration DEFAULT = new Configuration();

    /**
     * Do not allow instantiation except by methods in this class.
     */
    private Configuration() {
    }

    /**
     * Returns the current configuration.
     *
     * @return the current configuration.
     */
    public static Configuration current() {
        return DEFAULT;
    }

    /**
     * Returns whether to relax the default security settings.
     * By default, Apache <abbr>SIS</abbr> applies the following restrictions:
     *
     * <ul>
     *   <li>Disable all accesses to external <abbr>DTD</abbr>s and external Entity References
     *       when reading <abbr>XML</abbr> documents.</li>
     *   <li>Accept to follow {@code xlink:href} only if it is an <abbr>XML</abbr> fragment or if the referenced file
     *       is in the same directory or in a sub-directory of the <abbr>GML</abbr> file containing the reference.</li>
     *   <li>Accept to open file referenced in coordinate operation only if the parameter is a datum shift grid file
     *       and the file is in the {@code $SIS_DATA/DatumChanges} directory, or (for any parameter) if the
     *       file is in the same directory or in a sub-directory of
     *       <abbr>JSON</abbr>, <abbr>GML</abbr> or <abbr>WKT</abbr> file containing the parameter value.</li>
     *   <li>Accept to connect to Amazon S3 storage only if the <abbr>TLS</abbr> certificate is valid.</li>
     * </ul>
     *
     * If the {@systemProperty org.apache.sis.trustedEnvironment} system property is set to {@code true},
     * the above listed restrictions are ignored. <b>This is generally not recommended</b>,
     * but is occasionally convenient for testing purposes with a self-hosted server using a self-signed certificate.
     * If {@code true}, a message will be logged at {@link Level#CONFIG} before an operation is executed with relaxed
     * security restrictions.
     *
     * @return whether the default security restrictions are relaxed.
     *
     * @see javax.xml.XMLConstants#ACCESS_EXTERNAL_DTD
     * @see javax.xml.XMLConstants#FEATURE_SECURE_PROCESSING
     * @see org.apache.sis.xml.ReferenceResolver#DEFAULT
     * @see org.apache.sis.referencing.operation.transform.MathTransformBuilder#getAccessControl()
     * @see org.apache.sis.cloud.aws.s3.FileService#TRUST_ALL_CERTIFICATES
     *
     * @since SIS 1.7
     */
    public boolean isTrustedEnvironment() {
        return Environment.isTrusted;
    }

    /**
     * Returns the data source for the <abbr>SIS</abbr>-wide "SpatialMetadata" database.
     * This method returns the first of the following steps that succeed:
     *
     * <ol class="verbose">
     *   <li>If a <abbr>JNDI</abbr> context exists,
     *       use the data source registered under the {@code "jdbc/SpatialMetadata"} name.</li>
     *   <li>Otherwise, if a default data source {@linkplain #setDatabase has been supplied}, use that data source.</li>
     *   <li>Otherwise, if the {@code SIS_DATA} environment variable is defined, use the following data sources
     *      if the corresponding database driver is found, in preference order:
     *       <ol>
     *         <li>{@code "jdbc:hsqldb:file:$SIS_DATA/Databases/SpatialMetadata"} (<abbr>HSQL</abbr>),</li>
     *         <li>{@code "jdbc:derby:$SIS_DATA/Databases/SpatialMetadata"} (Derby).</li>
     *       </ol>
     *       That database will be created if it does not exist. Note that this is the only case where
     *       Apache SIS may create the database since it is located in the directory managed by Apache SIS.</li>
     *   <li>Otherwise, if the {@code org.apache.sis.referencing.database} module is present on the module path,
     *       use the embedded database.</li>
     *   <li>Otherwise, if the Derby driver is present and the {@code "derby.system.home"} property is defined,
     *       use the data source for {@code "jdbc:derby:SpatialMetadata"}.
     *       This database will <strong>not</strong> be created if it does not exist.</li>
     *   <li>Otherwise, (no <abbr>JNDI</abbr>, no environment variable, no Derby property set), empty.</li>
     * </ol>
     *
     * @return the data source for the {@code "SpatialMetadata"} database.
     * @throws SQLException if an error occurred while fetching the database source.
     */
    public Optional<DataSource> getDatabase() throws SQLException {
        return Optional.of(MetadataServices.getInstance().getDataSource());
    }

    /**
     * Specifies the data source to use if no {@code "jdbc/SpatialMetadata"} source is binded to a JNDI environment.
     * Data source specified by JNDI has precedence over data source specified by this method in order to let users
     * control their data source. The following example shows how to setup a connection to a PostgreSQL database:
     *
     * {@snippet lang="java" :
     *     import org.postgresql.ds.PGSimpleDataSource;
     *
     *     class MyClass {
     *         private static DataSource createDataSource() {
     *             var ds = new PGSimpleDataSource();
     *             ds.setDatabaseName("SpatialMetadata");
     *             // Server default to "localhost".
     *             return ds;
     *         }
     *
     *         static initialize() {
     *             if (WANT_TO_CONFIGURE_JNDI) {
     *                 // Registration assuming that a JNDI implementation is available
     *                 Context env = (Context) InitialContext.doLookup("java:comp/env");
     *                 env.bind("jdbc/SpatialMetadata", createDataSource());
     *             }
     *
     *             // Fallback if there is no JNDI or no "SpatialMetadata" entry.
     *             Configuration.current().setDatabase(MyClass::createDataSource);
     *         }
     *     }
     *     }
     *
     * This method can be invoked only before the first attempt to {@linkplain #getDatabase() get the database}.
     * If the {@link DataSource} has already be obtained, then this method throws {@link IllegalStateException}.
     *
     * @param  source  supplier of data source to set.
     *         The supplier may return {@code null}, in which case it will be ignored.
     * @throws IllegalStateException if {@link DataSource} has already be obtained before this method call.
     *
     * @see <a href="https://sis.apache.org/epsg.html#jndi">How to use <abbr>EPSG</abbr> geodetic dataset</a>
     */
    public void setDatabase(final Supplier<DataSource> source) {
        MetadataServices.getInstance().setDataSource(Objects.requireNonNull(source));
    }

    /**
     * Shutdowns the Apache <abbr>SIS</abbr> library.
     * This method closes database connections and stops the daemon threads that were started by <abbr>SIS</abbr>.
     * <strong>The Apache <abbr>SIS</abbr> library shall not be used anymore after this method call.</strong>
     * Any use of Apache <abbr>SIS</abbr> after this method call may have unexpected effects.
     * In particular, it may cause memory leaks.
     *
     * <h4>When to shutdown Apache <abbr>SIS</abbr></h4>
     * This method should generally <strong>not</strong> be invoked, because Apache <abbr>SIS</abbr> registers
     * itself a {@linkplain Runtime#addShutdownHook(Thread) shutdown hook} to the Java Virtual Machine.
     * This method may be useful in embedded environments that do not allow the use of shutdown hooks,
     * or when waiting for the <abbr>JVM</abbr> shutdown is overly conservative.
     *
     * <p>If Apache <abbr>SIS</abbr> is shared by several applications (for example, if the <abbr>JAR</abbr>
     * files are in the Tomcat {@code lib/} directory or a Jetty server classpath), invoking this method during
     * the undeployment of one application would shutdown <abbr>SIS</abbr> for all other applications.
     * This risk can be mitigated by checking if <abbr>SIS</abbr> was loaded by the application class loader.
     * The current version of Apache <abbr>SIS</abbr> doesn't do this check.</p>
     *
     * <h4>Complete shutdown of Derby database</h4>
     * This method shutdowns only the databases used by Apache <abbr>SIS</abbr>.
     * If Apache Derby is used for the <abbr>EPSG</abbr> database, some Derby daemon threads may still be running.
     * Those daemons can be ignored in standalone applications, but may need to be stopped in embedded environments.
     * A complete Derby shutdown can be requested with the following code:
     *
     * {@snippet lang="java" :
     *     Configuration.current().shutdown();
     *     try {
     *         DriverManager.getConnection("jdbc:derby:;shutdown=true");
     *     } catch (SQLException e) {
     *         // Expected exception as per Derby documentation.
     *     }
     *     }
     *
     * @see <a href="https://db.apache.org/derby/docs/10.17/devguide/tdevdvlp40464.html">Shutting down Derby</a>
     *
     * @since SIS 1.5
     */
    public void shutdown() {
        try {
            Shutdown.stop(Configuration.class);
        } catch (Exception e) {
            Shutdown.log(Configuration.class, e);
        }
    }
}
