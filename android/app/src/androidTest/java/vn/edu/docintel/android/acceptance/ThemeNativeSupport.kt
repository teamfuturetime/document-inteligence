package vn.edu.docintel.android.acceptance

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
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
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand(command).use { fd ->
            ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
        }
        check(nightMode() == mode) { "OS night-mode mutation was not acknowledged" }
        // Service acknowledgement precedes the configuration/recreation delivery.
        // Complete this transition before the next test Activity can be launched.
        if (mode != 0) {
            val expected = if (mode == 2) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            val deadline = SystemClock.elapsedRealtime() + 15_000
            while (instrumentation.targetContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != expected) {
                check(SystemClock.elapsedRealtime() < deadline) { "OS night configuration was not delivered" }
                SystemClock.sleep(20)
            }
        }
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(100, 5_000)
        instrumentation.waitForIdleSync()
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
