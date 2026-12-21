package vn.edu.docintel.android.review

/** Export has its own admission policy; this never opens the legacy v1 write protocol to v2. */
internal object ExportSnapshot {
    fun eligible(base: ReviewSnapshot): Boolean = base.confirmed && base.valid && !base.historical &&
        (base.invoice == null || InvoiceReviewRequests.supports(base))

    fun same(base: ReviewSnapshot, fresh: ReviewSnapshot): Boolean = eligible(base) && eligible(fresh) &&
        base.target == fresh.target && base.revision == fresh.revision && base.status == fresh.status &&
        base.effective == fresh.effective && base.dataOrigin == fresh.dataOrigin &&
        (base.invoice == null) == (fresh.invoice == null) && base.invoice?.header == fresh.invoice?.header &&
        base.invoice?.rows == fresh.invoice?.rows

    fun requireSame(base: ReviewSnapshot, fresh: ReviewSnapshot) {
        if (!same(base, fresh)) throw ReviewHttpException(409)
    }
}
