package org.docintel.client;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class SessionClientRaceTest {
    private static void race(int oldStatus) throws Exception {
        CountDownLatch waiting = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean delay = new AtomicBoolean(true);
        AtomicReference<String> sentCookie = new AtomicReference<>("");
        AtomicReference<Throwable> oldFailure = new AtomicReference<>();
        SessionCodec codec = new SessionCodec() {
            @Override public byte[] encodeLogin(String user, char[] password) { return user.getBytes(StandardCharsets.UTF_8); }
            @Override public State decodeSession(byte[] bytes) {
                String id = new String(bytes, StandardCharsets.UTF_8).equals("beta") ? "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb" : "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
                return new State("session", id, "ccccccccccccccccccccccccccccccccccccccccccc");
            }
        };
        ApiTransport transport = (request, cancellation) -> {
            String user = new String(request.consumeBody(), StandardCharsets.UTF_8);
            sentCookie.set(request.headers.getOrDefault("Cookie", ""));
            if (request.method.equals("GET") && delay.getAndSet(false)) {
                waiting.countDown();
                try {
                    if (!release.await(3, TimeUnit.SECONDS)) throw new AssertionError("Race test did not release");
                } catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new AssertionError(error); }
                return new ApiTransport.Response(oldStatus, Collections.singletonMap("Set-Cookie", Collections.singletonList("docintel_session=OLD; Path=/api/v1")), "alpha".getBytes(StandardCharsets.UTF_8));
            }
            if (user.isEmpty()) user = "beta";
            return new ApiTransport.Response(200, Collections.singletonMap("Set-Cookie", Collections.singletonList("docintel_session=" + user + "; Path=/api/v1")), user.getBytes(StandardCharsets.UTF_8));
        };
        SessionClient client = new SessionClient(new BackendEndpoint("http://127.0.0.1:8000", "http://localhost:5173", true), transport, codec);
        client.login("alpha", "synthetic-password".toCharArray(), new CallCancellation());
        Thread old = new Thread(() -> {
            try { client.refresh(new CallCancellation()); }
            catch (Throwable failure) { oldFailure.set(failure); }
        });
        old.start();
        try {
            assert waiting.await(3, TimeUnit.SECONDS);
            client.login("beta", "synthetic-password".toCharArray(), new CallCancellation());
        } finally { release.countDown(); }
        old.join(3000);
        assert !old.isAlive();
        assert oldFailure.get() instanceof SessionClient.StaleSessionException;
        assert client.ownerId().equals("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
        client.refresh(new CallCancellation());
        assert sentCookie.get().contains("docintel_session=beta");
        assert !sentCookie.get().contains("OLD") && !sentCookie.get().contains("alpha");
    }

    public static void main(String[] args) throws Exception {
        race(200);
        race(401);
        System.out.println("SessionClientRaceTest PASS: late Set-Cookie and old 401 cannot replace new account");
    }
}
