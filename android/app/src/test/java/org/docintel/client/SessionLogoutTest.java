package org.docintel.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Portable generation/snapshot invariants; native scheduling/TCP has separate coverage. */
public final class SessionLogoutTest {
    private static final String ALPHA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String BETA = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    private static final String CSRF = "ccccccccccccccccccccccccccccccccccccccccccc";
    private static final SessionCodec CODEC = new SessionCodec() {
        public byte[] encodeLogin(String username, char[] password) { return username.getBytes(StandardCharsets.UTF_8); }
        public State decodeSession(byte[] bytes) {
            String value = new String(bytes, StandardCharsets.UTF_8);
            return new State("session", value.equals("anonymous") ? null : value.equals("alpha") ? ALPHA : BETA,
                    value.equals("anonymous") ? null : CSRF);
        }
    };
    private static ApiTransport.Response response(int status, String user) {
        return new ApiTransport.Response(status,
                Collections.singletonMap("Set-Cookie", Collections.singletonList("docintel_session=" + user + "; Path=/api/v1")),
                user.getBytes(StandardCharsets.UTF_8));
    }
    private static SessionClient client(ApiTransport transport) {
        return new SessionClient(new BackendEndpoint("http://127.0.0.1:8000", "http://localhost:5173", true), transport, CODEC);
    }
    private static void login(SessionClient client, String user) throws IOException {
        client.login(user, "synthetic-passphrase".toCharArray(), new CallCancellation());
    }
    private static class Recording implements ApiTransport {
        int logouts;
        Request last;
        public Response execute(Request request, CallCancellation cancellation) {
            last = request;
            byte[] body = request.consumeBody();
            if (request.path.endsWith("/login")) return response(200, new String(body, StandardCharsets.UTF_8));
            if (request.path.endsWith("/logout")) { logouts++; return response(204, "ignored"); }
            String cookie = request.headers.get("Cookie");
            return response(200, cookie == null ? "anonymous" : cookie.contains("=beta") ? "beta" : "alpha");
        }
    }

    public static void prepareClearsImmediatelyAndSendsOnlyCapturedCredentialsOnce() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha");
        try (SessionClient.Logout pending = client.prepareLogout()) {
            assert client.ownerId() == null; assert transport.logouts == 0;
            assert !pending.toString().contains(CSRF);
            pending.send(new CallCancellation());
            assert CSRF.equals(transport.last.headers.get("X-CSRF-Token"));
            assert transport.last.headers.get("Cookie").contains("docintel_session=alpha");
            assert "http://localhost:5173".equals(transport.last.headers.get("Origin"));
            assert "docintel".equals(transport.last.headers.get("X-Requested-With"));
            try { pending.send(new CallCancellation()); throw new AssertionError("Logout replayed"); } catch (IOException expected) { }
            assert transport.logouts == 1;
        }
        assert client.refresh(new CallCancellation()).userId == null;
        assert transport.last.headers.get("Cookie") == null;
    }

    public static void closeBeforeSendDoesNotDispatchOrForgetNewLogin() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha"); SessionClient.Logout pending = client.prepareLogout();
        login(client, "beta"); pending.close(); pending.close();
        try { pending.send(new CallCancellation()); throw new AssertionError("Closed logout dispatched"); } catch (IOException expected) { }
        assert transport.logouts == 0; assert BETA.equals(client.ownerId());
    }

    public static void canceledDeliveryCannotRestoreCredentialsOrBeRetried() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha");
        try (SessionClient.Logout pending = client.prepareLogout()) {
            CallCancellation cancellation = new CallCancellation(); cancellation.cancel();
            try { pending.send(cancellation); throw new AssertionError("Canceled logout sent"); } catch (IOException expected) { }
            try { pending.send(new CallCancellation()); throw new AssertionError("Canceled logout replayed"); } catch (IOException expected) { }
        }
        assert client.ownerId() == null; assert transport.logouts == 0;
        assert client.refresh(new CallCancellation()).userId == null;
    }

    public static void newLoginInvalidatesQueuedOldLogoutBeforeTransport() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha");
        try (SessionClient.Logout pending = client.prepareLogout()) {
            login(client, "beta");
            try { pending.send(new CallCancellation()); throw new AssertionError("Stale logout dispatched"); }
            catch (SessionClient.StaleSessionException expected) { }
        }
        assert transport.logouts == 0; assert BETA.equals(client.ownerId());
    }

    private static void lateResponse(int status) throws Exception {
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        Recording recording = new Recording();
        SessionClient client = client((request, cancellation) -> {
            if (!request.path.endsWith("/logout")) return recording.execute(request, cancellation);
            request.consumeBody(); started.countDown();
            try { if (!release.await(5, TimeUnit.SECONDS)) throw new IOException("Test gate timed out"); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException(interrupted); }
            return response(status, "OLD");
        });
        login(client, "alpha");
        SessionClient.Logout pending = client.prepareLogout();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread old = new Thread(() -> {
            try { pending.send(new CallCancellation()); } catch (Throwable caught) { failure.set(caught); }
            finally { pending.close(); }
        });
        old.start();
        try { assert started.await(5, TimeUnit.SECONDS); login(client, "beta"); }
        finally { release.countDown(); old.join(5000); pending.close(); }
        assert !old.isAlive(); assert failure.get() instanceof SessionClient.StaleSessionException;
        assert BETA.equals(client.ownerId());
        client.refresh(new CallCancellation());
        assert recording.last.headers.get("Cookie").contains("docintel_session=beta");
        assert !recording.last.headers.get("Cookie").contains("OLD");
    }
    public static void lateLogoutAckCannotForgetNewLogin() throws Exception { lateResponse(204); }
    public static void lateLogoutUnauthorizedCannotForgetNewLogin() throws Exception { lateResponse(401); }

    public static void main(String[] args) throws Exception {
        prepareClearsImmediatelyAndSendsOnlyCapturedCredentialsOnce();
        closeBeforeSendDoesNotDispatchOrForgetNewLogin();
        canceledDeliveryCannotRestoreCredentialsOrBeRetried();
        newLoginInvalidatesQueuedOldLogoutBeforeTransport();
        lateLogoutAckCannotForgetNewLogin();
        lateLogoutUnauthorizedCannotForgetNewLogin();
        System.out.println("SessionLogoutTest PASS: synchronous invalidation, snapshot/cancel/no-replay and late ACK/401 isolation");
    }
}
