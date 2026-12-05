package org.docintel.client;

import java.io.IOException;

/** Adapter port for the JSON library selected in bootstrap #95; not a second API schema. */
public interface SessionCodec {
    byte[] encodeLogin(String username, char[] password) throws IOException;
    State decodeSession(byte[] json) throws IOException;

    final class State {
        public final String mode;
        public final String userId;
        final String csrfToken;

        public State(String mode, String userId, String csrfToken) {
            if (!("local".equals(mode) || "session".equals(mode))
                    || (userId == null) != (csrfToken == null)
                    || ("local".equals(mode) && userId != null)
                    || (userId != null && (!userId.matches("[0-9a-f]{32}")
                    || !csrfToken.matches("[A-Za-z0-9_-]{43}")))) {
                throw new IllegalArgumentException("Invalid backend session contract");
            }
            this.mode = mode;
            this.userId = userId;
            this.csrfToken = csrfToken;
        }

        @Override public String toString() { return "SessionState[credentials redacted]"; }
    }
}
