package vn.edu.docintel.android.reprocess

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.docintel.client.CallCancellation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.Timeout
import vn.edu.docintel.android.MainActivity

/** Independent authenticated clients use real server CAS; completion remains controlled/no OCR. */
class NativeReprocessConflictTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = RuleChain.outerRule(Timeout.seconds(90)).around(compose)
    @Test fun anotherClientWinningTheRunCasMakesTheAppReadAndAdoptWithoutResubmitting() {
        val app = ReprocessUiHarness(compose); val other = reprocessClient()
        app.login()
        try {
            app.prepare()
            reprocessLogin(other)
            val otherGateway = androidReprocessGateway(reprocessEndpoint, other)
            val expected = ReprocessTarget.fromDocument(readReprocessDocument(other, app.documentId))
            val ticket = runBlocking { ReprocessTicket.fromLatest(otherGateway.prepare(expected)) }
            assertEquals(app.oldRun, ticket.target.runId)
            val before = reprocessFixture()
            val accepted = runBlocking { otherGateway.submit(ticket) }
            assertNotEquals(app.oldRun, accepted.runId)
            app.confirm()
            compose.waitUntil(20_000) { app.state().phase == ReprocessPhase.COMPARISON }
            assertEquals(ReprocessIssue.CONFLICT, app.state().issue)
            assertEquals(accepted.runId, app.state().comparison!!.runId); assertNull(app.state().result)
            val conflict = reprocessFixture()
            assertEquals(before.getInt("posts") + 2, conflict.getInt("posts"))
            assertEquals(before.getInt("runs") + 1, conflict.getInt("runs"))
            compose.onNodeWithTag("reprocess-prepare").assertDoesNotExist()
            compose.onNodeWithTag("reprocess-adopt").performScrollTo().performClick()
            app.done()
            assertEquals(accepted.runId, app.state().result!!.runId)
            val after = reprocessFixture()
            assertEquals(conflict.getInt("posts"), after.getInt("posts"))
            assertEquals(conflict.getInt("runs"), after.getInt("runs"))
        } finally { other.logout(CallCancellation()); app.cleanup() }
    }
}
