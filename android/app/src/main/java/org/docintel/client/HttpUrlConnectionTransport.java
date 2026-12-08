package org.docintel.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ProtocolException;
import java.net.URI;
import java.util.Arrays;
import java.util.Map;

/** Uses platform HTTPS defaults. No TLS override, redirect, cache, or application retry. */
public final class HttpUrlConnectionTransport implements ApiTransport {
    public interface ConnectionFactory { HttpURLConnection open(URI uri) throws IOException; }
    private final BackendEndpoint endpoint;
    private final ConnectionFactory factory;
    private final int timeoutMillis;

    public HttpUrlConnectionTransport(BackendEndpoint endpoint) {
        this(endpoint, uri -> (HttpURLConnection) uri.toURL().openConnection(), 10000);
    }

    public HttpUrlConnectionTransport(BackendEndpoint endpoint, ConnectionFactory factory, int timeoutMillis) {
        if (endpoint == null || factory == null || timeoutMillis < 1 || timeoutMillis > 30000) {
            throw new IllegalArgumentException("Invalid bounded transport configuration");
        }
        this.endpoint = endpoint;
        this.factory = factory;
        this.timeoutMillis = timeoutMillis;
    }

    @Override public Response execute(Request request, CallCancellation cancellation) throws IOException {
        byte[] body = request.consumeBody();
        HttpURLConnection connection = null;
        long deadline = System.nanoTime() + timeoutMillis * 1000000L;
        try {
            cancellation.check();
            connection = factory.open(endpoint.api(request.path));
            cancellation.attach(connection);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(timeoutMillis);
            connection.setReadTimeout(timeoutMillis);
            connection.setRequestMethod(request.method);
            for (Map.Entry<String, String> header : request.headers.entrySet()) {
                connection.setRequestProperty(header.getKey(), header.getValue());
            }
            if (request.method.equals("POST")) {
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream stream = connection.getOutputStream()) { stream.write(body); }
            }
            cancellation.check();
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) throw new ProtocolException("Backend redirects are not followed");
            if (status < 200 || status > 599) throw new ProtocolException("Invalid response status");
            String declared = connection.getHeaderField("Content-Length");
            if (declared != null) {
                try {
                    long length = Long.parseLong(declared);
                    if (length < 0 || length > 65536) throw new IOException("Session response exceeds limit");
                } catch (NumberFormatException invalid) { throw new IOException("Invalid response length"); }
            }
            byte[] result;
            try (InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                if (stream != null) {
                    int length;
                    while ((length = stream.read(buffer)) != -1) {
                        cancellation.check();
                        if (System.nanoTime() > deadline) throw new InterruptedIOException("Session deadline exceeded");
                        if (output.size() + length > 65536) throw new IOException("Session response exceeds limit");
                        output.write(buffer, 0, length);
                    }
                }
                result = output.toByteArray();
            }
            cancellation.check();
            if (System.nanoTime() > deadline) throw new InterruptedIOException("Session deadline exceeded");
            return new Response(status, connection.getHeaderFields(), result);
        } finally {
            Arrays.fill(body, (byte) 0);
            if (connection != null) {
                cancellation.detach(connection);
                connection.disconnect();
            }
        }
    }
}
