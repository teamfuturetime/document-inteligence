package org.docintel.client;

import java.net.URI;
import java.util.Locale;

/** Validates configuration without changing Android network security or TLS trust. */
public final class BackendEndpoint {
    private final URI base;
    private final String origin;

    public BackendEndpoint(String baseUrl, String loginOrigin, boolean debug) {
        base = checkedOrigin(baseUrl, debug, true);
        checkedOrigin(loginOrigin, debug, false);
        origin = loginOrigin;
    }

    private static URI checkedOrigin(String value, boolean debug, boolean baseUrl) {
        if (value == null) throw new IllegalArgumentException("Missing origin");
        URI uri;
        try { uri = URI.create(value); }
        catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Invalid origin");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        String path = uri.getRawPath();
        if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null || uri.getPort() == 0 || uri.getPort() > 65535
                || (path != null && !path.isEmpty() && !(baseUrl && path.equals("/")))) {
            throw new IllegalArgumentException("Expected a bare backend origin");
        }
        host = host.toLowerCase(Locale.ROOT);
        boolean loopback = host.equals("localhost") || host.equals("127.0.0.1")
                || host.equals("::1") || host.equals("[::1]");
        // An insecure login Origin must satisfy the backend's loopback-only profile.
        boolean debugHost = loopback || (baseUrl && host.equals("10.0.2.2"));
        if (!scheme.equals("https") && !(debug && scheme.equals("http") && debugHost)) {
            throw new IllegalArgumentException("HTTPS required outside explicit debug loopback");
        }
        return uri;
    }

    public URI api(String path) {
        if (path == null || !path.matches("/api/v1/[A-Za-z0-9_/-]+") || path.contains("//")) {
            throw new IllegalArgumentException("Expected an API path without query or traversal");
        }
        return base.resolve(path);
    }

    public String loginOrigin() { return origin; }
}
