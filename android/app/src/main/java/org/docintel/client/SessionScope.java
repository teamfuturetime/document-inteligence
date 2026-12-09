package org.docintel.client;

/** Generation tokens prevent an old request from repopulating another account's state. */
public final class SessionScope {
    private long generation;
    private String owner;
    private String csrf;

    public synchronized long beginTransition() {
        if (generation == Long.MAX_VALUE) throw new IllegalStateException("Session generation exhausted");
        generation++;
        owner = null;
        csrf = null;
        return generation;
    }

    public synchronized boolean install(long ticket, String userId, String csrfToken) {
        if (ticket != generation) return false;
        if (userId == null || !userId.matches("[0-9a-f]{32}")
                || csrfToken == null || !csrfToken.matches("[A-Za-z0-9_-]{43}")) {
            throw new IllegalArgumentException("Invalid session identity contract");
        }
        owner = userId;
        csrf = csrfToken;
        return true;
    }

    public synchronized boolean invalidate(long ticket) {
        if (ticket != generation) return false;
        beginTransition();
        return true;
    }

    public synchronized boolean isCurrent(long ticket) { return ticket == generation; }
    public synchronized long generation() { return generation; }
    public synchronized String ownerId() { return owner; }
    synchronized String csrfToken() { return csrf; }
    public synchronized boolean isAuthenticated() { return owner != null; }

    @Override public String toString() { return "SessionScope[credentials redacted]"; }
}
