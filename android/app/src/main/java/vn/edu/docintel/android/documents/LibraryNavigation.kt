package vn.edu.docintel.android.documents

import vn.edu.docintel.android.review.ReviewUiState

enum class LibraryNavigationBlock { UNSAVED_REVIEW, REVIEW_BUSY, COMPARISON_REQUIRED, EXPORT_PENDING, UPLOAD_BUSY, REPROCESS_PENDING }

/** A row click must not discard local edits, race a write or steal a pending system export. */
fun libraryNavigationBlock(review: ReviewUiState, exportPending: Boolean, uploadBusy: Boolean = false, reprocessPending: Boolean = false): LibraryNavigationBlock? = when {
    exportPending -> LibraryNavigationBlock.EXPORT_PENDING
    review.busy -> LibraryNavigationBlock.REVIEW_BUSY
    review.needsComparison || review.comparison != null -> LibraryNavigationBlock.COMPARISON_REQUIRED
    uploadBusy -> LibraryNavigationBlock.UPLOAD_BUSY
    reprocessPending -> LibraryNavigationBlock.REPROCESS_PENDING
    review.dirty -> LibraryNavigationBlock.UNSAVED_REVIEW
    else -> null
}
