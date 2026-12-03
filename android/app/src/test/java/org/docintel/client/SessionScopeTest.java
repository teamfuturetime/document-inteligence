package org.docintel.client;

public final class SessionScopeTest {
    public static void main(String[] args) {
        SessionScope scope = new SessionScope();
        String alpha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String beta = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        String token = "ccccccccccccccccccccccccccccccccccccccccccc";
        long first = scope.beginTransition();
        assert scope.install(first, alpha, token);
        assert scope.isAuthenticated();
        long second = scope.beginTransition();
        assert scope.ownerId() == null && scope.csrfToken() == null;
        assert scope.install(second, beta, token);
        assert !scope.install(first, alpha, token) : "Late login must be discarded";
        assert !scope.invalidate(first) : "Old 401 must not log out the new user";
        assert scope.ownerId().equals(beta);
        assert scope.invalidate(second);
        assert !scope.isAuthenticated() && !scope.isCurrent(second);
        long third = scope.generation();
        try { scope.install(third, "local", token); throw new AssertionError("Untrusted owner accepted"); }
        catch (IllegalArgumentException expected) { /* backend UUID is mandatory */ }
        try { scope.install(third, alpha, "bad"); throw new AssertionError("Invalid CSRF accepted"); }
        catch (IllegalArgumentException expected) { /* malformed server state stays anonymous */ }
        assert !scope.isAuthenticated();
        assert !scope.toString().contains(token) && !scope.toString().contains(alpha);
        System.out.println("SessionScopeTest PASS: account-switch, late ACK/401, contract and redaction");
    }
}
