package vn.edu.docintel.android.review

internal data class ReviewFieldProgress(val id: String, val label: String, val reviewed: Boolean, val hasError: Boolean) {
    val needsCheck get() = !reviewed || hasError
}

internal class ReviewProgress(val fields: List<ReviewFieldProgress>) {
    val total = fields.size
    val reviewed = fields.count { it.reviewed }
    val fieldsWithErrors = fields.count { it.hasError }

    fun neighbor(index: Int, offset: Int): ReviewFieldProgress? = fields.getOrNull(index + offset)

    fun nextToCheck(after: String? = null): ReviewFieldProgress? {
        val current = fields.indexOfFirst { it.id == after }
        val following = fields.drop(current + 1)
        val earlier = fields.take(current.coerceAtLeast(0))
        return (following + earlier).firstOrNull { it.needsCheck }
    }
}

internal fun ReviewUiState.progressFor(snapshot: ReviewSnapshot): ReviewProgress {
    val errorIds = snapshot.validation.mapTo(mutableSetOf()) { it.fieldId }
    return ReviewProgress(snapshot.definitions.map { definition ->
        val id = definition.id
        val decision = draft[id] ?: snapshot.decisions[id]
        ReviewFieldProgress(id, definition.label, decision?.isReviewed == true, id in errorIds)
    })
}
