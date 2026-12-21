package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class InvoiceConfirmAcknowledgementTest {
    private val base=invoiceRevisionFixture(12)
    private val ack=base.copy(status="confirmed")
    @Test fun confirmationPreservesTheSavedBusinessSnapshotAndRevision() {
        InvoiceReviewAcknowledgement.confirmed(base,ack)
        InvoiceReviewAcknowledgement.confirmed(base,ack.copy(invoice=ack.invoice!!.copy(warnings=listOf("Advisory"))))
    }
    @Test fun changedDataAndInvalidConfirmedReceiptsRequireRecovery() {
        val invoice=ack.invoice!!
        val invalid=listOf(ack.copy(revision=13),ack.copy(status="draft"),ack.copy(historical=true),
            ack.copy(target=ack.target.copy(runId="f".repeat(32))),
            ack.copy(effective=ack.effective+("seller_name" to DocumentValue.Text("Unexpected"))),
            ack.copy(invoice=invoice.copy(rows=emptyList())),ack.copy(invoice=invoice.copy(edits=invoice.edits!!.copy(rows=emptyList()))),
            ack.copy(invoice=invoice.copy(errors=listOf("Invalid"))),ack.copy(invoice=invoice.copy(validationKnown=false)))
        for(value in invalid)assertThrows(IOException::class.java){InvoiceReviewAcknowledgement.confirmed(base,value)}
    }
}
