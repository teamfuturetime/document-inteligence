package vn.edu.docintel.android.review

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.ReviewPanel
import vn.edu.docintel.android.upload.DocumentValue

/** Controlled gateway UI tests, not native backend evidence. */
class ReviewPanelTest {
    @get:Rule val compose = createComposeRule()
    private val target = ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don")
    private val port = object : ReviewGateway {
        var writes = 0
        var current = ReviewSnapshot(target, 1, "draft", listOf(ReviewDefinition("total_amount", "Tổng", "integer", true)),
            mapOf("total_amount" to DocumentValue.Integer(150000)), emptyMap(), mapOf("total_amount" to DocumentValue.Integer(150000)), emptyList())
        override fun verify() = Unit
        override suspend fun load() = current
        override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot {
            writes++
            if (base.revision != current.revision) throw ReviewHttpException(409)
            current = current.copy(revision = current.revision + 1, decisions = current.decisions + changed,
                effective = current.effective + changed.mapValues { it.value.value }); return current
        }
        override suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot { current = current.copy(status = "confirmed"); return current }
        override suspend fun export(base: ReviewSnapshot) = byteArrayOf()
    }
    private lateinit var model: ReviewViewModel
    private fun show() {
        compose.runOnUiThread { model = ReviewViewModel(); model.bind("A", target, port) }
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) { ReviewPanel(model) {} } } }
        compose.waitUntil { model.state.snapshot != null }
    }
    @Test fun editZeroAndExplicitNullAreVisibleAndNeverSavedAutomatically() {
        show()
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("0")
        compose.onNodeWithText("Ý định sửa cục bộ: 0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("review-confirm").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil { model.state.snapshot?.revision == 2L }
        assertEquals(DocumentValue.Integer(0), model.state.snapshot!!.effective["total_amount"])
        compose.onNodeWithTag("review-null-total_amount").performScrollTo().performClick()
        compose.onNodeWithTag("review-dialog-accept").performClick()
        compose.onNodeWithText("Ý định sửa cục bộ: null").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Máy dự đoán: 150000").performScrollTo().assertIsDisplayed()
        assertEquals(1, port.writes)
    }
    @Test fun conflictComparisonKeepsDraftButRequiresAnotherExplicitSave() {
        show()
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo().performTextReplacement("12")
        compose.runOnUiThread { port.current = port.current.copy(revision = 2, effective = mapOf("total_amount" to DocumentValue.Integer(90))) }
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil { model.state.comparison != null }
        compose.onNodeWithTag("review-save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("review-keep-local").performScrollTo().performClick()
        assertEquals(1, port.writes)
        compose.onNodeWithTag("review-edit-total_amount").performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("12")))
        compose.onNodeWithTag("review-save").performScrollTo().performClick()
        compose.waitUntil { port.writes == 2 && !model.state.busy }
        assertEquals(3L, model.state.snapshot!!.revision)
    }
    @Test fun confirmRequiresDialogAndServerAcknowledgementBeforeExport() {
        show()
        compose.onNodeWithTag("review-export").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("review-confirm").performScrollTo().performClick()
        assertFalse(model.state.snapshot!!.confirmed)
        compose.onNodeWithTag("review-dialog-accept").performClick()
        compose.waitUntil { model.state.snapshot?.confirmed == true }
        compose.onNodeWithTag("review-export").performScrollTo().assertIsEnabled()
        assertEquals(0, port.writes)
    }
}
