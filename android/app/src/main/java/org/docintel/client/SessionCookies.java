package org.docintel.client;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory, endpoint-scoped jar. Never installs a process-global CookieHandler. */
public final class SessionCookies {
    private final URI origin;
    private final CookieManager manager;

    public SessionCookies(BackendEndpoint endpoint) {
        origin = endpoint.api("/api/v1/auth/session");
        manager = new CookieManager(null, new CookiePolicy() {
            @Override public boolean shouldAccept(URI uri, HttpCookie cookie) {
                return sameOrigin(uri) && cookie.getName().equals("docintel_session")
                        && "/api/v1".equals(cookie.getPath())
                        && CookiePolicy.ACCEPT_ORIGINAL_SERVER.shouldAccept(uri, cookie);
            }
        });
    }

    private boolean sameOrigin(URI uri) {
        return uri != null && origin.getScheme().equalsIgnoreCase(uri.getScheme())
                && origin.getRawAuthority().equalsIgnoreCase(uri.getRawAuthority());
    }

    public synchronized Map<String, List<String>> headers(URI uri) throws IOException {
        if (!sameOrigin(uri)) throw new IllegalArgumentException("Cross-origin cookie access");
        Map<String, List<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : manager.get(uri, Collections.emptyMap()).entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(copy);
    }

    public synchronized void receive(URI uri, Map<String, List<String>> headers) throws IOException {
        if (!sameOrigin(uri)) throw new IllegalArgumentException("Cross-origin Set-Cookie");
        manager.put(uri, headers);
    }

    public synchronized void clear() { manager.getCookieStore().removeAll(); }
    @Override public String toString() { return "SessionCookies[redacted]"; }
}
