package vn.edu.docintel.android.invoice

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.ui.*

/** Controlled canonical detail; validates presentation independently of HTTP tests. */
class InvoiceValidationPanelTest {
    @get:Rule val compose = createComposeRule()
    private fun base() = ReviewJson.snapshot(InstrumentationRegistry.getInstrumentation().context.assets.open("invoice219-detail.json").use { it.readBytes() })
    @Test fun errorsAndWarningsHaveSeparateLabelsAndBothRemainReadable() {
        val base = base()
        val snapshot = base.copy(validation = listOf(ReviewValidation("total_amount", "INVALID_NUMBER", "Synthetic flat error")),
            invoice = base.invoice!!.copy(errors = listOf("Synthetic row error"), warnings = listOf("Synthetic warning")))
        compose.setContent { DocumentIntelligenceTheme { Column { InvoiceValidationPanel(snapshot) } } }
        compose.onNodeWithTag("invoice-errors").assert(hasAnyDescendant(hasText("Synthetic row error")))
        compose.onNodeWithTag("invoice-errors").assert(hasAnyDescendant(hasText("total_amount: INVALID_NUMBER — Synthetic flat error")))
        compose.onNodeWithTag("invoice-warnings").assert(hasAnyDescendant(hasText("Synthetic warning")))
        assertFalse(snapshot.valid)
    }
    @Test fun warningsAreNotPresentedAsBlockingErrors() {
        val base = base()
        val snapshot = base.copy(validation = emptyList(), invoice = base.invoice!!.copy(errors = emptyList(), validationKnown = true,
            warnings = listOf("Synthetic arithmetic warning"), runWarnings = emptyList()))
        compose.setContent { DocumentIntelligenceTheme { Column { InvoiceValidationPanel(snapshot) } } }
        compose.onNodeWithTag("invoice-errors").assertDoesNotExist()
        compose.onNodeWithTag("invoice-warnings").assert(hasAnyDescendant(hasText("Synthetic arithmetic warning")))
        assertTrue(snapshot.valid)
    }
    @Test fun missingValidationIsExplicitAndCannotEnableConfirmation() {
        val base = base()
        val snapshot = base.copy(invoice = base.invoice!!.copy(validationKnown = false))
        compose.setContent { DocumentIntelligenceTheme { Column { InvoiceValidationPanel(snapshot) } } }
        val message = InstrumentationRegistry.getInstrumentation().targetContext.getString(vn.edu.docintel.android.R.string.invoice_revision_validation_unknown)
        compose.onNodeWithText(message).assertIsDisplayed()
        assertFalse(ReviewUiState(snapshot = snapshot, accessVerified = true).canConfirm)
    }
}
