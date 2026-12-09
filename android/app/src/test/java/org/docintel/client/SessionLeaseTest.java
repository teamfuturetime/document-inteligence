package org.docintel.client;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

public final class SessionLeaseTest {
    public static void main(String[] args) throws Exception {
        SessionCodec codec = new SessionCodec() {
            public byte[] encodeLogin(String name, char[] password) { return name.getBytes(StandardCharsets.UTF_8); }
            public State decodeSession(byte[] bytes) {
                String owner = new String(bytes, StandardCharsets.UTF_8).equals("beta") ? "b" : "a";
                StringBuilder id = new StringBuilder();
                for (int i = 0; i < 32; i++) id.append(owner);
                return new State("session", id.toString(), "ccccccccccccccccccccccccccccccccccccccccccc");
            }
        };
        BackendEndpoint endpoint = new BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true);
        ApiTransport fake = (r, c) -> new ApiTransport.Response(200,
                Collections.singletonMap("Set-Cookie", Collections.singletonList("docintel_session=synthetic; Path=/api/v1")), r.consumeBody());
        SessionClient client = new SessionClient(endpoint, fake, codec);
        try { client.lease(); throw new AssertionError("Anonymous lease accepted"); }
        catch (SessionClient.StatusException expected) { assert expected.status == 401; }
        client.login("alpha", "synthetic-password".toCharArray(), new CallCancellation());
        SessionClient.Lease old = client.lease();
        assert old.headers().containsKey("Cookie") && old.headers().containsKey("X-CSRF-Token");
        assert !old.toString().contains("synthetic");
        client.verify(old, 200);
        client.login("beta", "synthetic-password".toCharArray(), new CallCancellation());
        SessionClient.Lease newer = client.lease();
        try { client.verify(old, 401); throw new AssertionError("Old owner lease accepted"); }
        catch (SessionClient.StaleSessionException expected) { assert newer.ownerId.equals(client.ownerId()); }
        try { client.verify(newer, 401); throw new AssertionError("Current unauthorized response ignored"); }
        catch (SessionClient.StatusException expected) { assert client.ownerId() == null; }
        SessionClient first = new SessionClient(endpoint, fake, codec);
        SessionClient second = new SessionClient(endpoint, fake, codec);
        first.login("alpha", "synthetic-password".toCharArray(), new CallCancellation());
        second.login("alpha", "synthetic-password".toCharArray(), new CallCancellation());
        try { second.verify(first.lease(), 401); throw new AssertionError("Foreign client lease accepted"); }
        catch (SessionClient.StaleSessionException expected) { assert second.ownerId() != null; }
        first.verifyDestination(first.lease(), endpoint.api("/api/v1/documents"));
        try { first.verifyDestination(first.lease(), java.net.URI.create("http://127.0.0.1:9000/api/v1/documents")); throw new AssertionError("Foreign backend accepted"); }
        catch (java.io.IOException expected) { assert first.ownerId() != null; }
        SessionClient.Lease departing = first.lease();
        SessionClient.Logout pending = first.prepareLogout();
        try {
            assert first.ownerId() == null;
            try { first.verify(departing, 200); throw new AssertionError("Logout intent kept old product authorization"); }
            catch (SessionClient.StaleSessionException expected) { }
            try { first.lease(); throw new AssertionError("New product lease accepted after logout intent"); }
            catch (SessionClient.StatusException expected) { assert expected.status == 401; }
            try { first.verifyDestination(departing, endpoint.api("/api/v1/documents")); throw new AssertionError("Old lease can still start an upload"); }
            catch (SessionClient.StaleSessionException expected) { }
            first.login("beta", "synthetic-password".toCharArray(), new CallCancellation());
        } finally { pending.close(); }
        first.verify(first.lease(), 200);
        try { first.verify(departing, 401); throw new AssertionError("Old 401 accepted after logout/new login"); }
        catch (SessionClient.StaleSessionException expected) { assert first.ownerId().equals("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"); }
        System.out.println("SessionLeaseTest PASS: owner-bound authorization and stale401 isolation");
    }
}
