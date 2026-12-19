package vn.edu.docintel.android.selection

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryNavigationBlock
import vn.edu.docintel.android.ui.*

/** Real panel with a controlled URI reader and picker registry. No system UI or document writes. */
class DraftImageExitTest {
    @get:Rule val compose = createComposeRule()
    private var launches = 0
    private var discards = 0
    private val registry = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                launches++
            }
        }
    }
    private val model = SelectionViewModel(ApplicationProvider.getApplicationContext<Application>(), ImageSource { uri ->
        ImagePreview(SelectedImage(uri, "image/png", null, 12, "0".repeat(64)), Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888))
    })

    private fun show(dirty: Boolean) {
        val guard = DraftExit({ true }, {
            LibraryNavigationBlock.UNSAVED_REVIEW.takeIf { dirty && discards == 0 }
        }) { discards++ }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                DocumentIntelligenceTheme {
                    ImageSelectionPanel(model, onImageAction = guard::request)
                    guard.pending?.let { DraftExitDialog(guard, it) }
                }
            }
        }
        compose.runOnIdle { model.select(Uri.parse("content://controlled/first")) }
        compose.waitUntil(5000) { model.state is SelectionState.Ready }
    }

    @Test fun replaceRequiresConsentAndRejectsRepeatedLaunchAndLateResultAfterClear() {
        show(true)
        compose.onNodeWithText("Đổi ảnh").performClick()
        compose.onNodeWithText("Tiếp tục sửa").performClick()
        compose.runOnIdle { assertEquals(0, launches); assertEquals(0, discards); assertEquals(1L, model.selectionRevision) }
        compose.onNodeWithText("Đổi ảnh").performClick()
        compose.onNodeWithText("Bỏ chỉnh sửa và tiếp tục").performClick()
        compose.runOnIdle {
            model.launchPicker { fail("duplicate picker") }
            assertEquals(1, launches)
            assertEquals(1, discards)
            model.clear()
            model.finishPicker(Uri.parse("content://controlled/late"))
            assertSame(SelectionState.Empty, model.state)
            assertEquals(2L, model.selectionRevision)
        }
    }

    @Test fun clearKeepsImageUntilExplicitDiscard() {
        show(true)
        compose.onNodeWithText("Bỏ lựa chọn").performClick()
        compose.onNodeWithText("Tiếp tục sửa").performClick()
        compose.runOnIdle { assertTrue(model.state is SelectionState.Ready); assertEquals(0, discards) }
        compose.onNodeWithText("Bỏ lựa chọn").performClick()
        compose.onNodeWithText("Bỏ chỉnh sửa và tiếp tục").performClick()
        compose.runOnIdle {
            assertSame(SelectionState.Empty, model.state)
            assertEquals(2L, model.selectionRevision)
            assertEquals(1, discards)
            assertEquals(0, launches)
        }
    }

    @Test fun cleanReplacementLaunchesOnceWithoutADialog() {
        show(false)
        compose.onNodeWithText("Đổi ảnh").performClick()
        compose.onNodeWithText("Có chỉnh sửa chưa lưu").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, launches); assertEquals(0, discards) }
    }
}
