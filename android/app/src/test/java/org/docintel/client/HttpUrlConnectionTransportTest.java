package org.docintel.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class HttpUrlConnectionTransportTest {
    private static final class Fake extends HttpURLConnection {
        boolean disconnected;
        int calls;
        int status = 200;
        byte[] response = new byte[0];
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        Fake() throws Exception { super(new URL("https://backend.example")); }
        @Override public void disconnect() { disconnected = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public void connect() { }
        @Override public int getResponseCode() { calls++; return status; }
        @Override public OutputStream getOutputStream() { return output; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(response); }
        @Override public InputStream getErrorStream() { return new ByteArrayInputStream(response); }
        @Override public String getHeaderField(String name) { return null; }
        @Override public Map<String, List<String>> getHeaderFields() { return Collections.emptyMap(); }
    }

    private static ApiTransport.Request request() {
        return new ApiTransport.Request("POST", "/api/v1/auth/login", Collections.singletonMap("Content-Type", "application/json"), new byte[] {1, 2});
    }

    public static void main(String[] args) throws Exception {
        BackendEndpoint endpoint = new BackendEndpoint("https://backend.example", "https://web.example", false);
        Fake ok = new Fake();
        ApiTransport.Request once = request();
        HttpUrlConnectionTransport transport = new HttpUrlConnectionTransport(endpoint, uri -> ok, 5000);
        assert transport.execute(once, new CallCancellation()).status == 200;
        assert ok.output.size() == 2 && ok.disconnected && ok.calls == 1;
        assert !ok.getInstanceFollowRedirects() && !ok.getUseCaches();
        assert ok.getConnectTimeout() == 5000 && ok.getReadTimeout() == 5000;
        try { transport.execute(once, new CallCancellation()); throw new AssertionError("Write replayed"); }
        catch (IllegalStateException expected) { /* a second operation must be explicit */ }
        Fake redirect = new Fake(); redirect.status = 307;
        try { new HttpUrlConnectionTransport(endpoint, uri -> redirect, 5000).execute(request(), new CallCancellation()); throw new AssertionError("Redirect followed"); }
        catch (IOException expected) { assert redirect.calls == 1 && redirect.disconnected; }
        Fake large = new Fake(); large.response = new byte[65537];
        try { new HttpUrlConnectionTransport(endpoint, uri -> large, 5000).execute(request(), new CallCancellation()); throw new AssertionError("Unbounded body"); }
        catch (IOException expected) { assert large.disconnected; }
        Fake error = new Fake(); error.status = 403;
        assert new HttpUrlConnectionTransport(endpoint, uri -> error, 5000).execute(request(), new CallCancellation()).status == 403;
        CallCancellation cancelled = new CallCancellation(); cancelled.cancel();
        final int[] attempts = {0};
        try { new HttpUrlConnectionTransport(endpoint, uri -> { attempts[0]++; return ok; }, 5000).execute(request(), cancelled); throw new AssertionError("Cancelled request dispatched"); }
        catch (IOException expected) { assert attempts[0] == 0; }
        final int[] failures = {0};
        try { new HttpUrlConnectionTransport(endpoint, uri -> { failures[0]++; throw new IOException("Synthetic transport failure"); }, 5000).execute(request(), new CallCancellation()); throw new AssertionError("Failure hidden"); }
        catch (IOException expected) { assert failures[0] == 1 : "No automatic write retry"; }
        try { new ApiTransport.Request("POST", "/api/v1/auth/login", Collections.singletonMap("Origin", "x\r\nCookie: bad"), new byte[0]); throw new AssertionError("Header injection"); }
        catch (IllegalArgumentException expected) { /* rejects CRLF */ }
        assert !request().toString().contains("application/json");
        ApiTransport.Request discarded = request();
        discarded.discard();
        try { transport.execute(discarded, new CallCancellation()); throw new AssertionError("Discarded write replayed"); }
        catch (IllegalStateException expected) { assert ok.calls == 1; }
        System.out.println("HttpUrlConnectionTransportTest PASS: one-shot/redirect/bounds/cancel/error doubles");
    }
}
