package vn.edu.docintel.android.upload

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.selection.ContentImageReader

class UploadInputTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
    private val reader = ContentImageReader(resolver)
    private val input = UploadInput(resolver)
    private val png = Uri.parse("content://vn.edu.docintel.android.test.images/png")

    @Test fun reopensSameEncodedSnapshotAndRejectsChangedDigestOrMime() = runBlocking<Unit> {
        val preview = reader.read(png)
        try {
            val bytes = input.read(preview.image)
            assertEquals(preview.image.sizeBytes, bytes.size.toLong()); bytes.fill(0)
            assertThrows(InputChangedException::class.java) { runBlocking { input.read(preview.image.copy(sha256 = "0".repeat(64))) } }
            assertThrows(InputChangedException::class.java) { runBlocking { input.read(preview.image.copy(mimeType = "image/jpeg")) } }
        } finally { preview.bitmap.recycle() }
    }

    @Test fun permissionIsRecheckedRatherThanTrustedFromPreview() = runBlocking<Unit> {
        val preview = reader.read(png)
        try {
            assertThrows(SecurityException::class.java) {
                runBlocking { input.read(preview.image.copy(uri = Uri.parse("content://vn.edu.docintel.android.test.images/denied"))) }
            }
        } finally { preview.bitmap.recycle() }
    }

    @Test fun missingOptionalMetadataStillValidatesTheEncodedSnapshot() = runBlocking {
        val preview = reader.read(Uri.parse("content://vn.edu.docintel.android.test.images/no-metadata"))
        try {
            val bytes = input.read(preview.image)
            assertEquals("image/png", preview.image.mimeType)
            assertEquals(preview.image.sizeBytes, bytes.size.toLong()); bytes.fill(0)
        } finally { preview.bitmap.recycle() }
    }
}
