package vn.edu.docintel.android.review

import org.junit.Assert.*
import org.junit.Test

class InvoiceConfirmationRequestTest {
    @Test fun confirmsExactlyTheSavedRunAndRevisionWithoutDraftData() {
        val base=invoiceRevisionFixture(42)
        assertEquals("{\"run_id\":\"${base.target.runId}\",\"expected_revision\":42}",String(InvoiceReviewRequests.revision(base)))
    }
    @Test fun invalidUnknownHistoricalAndConfirmedSnapshotsAreRejected() {
        val base=invoiceRevisionFixture();val invoice=base.invoice!!
        val invalid=listOf(base.copy(historical=true),base.copy(status="confirmed"),
            base.copy(invoice=invoice.copy(errors=listOf("Invalid"))),base.copy(invoice=invoice.copy(validationKnown=false)),
            base.copy(validation=listOf(ReviewValidation("currency","INVALID","Invalid"))),reviewFixture())
        for(value in invalid)assertThrows(IllegalArgumentException::class.java){InvoiceReviewRequests.revision(value)}
    }
    @Test fun warningsAreDisplayedAdvisoriesNotConfirmationErrors() {
        val base=invoiceRevisionFixture();val warned=base.copy(invoice=base.invoice!!.copy(warnings=listOf("Totals differ")))
        assertArrayEquals(InvoiceReviewRequests.revision(base),InvoiceReviewRequests.revision(warned))
    }
}
