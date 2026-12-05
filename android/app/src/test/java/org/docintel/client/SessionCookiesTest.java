package org.docintel.client;

import java.net.CookieHandler;
import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class SessionCookiesTest {
    private static Map<String, List<String>> cookie(String value) {
        return Collections.singletonMap("Set-Cookie", Arrays.asList(value));
    }

    public static void main(String[] args) throws Exception {
        CookieHandler global = CookieHandler.getDefault();
        BackendEndpoint endpoint = new BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true);
        URI uri = endpoint.api("/api/v1/auth/login");
        SessionCookies alpha = new SessionCookies(endpoint);
        SessionCookies beta = new SessionCookies(endpoint);
        alpha.receive(uri, cookie("docintel_session=alpha; Path=/api/v1; HttpOnly; SameSite=Lax"));
        assert alpha.headers(uri).toString().contains("alpha");
        assert !beta.headers(uri).toString().contains("alpha");
        assert !alpha.headers(URI.create("http://10.0.2.2:8000/other")).toString().contains("alpha");
        alpha.receive(uri, cookie("docintel_session=evil; Domain=evil.example; Path=/api/v1"));
        assert !alpha.headers(uri).toString().contains("evil");
        try { alpha.headers(URI.create("https://other.example/api/v1/documents")); throw new AssertionError("Cookie leak"); }
        catch (IllegalArgumentException expected) { /* origin guard */ }
        alpha.receive(uri, cookie("docintel_session=gone; Path=/api/v1; Max-Age=0"));
        assert !alpha.headers(uri).toString().contains("alpha");
        alpha.receive(uri, cookie("docintel_session=secure; Path=/api/v1; Secure; HttpOnly"));
        assert !alpha.headers(uri).toString().contains("secure") : "Secure cookie must not be downgraded to HTTP";
        BackendEndpoint tls = new BackendEndpoint("https://backend.example", "https://web.example", false);
        SessionCookies secure = new SessionCookies(tls);
        URI https = tls.api("/api/v1/auth/session");
        secure.receive(https, cookie("docintel_session=ok; Path=/api/v1; Secure; HttpOnly"));
        assert secure.headers(https).values().toString().contains("docintel_session=ok");
        secure.clear();
        assert !secure.headers(https).values().toString().contains("docintel_session=ok");
        assert CookieHandler.getDefault() == global;
        assert !alpha.toString().contains("alpha");
        System.out.println("SessionCookiesTest PASS: owner/domain/path/Secure/logout isolation; host JVM only");
    }
}
