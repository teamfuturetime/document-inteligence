package vn.edu.docintel.android.reprocess

import java.net.HttpURLConnection
import java.net.URL
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import vn.edu.docintel.android.documents.LibraryHttp
import vn.edu.docintel.android.documents.libraryProofBase
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.ProductDocument
import vn.edu.docintel.android.upload.ProductJson

/** Explicit test-only admin controls, never a product client or OCR provider. */
internal fun reprocessFixture(operation: String = "stats"): JSONObject {
    val connection = URL("$libraryProofBase/__reprocess/$operation").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000; connection.readTimeout = 5000
        if (operation != "stats") { connection.requestMethod = "POST"; connection.doOutput = true }
        assertEquals(200, connection.responseCode)
        return connection.inputStream.use { JSONObject(String(it.readBytes(), Charsets.UTF_8)) }
    } finally { connection.disconnect() }
}
internal val reprocessEndpoint get() = BackendEndpoint(libraryProofBase, "http://localhost:5173", true)
internal fun reprocessClient() = SessionClient(reprocessEndpoint, HttpUrlConnectionTransport(reprocessEndpoint), SessionJson())
internal fun reprocessLogin(client: SessionClient, name: String = "alpha") = client.login(name, "synthetic-passphrase-96".toCharArray(), CallCancellation())
internal fun readReprocessDocument(client: SessionClient, id: String): ProductDocument {
    val bytes = LibraryHttp(reprocessEndpoint, client, client.lease()).document(id, CallCancellation())
    return try { ProductJson.decode(bytes) } finally { bytes.fill(0) }
}
