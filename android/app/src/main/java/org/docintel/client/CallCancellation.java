package org.docintel.client;

import java.io.InterruptedIOException;
import java.net.HttpURLConnection;

/** Per-call cancellation; it never retries the request or transfers it to a new session. */
public final class CallCancellation {
    private boolean cancelled;
    private HttpURLConnection active;

    public synchronized void cancel() {
        cancelled = true;
        if (active != null) active.disconnect();
    }

    public synchronized void check() throws InterruptedIOException {
        if (cancelled || Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Request cancelled");
        }
    }

    public synchronized void attach(HttpURLConnection connection) throws InterruptedIOException {
        check();
        active = connection;
    }

    public synchronized void detach(HttpURLConnection connection) {
        if (active == connection) active = null;
    }
}
