package vn.edu.docintel.android.selection

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

/** Native main dispatcher + controlled source. These are not system picker tests. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SelectionViewModelTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun preview(uri: Uri) = ImagePreview(SelectedImage(uri, "image/png", null, 12, "0".repeat(64)), Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888))
    private fun await(condition: () -> Boolean) {
        val deadline = android.os.SystemClock.uptimeMillis() + 8000
        var done = false
        while (!done && android.os.SystemClock.uptimeMillis() < deadline) {
            main { done = condition() }
            if (!done) android.os.SystemClock.sleep(10)
        }
        assertTrue("State did not settle", done)
    }
    @Test fun lateUncooperativeReadCannotReplaceNewSelection() {
        val started = CountDownLatch(1); val release = CountDownLatch(1); val settled = CountDownLatch(1)
        val old = Uri.parse("content://controlled/old"); val newer = Uri.parse("content://controlled/new")
        lateinit var model: SelectionViewModel
        val store = ViewModelStore()
        main {
            model = SelectionViewModel(app, ImageSource { uri ->
                if (uri == old) {
                    // IO withContext is a child of the selection launch. Observe the whole
                    // launch, including the main continuation, rather than source return.
                    checkNotNull(currentCoroutineContext()[Job]?.parent).invokeOnCompletion { settled.countDown() }
                    withContext(NonCancellable) { started.countDown(); check(release.await(8, TimeUnit.SECONDS)) }
                }
                preview(uri)
            }); store.put("test", model); model.select(old)
        }
        try {
            assertTrue(started.await(8, TimeUnit.SECONDS))
            main { model.select(newer) }
            await { (model.state as? SelectionState.Ready)?.value?.image?.uri == newer }
            release.countDown(); assertTrue(settled.await(8, TimeUnit.SECONDS))
            main { assertEquals(newer, (model.state as SelectionState.Ready).value.image.uri) }
        } finally { release.countDown(); main { store.clear() } }
    }
    @Test fun clearInvalidatesHeldReadAndPickerCancellationKeepsEmpty() {
        val started = CountDownLatch(1); val release = CountDownLatch(1); val settled = CountDownLatch(1)
        lateinit var model: SelectionViewModel
        val store = ViewModelStore()
        main {
            model = SelectionViewModel(app, ImageSource { uri ->
                checkNotNull(currentCoroutineContext()[Job]?.parent).invokeOnCompletion { settled.countDown() }
                withContext(NonCancellable) { started.countDown(); check(release.await(8, TimeUnit.SECONDS)) }
                preview(uri)
            }); store.put("test", model); model.select(Uri.parse("content://controlled/held"))
        }
        try {
            assertTrue(started.await(8, TimeUnit.SECONDS))
            main { model.clear(); model.select(null); assertEquals(SelectionState.Empty, model.state) }
            release.countDown(); assertTrue(settled.await(8, TimeUnit.SECONDS))
            main { assertEquals(SelectionState.Empty, model.state) }
        } finally { release.countDown(); main { store.clear() } }
    }
    @Test fun resumeRevalidationDropsPreviewWhenGrantIsLost() {
        var reads = 0
        lateinit var model: SelectionViewModel
        val store = ViewModelStore()
        main {
            model = SelectionViewModel(app, ImageSource { uri ->
                if (++reads > 1) throw ImageSelectionException(ImageIssue.PERMISSION_LOST)
                preview(uri)
            }); store.put("test", model); model.select(Uri.parse("content://controlled/grant"))
        }
        try {
            await { model.state is SelectionState.Ready }
            main { model.select(null); assertTrue(model.state is SelectionState.Ready); model.revalidate() }
            await { model.state == SelectionState.Failed(ImageIssue.PERMISSION_LOST) }
        } finally { main { store.clear() } }
    }

    @Test fun revalidationKeepsInputBindingWhileClearAndReselectInvalidateIt() {
        lateinit var model: SelectionViewModel
        val store = ViewModelStore()
        val uri = Uri.parse("content://controlled/binding")
        main { model = SelectionViewModel(app, ImageSource { preview(it) }); store.put("test", model); model.select(uri) }
        try {
            await { model.state is SelectionState.Ready }
            var original = 0L
            main { original = model.selectionRevision; model.revalidate(); assertEquals(original, model.selectionRevision) }
            await { model.state is SelectionState.Ready }
            main { model.select(null); assertEquals(original, model.selectionRevision); model.clear(); assertTrue(model.selectionRevision > original) }
        } finally { main { store.clear() } }
    }
}
