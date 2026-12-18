package vn.edu.docintel.android.review

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.ReviewPanel
import vn.edu.docintel.android.upload.DocumentValue

/** Native Compose with a controlled gateway. HTTP and OCR are covered separately. */
class ReviewProgressNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val ids = listOf("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
    private val model = ReviewViewModel()
    private val target = ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don")

    private class Gateway(private var snapshot: ReviewSnapshot) : ReviewGateway {
        var writes = 0
        var loadGate: CompletableDeferred<Unit>? = null
        override fun verify() = Unit
        override suspend fun load(): ReviewSnapshot {
            loadGate?.await()
            return snapshot
        }
        override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot {
            writes++
            snapshot = base.copy(revision = base.revision + 1, decisions = base.decisions + changed)
            return snapshot
        }
        override suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot = error("Unexpected confirm")
        override suspend fun export(base: ReviewSnapshot): ByteArray = error("Unexpected export")
    }

    private fun gateway(
        reviewed: Boolean = false,
        invalid: Boolean = false,
        current: ReviewTarget = target,
        status: String = "draft",
    ): Gateway {
        val issues = if (invalid) listOf(
            ReviewValidation(ids.last(), "required", "required"),
            ReviewValidation(ids.last(), "format", "format"),
        ) else emptyList()
        val values = if (reviewed) ids.associateWith { ReviewDecision(true, DocumentValue.Missing) } else emptyMap()
        return Gateway(ReviewSnapshot(
            current, 1, status, ids.map { ReviewDefinition(it, it, "text", true) },
            emptyMap(), values, emptyMap(), issues,
        ))
    }

    private fun show(port: Gateway) {
        compose.runOnUiThread { model.bind("owner-a", target, port) }
        compose.setContent {
            DocumentIntelligenceTheme {
                Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                    ReviewPanel(model) {}
                }
            }
        }
        compose.waitUntil { model.state.snapshot != null }
    }

    @Test fun progressSemanticsAndUniqueErrorsDoNotOverrideConfirmOrExport() {
        show(gateway(reviewed = true, invalid = true))
        compose.onNodeWithContentDescription("Tiến độ đối chiếu").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(1f, 0f..1f)))
        compose.onNodeWithTag("review-progress-errors").assertTextEquals("Số trường có lỗi: 1")
        compose.onNodeWithTag("review-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("review-export").assertIsNotEnabled()
        compose.onNodeWithTag("review-check-first").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-currency").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("review-check-currency").assertIsNotEnabled()
    }

    @Test fun navigationMovesFocusWithoutChangingDecisionsAndDisablesBoundaryActions() {
        val port = gateway()
        show(port)
        compose.onNodeWithTag("review-previous-invoice_number").assertIsNotEnabled()
        compose.onNodeWithTag("review-next-currency").assertIsNotEnabled()
        compose.onNodeWithTag("review-check-first").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_number").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("review-next-invoice_number").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_date").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("review-previous-invoice_date").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_number").assertIsFocused()
        compose.runOnIdle {
            assertEquals(0, port.writes)
            assertTrue(model.state.draft.isEmpty())
            assertEquals(1L, model.state.snapshot!!.revision)
        }
    }

    @Test fun editsChangeProgressAndRebindingClearsFocusAndDraft() {
        val port = gateway()
        show(port)
        compose.onNodeWithTag("review-check-first").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_number").performTextReplacement("0")
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 1/5 trường")
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil { model.state.snapshot?.revision == 2L }
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 1/5 trường")
        compose.onNodeWithTag("review-edit-invoice_date").performScrollTo().performClick().performTextReplacement("draft")
        val secondTarget = target.copy(runId = "d".repeat(32))
        val second = gateway(reviewed = true, current = secondTarget)
        compose.runOnIdle { model.bind("owner-b", secondTarget, second) }
        compose.waitUntil { model.state.snapshot?.target == secondTarget }
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 5/5 trường")
        compose.onNodeWithTag("review-check-first").assertIsNotEnabled()
        compose.onNodeWithTag("review-edit-invoice_date").assertIsNotFocused()
        compose.runOnIdle {
            assertEquals(1, port.writes)
            assertEquals(0, second.writes)
            assertTrue(model.state.draft.isEmpty())
        }
    }

    @Test fun navigationAnnouncementsIdentifyTheirDestination() {
        show(gateway())
        compose.onNodeWithTag("review-check-first")
            .assertContentDescriptionEquals("Tới trường cần kiểm tra: invoice_number")
        compose.onNodeWithTag("review-next-invoice_number")
            .assertContentDescriptionEquals("Trường tiếp: invoice_date")
        compose.onNodeWithTag("review-previous-invoice_date")
            .assertContentDescriptionEquals("Trường trước: invoice_number")
    }

    @Test fun fieldHeadingSeparatesReviewedFromValidationErrors() {
        show(gateway(reviewed = true, invalid = true))
        compose.onNodeWithTag("review-field-heading-seller_name").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đã đối chiếu"),
        )
        compose.onNodeWithTag("review-field-heading-currency").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đã đối chiếu, có lỗi"),
        )
    }

    @Test fun errorDetailsStayBesideTheirFieldWhileSummaryCountsOnce() {
        show(gateway(reviewed = true, invalid = true))
        compose.onAllNodesWithTag("review-field-error-currency").assertCountEquals(2)
        compose.onNodeWithText("required (required)").assertExists()
        compose.onNodeWithText("format (format)").assertExists()
        compose.onAllNodesWithTag("review-field-error-invoice_date").assertCountEquals(0)
        compose.onNodeWithTag("review-progress-errors").assertTextEquals("Số trường có lỗi: 1")
    }

    @Test fun pendingReadKeepsNavigationUsableAtTheFieldHeading() {
        val port = gateway()
        show(port)
        val gate = CompletableDeferred<Unit>()
        compose.runOnIdle { port.loadGate = gate }
        try {
            compose.onNodeWithTag("review-reload").performScrollTo().performClick()
            compose.onNodeWithTag("review-edit-invoice_number").assertIsNotEnabled()
            compose.onNodeWithTag("review-check-first").performScrollTo().performClick()
            compose.onNodeWithTag("review-field-heading-invoice_number").assertIsFocused().assertIsDisplayed()
            compose.runOnIdle {
                assertEquals(0, port.writes)
                assertTrue(model.state.draft.isEmpty())
            }
        } finally {
            gate.complete(Unit)
        }
        compose.waitUntil { !model.state.busy }
    }

    @Test fun explicitNullChangesProgressOnlyAfterConfirmingTheDeleteDialog() {
        val port = gateway()
        show(port)
        compose.onNodeWithTag("review-null-invoice_number").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(model.state.draft.isEmpty()) }
        compose.onNodeWithTag("review-dialog-accept").performClick()
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 1/5 trường")
        compose.runOnIdle {
            assertEquals(ReviewDecision(true, DocumentValue.Missing), model.state.draft[ids.first()])
            assertEquals(0, port.writes)
        }
    }

    @Test fun savedEmptyTextStillCountsAfterReadOnlyReload() {
        val port = gateway()
        show(port)
        val currency = compose.onNodeWithTag("review-edit-currency").performScrollTo()
        currency.performTextReplacement("VND")
        currency.performTextReplacement("")
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil { model.state.snapshot?.revision == 2L && !model.state.busy }
        compose.onNodeWithTag("review-reload").performScrollTo().performClick()
        compose.waitUntil { !model.state.busy }
        compose.onNodeWithTag("review-progress-count").assertTextEquals("Đã đối chiếu 1/5 trường")
        compose.runOnIdle {
            assertEquals(ReviewDecision(true, DocumentValue.Text("")), model.state.snapshot!!.decisions["currency"])
            assertTrue(model.state.draft.isEmpty())
            assertEquals(1, port.writes)
        }
    }

    @Test fun discardingRestoreRecoversPersistedProgressWithoutWriting() {
        val port = gateway(reviewed = true)
        show(port)
        compose.onAllNodesWithText("Khôi phục giá trị máy")[0].performScrollTo().performClick()
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 4/5 trường")
        compose.onNodeWithTag("review-discard").performScrollTo().performClick()
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 5/5 trường")
        compose.onNodeWithTag("review-check-first").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(0, port.writes)
            assertTrue(model.state.draft.isEmpty())
        }
    }

    @Test fun quickJumpWrapsFromLastFieldToFirstUncheckedField() {
        val port = gateway()
        show(port)
        compose.onNodeWithTag("review-check-currency").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_number").assertIsFocused().assertIsDisplayed()
        compose.onNodeWithTag("review-check-invoice_number").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_date").assertIsFocused()
        compose.runOnIdle { assertEquals(0, port.writes) }
    }

    @Test fun progressStopsBeingVisibleWhileReviewAccessIsPaused() {
        val port = gateway()
        show(port)
        compose.onNodeWithTag("review-check-first").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_number").performTextReplacement("held in memory")
        compose.runOnIdle { model.pause() }
        compose.onNodeWithTag("review-progress-count").assertDoesNotExist()
        compose.onNodeWithTag("review-edit-invoice_number").assertDoesNotExist()
        compose.runOnIdle { model.bind("owner-a", target, port) }
        compose.waitUntil { model.state.accessVerified && !model.state.busy }
        compose.onNodeWithTag("review-progress-count").performScrollTo().assertTextEquals("Đã đối chiếu 1/5 trường")
        compose.onNodeWithTag("review-edit-invoice_number").assertIsNotFocused()
        compose.runOnIdle { assertEquals(0, port.writes) }
    }

    @Test fun navigatingAConfirmedReviewKeepsExportAvailable() {
        val port = gateway(reviewed = true, status = "confirmed")
        show(port)
        compose.onNodeWithTag("review-export").assertIsEnabled()
        compose.onNodeWithTag("review-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("review-next-invoice_number").performScrollTo().performClick()
        compose.onNodeWithTag("review-edit-invoice_date").assertIsFocused()
        compose.onNodeWithTag("review-export").assertIsEnabled()
        compose.runOnIdle {
            assertEquals("confirmed", model.state.snapshot!!.status)
            assertEquals(1L, model.state.snapshot!!.revision)
            assertEquals(0, port.writes)
        }
    }
}
