package vn.edu.docintel.android.review

import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.SessionJson

/** Real HTTP/auth/SQLite counters; fixture seed is synthetic and performs no OCR. */
class NativeInvoiceExportBoundaryTest {
    private val base get()=InstrumentationRegistry.getArguments().getString("invoiceProofBaseUrl")?:"http://10.0.2.2:18189"
    private val endpoint get()=BackendEndpoint(base,"http://localhost:5173",true)
    private fun client()=SessionClient(endpoint,HttpUrlConnectionTransport(endpoint),SessionJson()).also {
        it.login("alpha","synthetic-passphrase-96".toCharArray(),CallCancellation())
    }
    private fun stats():JSONObject {
        val connection=URL("$base/__invoice219/stats").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout=5000;connection.readTimeout=5000;assertEquals(200,connection.responseCode)
            return connection.inputStream.use{JSONObject(String(it.readBytes(),Charsets.UTF_8))}
        }finally{connection.disconnect()}
    }
    private fun gateway(client:SessionClient,v2:Boolean)=AndroidReviewGateway(endpoint,client,client.lease(),
        ReviewTarget(if(v2)"8".repeat(32) else "a".repeat(32),if(v2)"9".repeat(32) else "1".repeat(32),
            if(v2)"c".repeat(64) else digest(client),"hoa_don"))
    private fun digest(client:SessionClient):String {
        val raw=vn.edu.docintel.android.upload.ProductHttp(endpoint,client).document(client.lease(),"a".repeat(32),CallCancellation())
        return raw.sha256
    }
    @Test fun explicitConfirmedV2ExportVerifiesFullSavedDataAndRecordsExactlyOneReceipt()=runBlocking<Unit> {
        val client=client()
        try {
            val gateway=gateway(client,true);val snapshot=gateway.load();assertTrue(snapshot.confirmed);assertNotNull(snapshot.invoice)
            val before=stats()
            val bytes=gateway.export(snapshot)
            try {
                ReviewJson.export(bytes,snapshot)
                val data=JSONObject(String(bytes,Charsets.UTF_8))
                assertEquals("2.0.0",data.getString("schema_version"))
                assertEquals(snapshot.revision,data.getLong("revision"))
                assertEquals(snapshot.invoice!!.rows.size,data.getJSONObject("data").getJSONArray("items").length())
                assertEquals(22,data.getJSONObject("data").length())
            } finally {bytes.fill(0)}
            val after=stats();assertEquals(before.getInt("export_gets")+1,after.getInt("export_gets"))
            assertEquals(before.getInt("export_events")+1,after.getInt("export_events"))
            assertEquals(before.getInt("detail_gets")+2,after.getInt("detail_gets"))
        }finally{client.logout(CallCancellation())}
    }
    @Test fun refreshedV2AlsoStopsExportWhenLegacyBaseHasSameFlatFieldsAndRevision()=runBlocking<Unit> {
        val client=client()
        try {
            val gateway=gateway(client,true);val current=gateway.load();val legacy=current.copy(invoice=null)
            val before=stats()
            try{gateway.export(legacy);fail("Fresh V2 detail must be refused")}catch(_:IOException){}
            val after=stats();assertEquals(before.getInt("export_gets"),after.getInt("export_gets"))
            assertEquals(before.getInt("export_events"),after.getInt("export_events"))
            assertEquals(before.getInt("detail_gets")+1,after.getInt("detail_gets"))
        }finally{client.logout(CallCancellation())}
    }
    @Test fun confirmedV1StillExportsExactBytesAndRecordsOneEvent()=runBlocking<Unit> {
        val client=client()
        try {
            val gateway=gateway(client,false);val snapshot=gateway.load();assertTrue(snapshot.confirmed);assertNull(snapshot.invoice)
            val before=stats();val bytes=gateway.export(snapshot)
            try{ReviewJson.export(bytes,snapshot)}finally{bytes.fill(0)}
            val after=stats();assertEquals(before.getInt("export_gets")+1,after.getInt("export_gets"))
            assertEquals(before.getInt("export_events")+1,after.getInt("export_events"))
        }finally{client.logout(CallCancellation())}
    }
}
