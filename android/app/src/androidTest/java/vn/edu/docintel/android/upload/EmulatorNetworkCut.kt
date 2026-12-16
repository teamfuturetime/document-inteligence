package vn.edu.docintel.android.upload

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import vn.edu.docintel.android.acceptance.DedicatedEmulatorGate

/** Restores only owned state; API24 uses an explicit UID/loopback-port rule, API36 its existing controls. */
internal class EmulatorNetworkCut : AutoCloseable {
    private val api = DedicatedEmulatorGate.requireExpectedApi()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val packageName = context.packageName.also { check(it == "vn.edu.docintel.android") }
    private val host = if (api == 24) HostApi24NetworkControl() else null
    private var attempted = false
    private val originalChain: String
    private val originalPackage: String

    init {
        if (api == 24) {
            originalChain = ""
            originalPackage = ""
        } else {
            originalChain = shell("cmd connectivity get-chain3-enabled")
            originalPackage = shell("cmd connectivity get-package-networking-enabled $packageName")
            chainBoolean(originalChain)
            packageBoolean(originalPackage)
        }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
            it.bufferedReader().readText().trim().also { text ->
                check(!text.contains("Error", true) && !text.contains("Exception") && !text.contains("Permission denied", true)) {
                    "AVD network control failed"
                }
            }
        }

    private fun chainBoolean(value: String) = when (value) {
        "chain:enabled" -> "true"
        "chain:disabled" -> "false"
        else -> error("Unexpected chain state")
    }

    private fun packageBoolean(value: String) = when (value) {
        "$packageName:allow" -> "true"
        "$packageName:deny" -> "false"
        else -> error("Unexpected package state")
    }

    fun block() {
        attempted = true
        if (api == 24) {
            checkNotNull(host).request("block")
        } else {
            shell("cmd connectivity set-chain3-enabled true")
            shell("cmd connectivity set-package-networking-enabled false $packageName")
            assertEquals("chain:enabled", shell("cmd connectivity get-chain3-enabled"))
            assertEquals("$packageName:deny", shell("cmd connectivity get-package-networking-enabled $packageName"))
        }
    }

    override fun close() {
        if (attempted) {
            if (api == 24) checkNotNull(host).request("restore")
            else try { shell("cmd connectivity set-package-networking-enabled ${packageBoolean(originalPackage)} $packageName") }
            finally { shell("cmd connectivity set-chain3-enabled ${chainBoolean(originalChain)}") }
        }
        if (api == 36) {
            assertEquals(originalChain, shell("cmd connectivity get-chain3-enabled"))
            assertEquals(originalPackage, shell("cmd connectivity get-package-networking-enabled $packageName"))
        }
        attempted = false
    }
}
