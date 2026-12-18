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
package org.apache.sis.anari.bundle;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;

/**
 * A file read from an URL : HTTP and HTTPS with redirections (GitHub release assets are redirected),
 * or any other scheme supported by {@link java.net.URL}, like {@code file:}.
 *
 * @param input content of the file, to close
 * @param length length in bytes, -1 if unknown
 *
 * @author Johann Sorel
 */
record RemoteFile(InputStream input, long length) implements AutoCloseable {

    /** Longest wait for a connection and for the response headers. */
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    /** Client name sent to the servers. */
    private static final String USER_AGENT = "apache-sis";

    /**
     * @param uri location of the file
     * @return the opened file
     * @throws IOException if the file can not be read, or the server answers with an error
     */
    static RemoteFile open(URI uri) throws IOException, InterruptedException {
        final String scheme = (uri.getScheme() == null) ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("http") || scheme.equals("https")) {
            final HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(TIMEOUT)
                    .build();
            final HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("User-Agent", USER_AGENT)
                    .timeout(TIMEOUT)
                    .GET()
                    .build();
            final HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                response.body().close();
                throw new IOException("HTTP error " + response.statusCode() + " for " + uri);
            }
            return new RemoteFile(response.body(), response.headers().firstValueAsLong("content-length").orElse(-1));
        }
        final URLConnection connection = uri.toURL().openConnection();
        connection.setConnectTimeout((int) TIMEOUT.toMillis());
        connection.setReadTimeout((int) TIMEOUT.toMillis());
        return new RemoteFile(connection.getInputStream(), connection.getContentLengthLong());
    }

    @Override
    public void close() throws IOException {
        input.close();
    }
}
