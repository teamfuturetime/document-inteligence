package vn.edu.docintel.android.documents

import vn.edu.docintel.android.upload.ProductJson

/** Same duplicate-key/UTF-8/depth/node/byte budgets as the established detail parser. */
object LibraryJson {
    fun page(bytes: ByteArray, expected: PageRequest): LibraryPage =
        LibraryPage.fromWire(ProductJson.objectResponse(bytes), expected)
}
