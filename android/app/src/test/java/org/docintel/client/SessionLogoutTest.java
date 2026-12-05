package org.docintel.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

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

    @Test public void prepareClearsImmediatelyAndSendsOnlyCapturedCredentialsOnce() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha");
        try (SessionClient.Logout pending = client.prepareLogout()) {
            assertNull(client.ownerId()); assertEquals(0, transport.logouts);
            assertFalse(pending.toString().contains(CSRF));
            pending.send(new CallCancellation());
            assertEquals(CSRF, transport.last.headers.get("X-CSRF-Token"));
            assertTrue(transport.last.headers.get("Cookie").contains("docintel_session=alpha"));
            assertEquals("http://localhost:5173", transport.last.headers.get("Origin"));
            assertEquals("docintel", transport.last.headers.get("X-Requested-With"));
            try { pending.send(new CallCancellation()); fail("Logout replayed"); } catch (IOException expected) { }
            assertEquals(1, transport.logouts);
        }
        assertNull(client.refresh(new CallCancellation()).userId);
        assertNull(transport.last.headers.get("Cookie"));
    }

    @Test public void closeBeforeSendDoesNotDispatchOrForgetNewLogin() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha"); SessionClient.Logout pending = client.prepareLogout();
        login(client, "beta"); pending.close(); pending.close();
        try { pending.send(new CallCancellation()); fail("Closed logout dispatched"); } catch (IOException expected) { }
        assertEquals(0, transport.logouts); assertEquals(BETA, client.ownerId());
    }

    @Test public void canceledDeliveryCannotRestoreCredentialsOrBeRetried() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha");
        try (SessionClient.Logout pending = client.prepareLogout()) {
            CallCancellation cancellation = new CallCancellation(); cancellation.cancel();
            try { pending.send(cancellation); fail("Canceled logout sent"); } catch (IOException expected) { }
            try { pending.send(new CallCancellation()); fail("Canceled logout replayed"); } catch (IOException expected) { }
        }
        assertNull(client.ownerId()); assertEquals(0, transport.logouts);
        assertNull(client.refresh(new CallCancellation()).userId);
    }

    @Test public void newLoginInvalidatesQueuedOldLogoutBeforeTransport() throws Exception {
        Recording transport = new Recording(); SessionClient client = client(transport);
        login(client, "alpha");
        try (SessionClient.Logout pending = client.prepareLogout()) {
            login(client, "beta");
            try { pending.send(new CallCancellation()); fail("Stale logout dispatched"); }
            catch (SessionClient.StaleSessionException expected) { }
        }
        assertEquals(0, transport.logouts); assertEquals(BETA, client.ownerId());
    }

    private void lateResponse(int status) throws Exception {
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
        try { assertTrue(started.await(5, TimeUnit.SECONDS)); login(client, "beta"); }
        finally { release.countDown(); old.join(5000); pending.close(); }
        assertFalse(old.isAlive()); assertTrue(failure.get() instanceof SessionClient.StaleSessionException);
        assertEquals(BETA, client.ownerId());
        client.refresh(new CallCancellation());
        assertTrue(recording.last.headers.get("Cookie").contains("docintel_session=beta"));
        assertFalse(recording.last.headers.get("Cookie").contains("OLD"));
    }
    @Test public void lateLogoutAckCannotForgetNewLogin() throws Exception { lateResponse(204); }
    @Test public void lateLogoutUnauthorizedCannotForgetNewLogin() throws Exception { lateResponse(401); }
}
