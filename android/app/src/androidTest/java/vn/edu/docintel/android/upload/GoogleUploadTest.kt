package vn.edu.docintel.android.upload

import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.docintel.client.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.*

/** Controlled transport and scheduler, never a Google request or native backend claim. */
@OptIn(ExperimentalCoroutinesApi::class)
class GoogleUploadTest {
    private val endpoint = BackendEndpoint("http://10.0.2.2:8000", "http://localhost:5173", true)
    private fun session() = SessionClient(endpoint, { _, _ ->
        ApiTransport.Response(200,mapOf("Set-Cookie" to listOf("docintel_session=synthetic; Path=/api/v1")),
            """{"mode":"session","user":{"id":"${"a".repeat(32)}","username":"alpha"},"csrf_token":"${"b".repeat(43)}"}""".toByteArray())
    },SessionJson()).also { it.login("alpha","synthetic-passphrase".toCharArray(),CallCancellation()) }
    private fun image() = SelectedImage(Uri.parse("content://controlled/google"),"image/png",null,3,"c".repeat(64))
    private fun consent(client: SessionClient, image: SelectedImage = image()) = GoogleUploadConsent.confirm(client.lease(), image,"hoa_don","synthetic",true,true)
    private val response = """{"document_id":"${"d".repeat(32)}","latest_run_id":"${"e".repeat(32)}","document_type":"hoa_don","data_origin":"synthetic","input_sha256":"${"c".repeat(64)}","status":"queued","is_latest_run":true,"definitions":[],"run":{"run_id":"${"e".repeat(32)}","status":"queued","fields":[],"metadata":{"provider":"gemini"}},"review":null}""".toByteArray()
    private class Connection(private val status: Int, private val bytes: ByteArray, val lostAck: Boolean=false):HttpURLConnection(URL("http://10.0.2.2:8000")) {
        val sent=ByteArrayOutputStream();var closed=false
        override fun connect()=Unit
        override fun usingProxy()=false
        override fun disconnect(){closed=true}
        override fun getResponseCode():Int { if(lostAck)throw IOException("synthetic lost ACK");return status }
        override fun getInputStream()=ByteArrayInputStream(bytes)
        override fun getErrorStream()=ByteArrayInputStream(bytes)
        override fun getOutputStream()=sent
    }
    @After fun restoreMain()=Dispatchers.resetMain()

    @Test fun explicitConsentSendsExactGoogleQueryRawBytesAndSessionHeadersOnce() {
        val client=session();val consent=consent(client);val op=consent.operation();val connection=Connection(202,response);var calls=0
        val http=ProductHttp(endpoint,client,{ uri ->
            calls++;assertEquals("document_type=hoa_don&data_origin=synthetic&filename=document.png&provider=gemini&send_to_google=true",uri.rawQuery);connection
        })
        val value=http.upload(op,byteArrayOf(1,2,3),CallCancellation())
        assertEquals("queued",value.status);assertEquals(1,calls);assertTrue(connection.closed)
        assertArrayEquals(byteArrayOf(1,2,3),connection.sent.toByteArray())
        assertEquals(op.key,connection.getRequestProperty("Idempotency-Key"))
        assertEquals(op.key,consent.operation().key)
        assertNotNull(connection.getRequestProperty("Cookie"));assertNotNull(connection.getRequestProperty("X-CSRF-Token"))
        assertEquals("image/png",connection.getRequestProperty("Content-Type"))
    }

    @Test fun rightsAndGoogleConsentAreDistinctAndCannotTransferToChangedInputLeaseOrKey() {
        val client=session();val image=image();val lease=client.lease()
        for ((rights,send) in listOf(false to false,false to true,true to false)) {
            assertThrows(IllegalArgumentException::class.java) { GoogleUploadConsent.confirm(lease,image,"hoa_don","synthetic",rights,send) }
        }
        assertThrows(IllegalArgumentException::class.java) { GoogleUploadConsent.confirm(lease,image,"don_de_nghi","synthetic",true,true) }
        assertThrows(GoogleConsentException::class.java) { UploadOperation(lease,image,"hoa_don","synthetic",provider=RecognitionProvider.GOOGLE) }
        val consent=GoogleUploadConsent.confirm(lease,image,"hoa_don","synthetic",true,true);val op=consent.operation()
        for ((boundLease,boundImage,key) in listOf(Triple(client.lease(),image,op.key),Triple(lease,image.copy(),op.key),Triple(lease,image,"changed-key"))) {
            assertThrows(GoogleConsentException::class.java) { UploadOperation(boundLease,boundImage,"hoa_don","synthetic",key,RecognitionProvider.GOOGLE,consent) }
        }
        assertThrows(GoogleConsentException::class.java) { UploadOperation(lease,image,"hoa_don","sample",op.key,RecognitionProvider.GOOGLE,consent) }
        assertNotEquals(op.key,UploadOperation(lease,image,"hoa_don","synthetic").key)
    }

    @Test fun revokeStopsNewPostButAuthenticatedGetRecoveryDoesNotNeedSendConsentOrAdmission() {
        val client=session();val consent=consent(client);val op=consent.operation();consent.revoke();var calls=0
        val http=ProductHttp(endpoint,client,{ uri ->calls++;assertNull(uri.query);Connection(200,response)})
        assertThrows(GoogleConsentException::class.java) { http.upload(op,byteArrayOf(1,2,3),CallCancellation()) }
        assertEquals(0,calls)
        assertEquals("queued",http.document(op.lease,"d".repeat(32),CallCancellation()).status)
        assertEquals(1,calls)
        client.forget()
        assertThrows(SessionClient.StaleSessionException::class.java) { http.document(op.lease,"d".repeat(32),CallCancellation()) }
        assertEquals(1,calls)
    }

    @Test fun googleOnlyAdmissionWorksWhileLocalStaysClosedAndRevocationFailsBeforeSend() {
        val client=session();val consent=consent(client);val op=consent.operation()
        val status=BackendStatus(true,false,"session",geminiModel="controlled",googleMetadataComplete=true,supportedSchemas=setOf("hoa_don@2.0.0"))
        checkAdmission(status,op)
        assertThrows(UploadNotReadyException::class.java) { checkAdmission(status,UploadOperation(op.lease,op.image,"hoa_don","synthetic")) }
        consent.revoke();assertThrows(GoogleConsentException::class.java) { checkAdmission(status,op) }
    }

    @Test fun allErrorStatusesAndLostAckHaveOneAttemptWithNoAutomaticReplay() {
        for(status in listOf(401,403,409,413,422,429,503)) {
            val client=session();val op=consent(client).operation();var calls=0;val connection=Connection(status,byteArrayOf())
            val http=ProductHttp(endpoint,client,{calls++;connection})
            assertThrows(IOException::class.java) { http.upload(op,byteArrayOf(1,2,3),CallCancellation()) }
            assertEquals("status $status",1,calls);assertTrue(connection.closed)
        }
        val client=session();var calls=0;val op=consent(client).operation();val http=ProductHttp(endpoint,client,{calls++;Connection(202,response,true)})
        assertThrows(IOException::class.java) { http.upload(op,byteArrayOf(1,2,3),CallCancellation()) };assertEquals(1,calls)
    }

    @Test fun doubleTapAndPausedAcceptedPollingNeverStartAnotherGooglePost() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val client=session();val consent=consent(client);val op=consent.operation();val accepted=ProductJson.decode(response)
        val release=CompletableDeferred<Unit>();var posts=0;var gets=0
        val gateway=object:UploadGateway {
            override suspend fun upload(operation:UploadOperation):ProductDocument { operation.requireConsent();posts++;return accepted }
            override suspend fun poll(operation:UploadOperation,previous:ProductDocument):ProductDocument {
                gets++;if(gets==1)release.await();return accepted.copy(status="succeeded")
            }
        }
        val model=UploadViewModel(pollIntervalMillis=10);model.bind(1,1)
        model.start(op,gateway);model.start(consent.operation(),gateway);runCurrent();advanceTimeBy(10);runCurrent()
        assertEquals(1,posts);assertEquals(1,gets)
        model.cancel();consent.revoke();model.retry();advanceUntilIdle()
        assertEquals(1,posts);assertEquals(2,gets);assertEquals(UploadPhase.SUCCEEDED,model.state.phase)
        model.clear()
    }

    @Test fun pollMustStayOnTheAcceptedDocumentAndRun() {
        val op=consent(session()).operation();val previous=ProductJson.decode(response)
        assertThrows(IOException::class.java) { op.verify(previous.copy(runId="f".repeat(32)),previous) }
        assertThrows(IOException::class.java) { op.verify(previous.copy(documentId="f".repeat(32)),previous) }
        assertThrows(IOException::class.java) { op.verify(previous.copy(sha256="f".repeat(64)),previous) }
    }
}
