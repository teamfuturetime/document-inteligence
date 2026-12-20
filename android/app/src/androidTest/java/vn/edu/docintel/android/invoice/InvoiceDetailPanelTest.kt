package vn.edu.docintel.android.invoice

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewJson
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.InvoiceDetailPanel

class InvoiceDetailPanelTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun snapshot() = instrumentation.context.assets.open("invoice219-detail.json").use {
        ReviewJson.snapshot(it.readBytes())
    }

    @Test fun canonicalTableExposesDecimalQuantityAndStableCellSelection() {
        val snapshot = snapshot()
        val row = checkNotNull(snapshot.invoice).rows.first()
        val address = InvoiceAddress("quantity", row.rowId).evidenceKey
        var selection: String? = null
        val requested = mutableStateOf<String?>(null)
        compose.setContent { DocumentIntelligenceTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                InvoiceDetailPanel(snapshot, null, requested.value, { requested.value = null }, { selection = it })
            }
        } }
        val cell = compose.onNodeWithTag(address)
        compose.runOnIdle { requested.value = address }
        cell.assertIsDisplayed().performClick()
        val effective = instrumentation.targetContext.getString(R.string.invoice_v2_effective,"1.5")
        cell.assert(hasText(effective))
        compose.runOnIdle { assertEquals(address, selection) }
        compose.onNodeWithTag("review-confirm").assertDoesNotExist()
        compose.onNodeWithTag("review-export").assertDoesNotExist()
    }
}
