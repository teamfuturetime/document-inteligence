package vn.edu.docintel.android

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.ConnectionSettings

class ConnectionSettingsTest {
    @Test fun releaseHasNoImplicitBackendOrInsecureFallback() {
        assertThrows(IllegalArgumentException::class.java) { ConnectionSettings.defaults(false).endpoint(false) }
        assertThrows(IllegalArgumentException::class.java) { ConnectionSettings.defaults(true).endpoint(false) }
        ConnectionSettings("https://api.example", "https://web.example").endpoint(false)
    }

    @Test fun debugDefaultKeepsBackendAliasSeparateFromLoginOrigin() {
        val endpoint = ConnectionSettings.defaults(true).endpoint(true)
        assertEquals("http://localhost:5173", endpoint.loginOrigin())
        assertEquals("10.0.2.2", endpoint.api("/api/v1/health").host)
    }
}
