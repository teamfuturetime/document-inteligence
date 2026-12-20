package vn.edu.docintel.android.source

/** Convert a canvas-local point to the normalized PNG frame before testing evidence. */
internal fun EvidenceIndex.fieldAt(
    transform: SourceTransform, x: Float, y: Float, active: String?,
): String? {
    val sx = transform.sourceX(x).toDouble()
    val sy = transform.sourceY(y).toDouble()
    val hit = spans.asSequence().filter { (_, box) ->
        sx >= box.left && sx <= box.right && sy >= box.top && sy <= box.bottom
    }.minByOrNull { (_, box) -> (box.right - box.left) * (box.bottom - box.top) }
    return hit?.let { fieldFor(it.id, active) }
}
