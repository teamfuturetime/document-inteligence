package org.docintel.client;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Blocking session operations. Bind to background execution and an Android JSON codec in #95/#96. */
public final class SessionClient {
    /** Immutable authorization for one account generation; diagnostic strings redact headers. */
    public static final class Lease {
        private final long ticket;
        private final SessionClient issuer;
        public final String ownerId;
        private final Map<String, String> headers;
        private Lease(SessionClient issuer, long ticket, String ownerId, Map<String, String> headers) {
            this.issuer = issuer;
            this.ticket = ticket;
            this.ownerId = ownerId;
            this.headers = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        }
        public Map<String, String> headers() { return headers; }
        @Override public String toString() { return "SessionLease[credentials redacted]"; }
    }
    public static final class StatusException extends IOException {
        private static final long serialVersionUID = 1L;
        public final int status;
        StatusException(int status) { super("Session API status " + status); this.status = status; }
    }
    public static final class StaleSessionException extends IOException {
        private static final long serialVersionUID = 1L;
        StaleSessionException() { super("Discarded response from a previous session"); }
    }

    private final BackendEndpoint endpoint;
    private final ApiTransport transport;
    private final SessionCodec codec;
    private final SessionScope scope = new SessionScope();
    private final SessionCookies cookies;

    public SessionClient(BackendEndpoint endpoint, ApiTransport transport, SessionCodec codec) {
        if (endpoint == null || transport == null || codec == null) throw new IllegalArgumentException("Missing session port");
        this.endpoint = endpoint;
        this.transport = transport;
        this.codec = codec;
        cookies = new SessionCookies(endpoint);
    }

    private synchronized long clear() {
        cookies.clear();
        return scope.beginTransition();
    }

    private void current(long ticket) throws StaleSessionException {
        if (!scope.isCurrent(ticket)) throw new StaleSessionException();
    }

    private Map<String, String> headers(String path, boolean write) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        if (write) {
            headers.put("Content-Type", "application/json");
            headers.put("Origin", endpoint.loginOrigin());
            headers.put("X-Requested-With", "docintel");
            if (scope.csrfToken() != null) headers.put("X-CSRF-Token", scope.csrfToken());
        }
        for (Map.Entry<String, List<String>> entry : cookies.headers(endpoint.api(path)).entrySet()) {
            if (!entry.getValue().isEmpty()) {
                // String.join requires API 26; bootstrap #95 currently targets minSdk 24.
                StringBuilder value = new StringBuilder();
                for (String part : entry.getValue()) {
                    if (value.length() > 0) value.append("; ");
                    value.append(part);
                }
                headers.put(entry.getKey(), value.toString());
            }
        }
        return headers;
    }

    private ApiTransport.Response exchange(ApiTransport.Request request, long ticket, CallCancellation cancellation) throws IOException {
        try {
            synchronized (this) { current(ticket); }
            cancellation.check();
            ApiTransport.Response response = transport.execute(request, cancellation);
            synchronized (this) {
                current(ticket);
                if (response.status == 401) clear();
            }
            return response;
        } finally {
            request.discard();
        }
    }

    private synchronized SessionCodec.State accept(ApiTransport.Response response, long ticket, boolean requireUser) throws IOException {
        current(ticket);
        if (response.status != 200) throw new StatusException(response.status);
        SessionCodec.State state;
        try { state = codec.decodeSession(response.body()); }
        catch (IllegalArgumentException invalid) { throw new IOException("Invalid session response contract"); }
        if (state == null || !state.mode.equals("session")) throw new IOException("Session profile required; no local fallback");
        if (state.userId == null) {
            clear();
            if (requireUser) throw new IOException("Login did not establish a session");
            return state;
        }
        URI uri = endpoint.api("/api/v1/auth/session");
        cookies.receive(uri, response.headers);
        boolean present = false;
        for (List<String> values : cookies.headers(uri).values()) {
            for (String value : values) if (value.contains("docintel_session=")) present = true;
        }
        if (!present) throw new IOException("No usable session cookie; check transport/Secure profile");
        scope.install(ticket, state.userId, state.csrfToken);
        return state;
    }

    public SessionCodec.State login(String username, char[] password, CallCancellation cancellation) throws IOException {
        if (username == null || !username.matches("[a-z][a-z0-9_-]{2,31}") || password == null
                || Character.codePointCount(password, 0, password.length) < 12
                || Character.codePointCount(password, 0, password.length) > 128) {
            throw new IllegalArgumentException("Invalid credentials contract");
        }
        long ticket;
        Map<String, String> loginHeaders;
        synchronized (this) {
            // The backend revokes the previous session when switching accounts.
            // Capture its cookie for this same-origin login, then clear local ownership.
            loginHeaders = headers("/api/v1/auth/login", true);
            ticket = clear();
        }
        char[] copy = password.clone();
        byte[] body = null;
        try {
            body = codec.encodeLogin(username, copy);
            ApiTransport.Request request;
            synchronized (this) {
                current(ticket);
                request = new ApiTransport.Request("POST", "/api/v1/auth/login", loginHeaders, body);
            }
            ApiTransport.Response response = exchange(request, ticket, cancellation);
            if (response.status == 401) throw new StatusException(401);
            return accept(response, ticket, true);
        } catch (IOException | RuntimeException failure) {
            synchronized (this) { if (scope.isCurrent(ticket)) clear(); }
            throw failure;
        } finally {
            Arrays.fill(copy, '\0');
            if (body != null) Arrays.fill(body, (byte) 0);
        }
    }

    public SessionCodec.State refresh(CallCancellation cancellation) throws IOException {
        long ticket;
        ApiTransport.Request request;
        synchronized (this) {
            ticket = scope.generation();
            request = new ApiTransport.Request("GET", "/api/v1/auth/session", headers("/api/v1/auth/session", false), new byte[0]);
        }
        ApiTransport.Response response = exchange(request, ticket, cancellation);
        synchronized (this) {
            if (response.status == 401) throw new StatusException(401);
            try { return accept(response, ticket, false); }
            catch (IOException | RuntimeException failure) {
                // Invalid/anonymous session state must not leave an old account active.
                if (scope.isCurrent(ticket) && response.status == 200) clear();
                throw failure;
            }
        }
    }

    /** Capture credentials and invalidate locally on the caller, before any queued IO. */
    public synchronized Logout prepareLogout() throws IOException {
        ApiTransport.Request request;
        long ticket;
        try {
            request = new ApiTransport.Request("POST", "/api/v1/auth/logout",
                    headers("/api/v1/auth/logout", true), new byte[0]);
        } finally {
            ticket = clear(); // Also clear if capturing the old request fails.
        }
        return new Logout(ticket, request);
    }

    /** One-shot old-session delivery; closing never invalidates a newer session. */
    public final class Logout implements AutoCloseable {
        private final long ticket;
        private ApiTransport.Request pending;

        private Logout(long ticket, ApiTransport.Request pending) {
            this.ticket = ticket;
            this.pending = pending;
        }

        public void send(CallCancellation cancellation) throws IOException {
            ApiTransport.Request request;
            synchronized (this) {
                if (pending == null) throw new IOException("Logout delivery already consumed or closed");
                request = pending;
                pending = null;
            }
            ApiTransport.Response response = exchange(request, ticket, cancellation);
            if (response.status != 204) throw new StatusException(response.status);
        }

        @Override public synchronized void close() {
            if (pending != null) { pending.discard(); pending = null; }
        }

        @Override public String toString() { return "Logout[credentials redacted]"; }
    }

    public void logout(CallCancellation cancellation) throws IOException {
        try (Logout pending = prepareLogout()) { pending.send(cancellation); }
    }

    public synchronized String ownerId() { return scope.ownerId(); }
    public synchronized Lease lease() throws IOException {
        if (!scope.isAuthenticated()) throw new StatusException(401);
        return new Lease(this, scope.generation(), scope.ownerId(), headers("/api/v1/documents", true));
    }
    /** Check before sending bytes and after responses; an old 401 cannot clear a new owner. */
    public synchronized void verify(Lease lease, int responseStatus) throws IOException {
        if (lease == null) throw new IllegalArgumentException("Missing session lease");
        if (lease.issuer != this) throw new StaleSessionException();
        current(lease.ticket);
        if (!lease.ownerId.equals(scope.ownerId())) throw new StaleSessionException();
        if (responseStatus == 401) { clear(); throw new StatusException(401); }
    }
    public synchronized void verifyDestination(Lease lease, URI uri) throws IOException {
        verify(lease, 0);
        URI allowed = endpoint.api("/api/v1/documents");
        if (uri == null || !allowed.getScheme().equalsIgnoreCase(uri.getScheme())
                || !allowed.getRawAuthority().equalsIgnoreCase(uri.getRawAuthority())
                || uri.getRawFragment() != null || !uri.getRawPath().startsWith("/api/v1/")) {
            throw new IOException("Product destination differs from the session endpoint");
        }
    }
    /** Local invalidation only; never implies the server received a logout request. */
    public synchronized void forget() { clear(); }
    @Override public String toString() { return "SessionClient[credentials redacted]"; }
}
