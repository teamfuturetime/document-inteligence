package org.docintel.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class SessionClientTest {
    private static final String ALPHA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String BETA = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    private static final String CSRF = "ccccccccccccccccccccccccccccccccccccccccccc";
    private static final char[] PASSWORD = "synthetic-secret-only".toCharArray();
    // Marker codec is a double, not a JSON implementation or a generated Kotlin client.
    private static final SessionCodec CODEC = new SessionCodec() {
        @Override public byte[] encodeLogin(String user, char[] password) {
            return user.getBytes(StandardCharsets.UTF_8);
        }
        @Override public State decodeSession(byte[] bytes) {
            String value = new String(bytes, StandardCharsets.UTF_8);
            if (value.equals("anonymous")) return new State("session", null, null);
            if (value.equals("local")) return new State("local", null, null);
            return new State("session", value.equals("alpha") ? ALPHA : BETA, CSRF);
        }
    };

    private static ApiTransport.Response response(int status, String marker, String cookie) {
        Map<String, List<String>> headers = cookie == null ? Collections.emptyMap()
                : Collections.singletonMap("Set-Cookie", Collections.singletonList(cookie));
        return new ApiTransport.Response(status, headers, marker.getBytes(StandardCharsets.UTF_8));
    }

    public static void main(String[] args) throws Exception {
        BackendEndpoint endpoint = new BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true);
        final int[] status = {200};
        final String[] marker = {"alpha"};
        final ApiTransport.Request[] last = {null};
        final int[] calls = {0};
        ApiTransport fake = (request, cancel) -> {
            request.consumeBody(); calls[0]++; last[0] = request;
            return response(status[0], marker[0], "docintel_session=opaque; Path=/api/v1; HttpOnly");
        };
        SessionClient client = new SessionClient(endpoint, fake, CODEC);
        client.login("alpha", PASSWORD, new CallCancellation());
        assert client.ownerId().equals(ALPHA);
        assert last[0].headers.get("Origin").equals("http://localhost:5173");
        assert last[0].headers.get("X-Requested-With").equals("docintel");
        client.login("beta", PASSWORD, new CallCancellation());
        assert last[0].headers.get("Cookie").contains("docintel_session=opaque")
                : "Same-origin account switch must allow backend to revoke the old session";
        client.refresh(new CallCancellation());
        assert last[0].headers.get("Cookie").contains("docintel_session=opaque");
        status[0] = 403;
        try { client.refresh(new CallCancellation()); throw new AssertionError("403 hidden"); }
        catch (SessionClient.StatusException expected) { assert expected.status == 403; }
        assert client.ownerId().equals(ALPHA) : "403 is not a verified logout";
        status[0] = 401;
        try { client.refresh(new CallCancellation()); throw new AssertionError("401 hidden"); }
        catch (SessionClient.StatusException expected) { assert expected.status == 401; }
        assert client.ownerId() == null;
        try { client.login("alpha", PASSWORD, new CallCancellation()); throw new AssertionError("Invalid login hidden"); }
        catch (SessionClient.StatusException expected) { assert expected.status == 401; }
        status[0] = 200;
        client.login("alpha", PASSWORD, new CallCancellation());
        status[0] = 204;
        client.logout(new CallCancellation());
        assert client.ownerId() == null && last[0].headers.get("X-CSRF-Token").equals(CSRF);
        int before = calls[0];
        CallCancellation stop = new CallCancellation(); stop.cancel();
        try { client.login("alpha", PASSWORD, stop); throw new AssertionError("Cancelled login dispatched"); }
        catch (IOException expected) { assert calls[0] == before; }
        assert client.ownerId() == null;
        SessionClient secureOnHttp = new SessionClient(endpoint, (r, c) -> response(200, "alpha", "docintel_session=opaque; Path=/api/v1; Secure"), CODEC);
        try { secureOnHttp.login("alpha", PASSWORD, new CallCancellation()); throw new AssertionError("Unusable Secure cookie accepted"); }
        catch (IOException expected) { assert secureOnHttp.ownerId() == null; }
        SessionClient local = new SessionClient(endpoint, (r, c) -> response(200, "local", null), CODEC);
        try { local.login("alpha", PASSWORD, new CallCancellation()); throw new AssertionError("Silent local fallback"); }
        catch (IOException expected) { assert local.ownerId() == null; }
        status[0] = 200;
        client.login("alpha", PASSWORD, new CallCancellation());
        marker[0] = "anonymous";
        assert client.refresh(new CallCancellation()).userId == null && client.ownerId() == null;
        SessionClient failedLogout = new SessionClient(endpoint, (r, c) -> {
            if (r.path.endsWith("logout")) throw new IOException("Synthetic lost ACK");
            return response(200, "alpha", "docintel_session=opaque; Path=/api/v1");
        }, CODEC);
        failedLogout.login("alpha", PASSWORD, new CallCancellation());
        try { failedLogout.logout(new CallCancellation()); throw new AssertionError("Lost ACK hidden"); }
        catch (IOException expected) { assert failedLogout.ownerId() == null; }
        assert !client.toString().contains(CSRF);
        marker[0] = "alpha";
        client.login("alpha", PASSWORD, new CallCancellation());
        int callsBeforeForget = calls[0];
        client.forget();
        assert client.ownerId() == null && calls[0] == callsBeforeForget;
        System.out.println("SessionClientTest PASS: handshake headers/cookie/CSRF/401/403/logout doubles");
    }
}
