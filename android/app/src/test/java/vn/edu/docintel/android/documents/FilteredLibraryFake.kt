package vn.edu.docintel.android.documents

internal open class FilteredLibraryFake : LibraryGateway {
    val requests = mutableListOf<PageRequest>()
    var rows = (1..25).map { index -> LibrarySummary.fromWire(summaryWire(index) + mapOf(
        "document_type" to if (index % 2 == 1) "hoa_don" else "don_de_nghi",
        "status" to if (index == 25) "succeeded" else if (index % 2 == 1) "queued" else "running",
    )) }
    override fun verify() { }
    override suspend fun page(request: PageRequest): LibraryPage {
        requests.add(request)
        val matching = rows.filter(request.filters::matches)
        return LibraryPage(request, matching.size, matching.drop(request.offset).take(request.limit))
    }
    override suspend fun document(summary: LibrarySummary) = libraryDetail(summary)
}
