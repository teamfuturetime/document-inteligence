package vn.edu.docintel.android.acceptance

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import android.util.AtomicFile

/** OS controls only on the explicitly selected owned ranchu emulator. */
internal object ThemeNativeSupport {
    fun setNight(mode: Int) {
        DedicatedEmulatorGate.requireExpectedApi()
        require(mode in 0..2)
        val command = if (Build.VERSION.SDK_INT == 24) {
            // Android7 has no cmd-uimode implementation; setNightMode is AIDL transaction4.
            "service call uimode 4 i32 $mode"
        } else "cmd uimode night " + when (mode) { 0 -> "auto"; 1 -> "no"; else -> "yes" }
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use { fd ->
            ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
        }
        check(nightMode() == mode) { "OS night-mode mutation was not acknowledged" }
    }

    fun nightMode(): Int = InstrumentationRegistry.getInstrumentation().targetContext
        .getSystemService(UiModeManager::class.java).nightMode

    fun clearOwnedTheme(context: Context) {
        val folder = File(context.filesDir, "theme-preference")
        if (folder.isFile) {
            check(folder.readText() == "issue187-owned-write-blocker")
            check(folder.delete())
        } else AtomicFile(File(folder, "mode")).delete()
    }
}
