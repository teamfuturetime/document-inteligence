package org.docintel.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Blocking transport port. Invoke off the UI thread; a request is consumed once. */
public interface ApiTransport {
    Response execute(Request request, CallCancellation cancellation) throws IOException;

    final class Request {
        public final String method;
        public final String path;
        public final Map<String, String> headers;
        private final byte[] body;
        private boolean consumed;

        public Request(String method, String path, Map<String, String> headers, byte[] body) {
            if (!("GET".equals(method) || "POST".equals(method)) || body == null || body.length > 65536
                    || (method.equals("GET") && body.length != 0)) {
                throw new IllegalArgumentException("Invalid session request");
            }
            if (path == null || !path.matches("/api/v1/[A-Za-z0-9_/-]+") || path.contains("//")) {
                throw new IllegalArgumentException("Invalid API path");
            }
            Map<String, String> copy = new LinkedHashMap<>();
            for (Map.Entry<String, String> header : headers.entrySet()) {
                if (header.getKey() == null || !header.getKey().matches("[A-Za-z0-9-]+")
                        || header.getValue() == null || header.getValue().contains("\r") || header.getValue().contains("\n")) {
                    throw new IllegalArgumentException("Invalid request header");
                }
                copy.put(header.getKey(), header.getValue());
            }
            this.method = method;
            this.path = path;
            this.headers = Collections.unmodifiableMap(copy);
            this.body = body.clone();
        }

        synchronized byte[] consumeBody() {
            if (consumed) throw new IllegalStateException("Request already consumed; no automatic replay");
            consumed = true;
            byte[] copy = body.clone();
            Arrays.fill(body, (byte) 0);
            return copy;
        }

        public synchronized void discard() {
            consumed = true;
            Arrays.fill(body, (byte) 0);
        }

        @Override public String toString() { return "ApiRequest[" + method + ", body/headers redacted]"; }
    }

    final class Response {
        public final int status;
        public final Map<String, List<String>> headers;
        private final byte[] body;

        public Response(int status, Map<String, List<String>> headers, byte[] body) {
            if (status < 200 || status > 599 || body == null || body.length > 65536) {
                throw new IllegalArgumentException("Invalid bounded response");
            }
            this.status = status;
            Map<String, List<String>> copy = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null) {
                    copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
                }
            }
            this.headers = Collections.unmodifiableMap(copy);
            this.body = body.clone();
        }

        public byte[] body() { return body.clone(); }
        @Override public String toString() { return "ApiResponse[status=" + status + ", body/headers redacted]"; }
    }
}
