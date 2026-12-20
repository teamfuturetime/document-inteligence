package vn.edu.docintel.android.google

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.docintel.client.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceSnapshot
import vn.edu.docintel.android.recognition.RunRecognition
import vn.edu.docintel.android.reprocess.*
import vn.edu.docintel.android.review.ReviewMapping
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.*

/** Real Android TCP/auth/API/SQLite with fixed provider responses; no picker/editor/OCR claim. */
class NativeGoogleProtocolTest {
    private val base get()=InstrumentationRegistry.getArguments().getString("googleProofBaseUrl") ?: "http://10.0.2.2:18187"
    private val endpoint get()=BackendEndpoint(base,"http://localhost:5173",true)
    private fun client(name:String="alpha")=SessionClient(endpoint,HttpUrlConnectionTransport(endpoint),SessionJson()).also {
        it.login(name,"synthetic-passphrase-96".toCharArray(),CallCancellation())
    }
    private fun fixture(sample:String?=null,mode:String="direct"):JSONObject {
        val path=if(sample==null) "/__google227/stats" else "/__google227/config?sample=$sample&mode=$mode"
        val connection=URL(base+path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout=5000;connection.readTimeout=5000
            if(sample!=null){connection.requestMethod="POST";connection.doOutput=true}
            assertEquals(200,connection.responseCode)
            return connection.inputStream.use{JSONObject(String(it.readBytes(),Charsets.UTF_8))}
        } finally {connection.disconnect()}
    }
    private fun waitForResult(http:ProductHttp,operation:UploadOperation,accepted:ProductDocument):ProductDocument {
        var current=accepted
        val deadline=System.nanoTime()+15_000_000_000L
        while(!current.terminal && System.nanoTime()<deadline) {
            Thread.sleep(50)
            current=http.document(operation.lease,accepted.documentId,CallCancellation()).also {operation.verify(it,accepted)}
        }
        assertTrue("Controlled run must reach terminal state",current.terminal)
        return current
    }
    private fun upload(client:SessionClient,sample:String,mode:String="direct"):Pair<UploadOperation,ProductDocument> {
        fixture(sample,mode);val before=fixture()
        val file=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("google227/$sample.png")
        assertTrue("Preload only the approved synthetic sample: $sample",file.isFile)
        val bytes=file.readBytes()
        try {
            val sha=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
            val image=SelectedImage(Uri.parse("content://controlled-preloaded/$sample"),"image/png",null,bytes.size.toLong(),sha)
            val operation=GoogleUploadConsent.confirm(client.lease(),image,"hoa_don","synthetic",true,true).operation()
            val http=ProductHttp(endpoint,client)
            val accepted=http.upload(operation,bytes,CallCancellation())
            assertEquals("queued",accepted.status)
            val value=waitForResult(http,operation,accepted)
            val after=fixture();assertEquals(before.getInt("posts")+1,after.getInt("posts"))
            assertEquals(before.getInt("accepted")+1,after.getInt("accepted"))
            assertFalse(after.getBoolean("google_executed"));assertFalse(after.getBoolean("ocr_executed"))
            return operation to value
        } finally {bytes.fill(0)}
    }

    private fun assertHd10Codes(invoice:InvoiceSnapshot) {
        assertEquals(2,invoice.rows.size)
        invoice.rows.forEachIndexed { index,row ->
            assertEquals("HD10 row ${index+1} must retain product_code 001",
                DocumentValue.Text("001"),row.values["product_code"])
        }
        assertEquals(invoice.rows[0].values["product_code"],invoice.rows[1].values["product_code"])
    }

    @Test fun threeSyntheticPngsKeepDecimalTaxDuplicateRowsAndFreshReprocessCasWithOwnerIsolation() {
        val client=client();val http=ProductHttp(endpoint,client)
        try {
            var previous:ProductDocument?=null
            for(sample in listOf("HD04","HD09","HD10")) {
                val (_,value)=upload(client,sample)
                assertEquals("succeeded",value.status)
                val invoice=checkNotNull(value.invoice)
                when(sample) {
                    "HD04" -> assertEquals(DocumentValue.Text("1.5"),invoice.rows.single().values["quantity"])
                    "HD09" -> {
                        assertEquals(DocumentValue.Text("no"),invoice.header["tax_included"])
                        assertEquals(DocumentValue.Integer(900),invoice.header["tax_amount"])
                        assertEquals(DocumentValue.Integer(1000),invoice.header["discount_amount"])
                    }
                    "HD10" -> {
                        assertEquals(2,invoice.rows.size);assertNotEquals(invoice.rows[0].rowId,invoice.rows[1].rowId)
                        assertHd10Codes(invoice)
                        assertEquals(DocumentValue.Integer(0),invoice.rows[0].values["discount_amount"])
                        assertEquals(DocumentValue.Integer(1000),invoice.rows[1].values["discount_amount"])
                    }
                }
                assertFalse(ReviewUiState(snapshot=ReviewMapping.fromProduct(value),accessVerified=true).canConfirm)
                assertEquals("gemini-controlled227",RunRecognition.fromDocument(value).model)
                previous=value
            }
            val latest=checkNotNull(previous);val ticket=ReprocessTicket.fromLatest(latest);val before=fixture()
            assertThrows(GoogleConsentException::class.java){ticket.body()}
            assertEquals(before.getInt("posts"),fixture().getInt("posts"))
            val raw=ReprocessHttp(endpoint,client,client.lease()).submit(ticket.consentingToGoogle(),CallCancellation())
            val accepted=try{ProductJson.decode(raw)}finally{raw.fill(0)}
            assertNotEquals(latest.runId,accepted.runId)
            var current=accepted
            val deadline=System.nanoTime()+15_000_000_000L
            while(!current.terminal && System.nanoTime()<deadline){Thread.sleep(50);current=http.document(client.lease(),latest.documentId,CallCancellation())}
            assertEquals("succeeded",current.status);assertEquals(accepted.runId,current.runId)
            assertHd10Codes(checkNotNull(current.invoice))
            assertEquals(before.getInt("posts")+1,fixture().getInt("posts"))
            val foreign=client("beta")
            try {
                val failure=assertThrows(ProductStatusException::class.java){ProductHttp(endpoint,foreign).document(foreign.lease(),latest.documentId,CallCancellation())}
                assertEquals(404,failure.status)
            } finally {foreign.logout(CallCancellation())}
        } finally {client.logout(CallCancellation())}
    }

    @Test fun hd10OracleRejectsMissingAndEquallyWrongCodesThroughTheRealProtocol() {
        val client=client()
        try {
            for((mode,mutated) in listOf("missing-codes" to DocumentValue.Missing,"wrong-codes" to DocumentValue.Text("999"))) {
                val (_,value)=upload(client,"HD10",mode)
                assertEquals("succeeded",value.status)
                val invoice=checkNotNull(value.invoice)
                assertEquals(2,invoice.rows.size);assertNotEquals(invoice.rows[0].rowId,invoice.rows[1].rowId)
                assertEquals(listOf(mutated,mutated),invoice.rows.map{it.values["product_code"]})
                assertEquals(DocumentValue.Integer(0),invoice.rows[0].values["discount_amount"])
                assertEquals(DocumentValue.Integer(1000),invoice.rows[1].values["discount_amount"])
                // The old equality-only oracle accepts both of these corrupted responses.
                assertEquals(invoice.rows[0].values["product_code"],invoice.rows[1].values["product_code"])
                val failure=assertThrows(AssertionError::class.java){assertHd10Codes(invoice)}
                assertTrue(failure.message.orEmpty().contains("product_code 001"))
            }
        } finally {client.logout(CallCancellation())}
    }

    @Test fun controlledFallbackBothFailedAndBlockedPreserveActualMetadataWithoutCloudCalls() {
        val client=client()
        try {
            for(mode in listOf("fallback","both-fail","blocked")) {
                val (_,value)=upload(client,"HD04",mode)
                val actual=RunRecognition.fromDocument(value)
                if(mode=="fallback") {
                    assertEquals("succeeded",value.status);assertTrue(actual.fallbackSucceeded)
                    assertEquals("gemma-4-31b-it",actual.model);assertEquals("GEMINI_QUOTA",actual.primaryError)
                } else {
                    assertEquals("failed",value.status);assertFalse(actual.fallbackSucceeded)
                    assertEquals(if(mode=="both-fail")"GEMINI_TIMEOUT" else "GEMINI_BLOCKED",actual.errorCode)
                    if(mode=="both-fail")assertEquals("gemini-controlled227",actual.primaryModel)
                }
            }
        } finally {client.logout(CallCancellation())}
    }
}
