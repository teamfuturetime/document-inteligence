package org.docintel.client;

public final class BackendEndpointTest {
    private static void rejects(Runnable action) {
        try { action.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Unsafe configuration accepted");
    }

    public static void main(String[] args) {
        BackendEndpoint debug = new BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true);
        assert debug.api("/api/v1/auth/session").toString().equals("http://10.0.2.2:8000/api/v1/auth/session");
        new BackendEndpoint("https://backend.example/", "https://web.example", false);
        new BackendEndpoint("http://[::1]:8000/", "http://[::1]:5173", true);
        for (String url : new String[] {"http://10.0.2.2:8000", "http://127.0.0.1:8000"}) {
            rejects(() -> new BackendEndpoint(url, "https://web.example", false));
        }
        for (String url : new String[] {"http://192.168.1.2:8000", "http://localhost.evil/", "http://127.1/",
                "https://user:password@backend.example", "https://backend.example/path", "https://backend.example/?token=x",
                "https://backend.example/#token", "https://backend.example:0", "https://backend.example:70000", "file:///tmp/x"}) {
            rejects(() -> new BackendEndpoint(url, "http://localhost:5173", true));
        }
        rejects(() -> new BackendEndpoint("http://10.0.2.2:8000", "http://10.0.2.2:5173", true));
        rejects(() -> new BackendEndpoint("https://backend.example", "https://web.example/", false));
        for (String path : new String[] {"//evil.example/api/v1/auth/login", "/api/v1/../auth/login", "/api/v1/%2e%2e/login",
                "/api/v1/auth/session?token=x", "/api/v1/auth/session#x", "/api/v1/auth//login", "/api/v1/auth\\login"}) {
            rejects(() -> debug.api(path));
        }
        System.out.println("BackendEndpointTest PASS: release/debug origins and path escape controls");
    }
}
