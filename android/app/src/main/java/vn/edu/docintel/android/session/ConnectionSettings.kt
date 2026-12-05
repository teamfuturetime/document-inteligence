package vn.edu.docintel.android.session

import org.docintel.client.BackendEndpoint

/** Process-local configuration; validation never weakens the platform network policy. */
data class ConnectionSettings(val baseUrl: String, val loginOrigin: String) {
    fun endpoint(debug: Boolean) = BackendEndpoint(baseUrl.trim(), loginOrigin.trim(), debug)

    companion object {
        fun defaults(debug: Boolean) = if (debug) {
            ConnectionSettings("http://10.0.2.2:8000", "http://localhost:5173")
        } else ConnectionSettings("", "")
    }
}
