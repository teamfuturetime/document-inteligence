package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.review.ReviewSnapshot

/** Server validation describes the persisted snapshot, never a locally guessed result. */
@Composable
internal fun InvoiceValidationPanel(snapshot: ReviewSnapshot) {
    val invoice = snapshot.invoice ?: return
    val errors = snapshot.validation.map { "${it.fieldId}: ${it.code} — ${it.message}" } + invoice.errors
    if (!invoice.validationKnown) Text(stringResource(R.string.invoice_revision_validation_unknown), color = MaterialTheme.colorScheme.error)
    if (errors.isNotEmpty()) ValidationMessages("invoice-errors", stringResource(R.string.invoice_revision_errors), errors, true)
    val warnings = (invoice.warnings + invoice.runWarnings).distinct()
    if (warnings.isNotEmpty()) ValidationMessages("invoice-warnings", stringResource(R.string.invoice_revision_warnings), warnings, false)
}

@Composable
private fun ValidationMessages(tag: String, title: String, messages: List<String>, error: Boolean) {
    Column(Modifier.testTag(tag)) {
        Text(title, Modifier.semantics { heading() }, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 160.dp)) {
            items(messages.size) { index -> Text(messages[index], color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
        }
    }
}
