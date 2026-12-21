package vn.edu.docintel.android.reprocess

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryOwner
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.upload.GoogleConsentException

@OptIn(ExperimentalCoroutinesApi::class)
class GoogleReprocessTest {
    @After fun reset()=Dispatchers.resetMain()
    private fun google()=reprocessDocument(status="failed").let {
        it.copy(payload=it.payload+mapOf("run" to mapOf("metadata" to mapOf("provider" to "gemini","model" to "controlled"),"error_code" to "GEMINI_QUOTA")))
    }
    private fun port()=object:ReprocessFake() {
        init{latestValue=google()}
        override suspend fun submit(ticket:ReprocessTicket)=super.submit(ticket).also { ticket.requireConsent() }
    }
    @Test fun defaultConfirmAndRefusalNeverPostAndNewTicketNeedsFreshConsent()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model=ReprocessViewModel();val port=port();model.bind(reprocessOwner,google(),port)
        model.prepare();advanceUntilIdle();model.confirm();model.confirmGoogle(false);advanceUntilIdle()
        assertEquals(0,port.posts);assertEquals(ReprocessPhase.CONFIRMING,model.state.phase)
        model.dismissConfirmation();model.confirmGoogle(true);advanceUntilIdle();assertEquals(0,port.posts)
        model.prepare();advanceUntilIdle();model.confirm();advanceUntilIdle();assertEquals(0,port.posts)
        model.clear()
    }
    @Test fun explicitConsentHasExactCasBodyAndDoubleTapSubmitsOnce()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val doc=google();var sent="";val port=object:ReprocessFake() {
            init{latestValue=doc}
            override suspend fun submit(ticket:ReprocessTicket)=reprocessDocument(run="d".repeat(32)).also { posts++;sent=ticket.body().toString(Charsets.UTF_8) }
        }
        val model=ReprocessViewModel();model.bind(reprocessOwner,doc,port);model.prepare();advanceUntilIdle()
        model.confirmGoogle(true);model.confirmGoogle(true);advanceUntilIdle()
        assertEquals(1,port.posts)
        assertEquals("""{"expected_run_id":"${doc.runId}","provider":"gemini","send_to_google":true}""",sent)
        assertEquals(ReprocessPhase.SUCCEEDED,model.state.phase);model.clear()
    }
    @Test fun unknownAckAndConflictRecoverWithGetWithoutNewConsentOrPost()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for(error in listOf(IOException("controlled lost ACK"),vn.edu.docintel.android.review.ReviewHttpException(409))) {
            val port=object:ReprocessFake() {
                init{latestValue=google()}
                override suspend fun submit(ticket:ReprocessTicket):vn.edu.docintel.android.upload.ProductDocument { ticket.requireConsent();posts++;throw error }
            }
            val model=ReprocessViewModel();model.bind(reprocessOwner,google(),port);model.prepare();advanceUntilIdle();model.confirmGoogle(true);advanceUntilIdle()
            val before=port.gets;model.recover();advanceUntilIdle()
            assertEquals(1,port.posts);assertEquals(before+1,port.gets);assertNull(model.state.ticket)
            model.confirmGoogle(true);advanceUntilIdle();assertEquals(1,port.posts);model.clear()
        }
    }
    @Test fun pauseOwnerChangeAndNavigationGuardInvalidateGoogleConfirmation()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model=ReprocessViewModel();val port=port();val doc=google()
        model.bind(reprocessOwner,doc,port);model.prepare();advanceUntilIdle();model.pause();model.confirmGoogle(true);advanceUntilIdle();assertEquals(0,port.posts)
        model.bind(reprocessOwner,doc,port);model.prepare();advanceUntilIdle();model.confirmGoogle(true){false};advanceUntilIdle();assertEquals(0,port.posts)
        model.prepare();advanceUntilIdle();model.bind(LibraryOwner(2,reprocessOwner.backend),doc,port)
        model.confirmGoogle(true);advanceUntilIdle();assertEquals(0,port.posts);model.clear()
    }
    @Test fun unconsentedTicketNeverProbesOrPostsAndRecoveryIgnoresAdmission() = kotlinx.coroutines.runBlocking {
        var sends=0;var gets=0;var probes=0
        val repo=ReprocessRepository({}, {probes++;reprocessReady()}, {_,_->gets++;byteArrayOf()}, {_,_->sends++;byteArrayOf()}, {google()})
        try { repo.submit(ReprocessTicket.fromLatest(google()));fail("Unconsented POST") } catch(_:GoogleConsentException) { }
        assertEquals(0,sends);assertEquals(0,probes)
        repo.latest(ReprocessTarget.fromDocument(google()));assertEquals(1,gets);assertEquals(0,sends);assertEquals(0,probes)
    }
    @Test fun googlePollingTimeoutAndRecoveryNeverReplayPost()=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=object:ReprocessFake() {
            init{latestValue=google()}
            override suspend fun submit(ticket:ReprocessTicket)=super.submit(ticket).also {ticket.requireConsent();latestValue=it}
        }
        val model=ReprocessViewModel(deadlineMillis=30,pollIntervalMillis=10)
        model.bind(reprocessOwner,google(),port);model.prepare();advanceUntilIdle();model.confirmGoogle(true);advanceUntilIdle()
        assertEquals(1,port.posts);assertEquals(ReprocessPhase.RECOVERY_REQUIRED,model.state.phase);assertEquals(ReprocessIssue.TIMEOUT,model.state.issue)
        model.recover();advanceUntilIdle();assertEquals(1,port.posts);assertEquals(ReprocessPhase.COMPARISON,model.state.phase);model.clear()
    }
    @Test fun googleTicketCannotReachHttpWithoutConsentAndAdmissionNeverFallsBackToLocal() {
        val ticket=ReprocessTicket.fromLatest(google());assertTrue(ticket.requiresGoogleConsent)
        assertThrows(GoogleConsentException::class.java){ticket.body()}
        val status=BackendStatus(true,false,"session",geminiModel="controlled",googleMetadataComplete=true,supportedSchemas=setOf("hoa_don@2.0.0"),features=mapOf("extraction" to "implemented","persistence" to "implemented"))
        assertTrue(ReprocessAdmission.ready(status,"hoa_don",RecognitionProvider.GOOGLE))
        assertFalse(ReprocessAdmission.ready(status,"hoa_don"))
        assertFalse(ReprocessAdmission.ready(status.copy(geminiError="GEMINI_AUTH"),"hoa_don",RecognitionProvider.GOOGLE))
        val orphan=google().let{it.copy(payload=it.payload+mapOf("run" to mapOf("error_code" to "GEMINI_TIMEOUT")))}
        assertEquals(RecognitionProvider.GOOGLE,ReprocessTarget.fromDocument(orphan).provider)
    }
}
