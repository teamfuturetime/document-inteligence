package vn.edu.docintel.android.review

internal data class ReviewFieldProgress(val id: String, val reviewed: Boolean, val hasError: Boolean)

internal class ReviewProgress(val fields: List<ReviewFieldProgress>) {
    val total = fields.size
    val reviewed = fields.count { it.reviewed }
    val fieldsWithErrors = fields.count { it.hasError }

    fun nextToCheck(after: String? = null): String? {
        val current = fields.indexOfFirst { it.id == after }
        val following = fields.drop(current + 1)
        val earlier = fields.take(current.coerceAtLeast(0))
        return (following + earlier).firstOrNull { !it.reviewed || it.hasError }?.id
    }
}

internal fun ReviewUiState.progressFor(snapshot: ReviewSnapshot): ReviewProgress {
    val errorIds = snapshot.validation.mapTo(mutableSetOf()) { it.fieldId }
    return ReviewProgress(snapshot.definitions.map { definition ->
        val id = definition.id
        val decision = draft[id] ?: snapshot.decisions[id]
        ReviewFieldProgress(id, decision?.isReviewed == true, id in errorIds)
    })
}
