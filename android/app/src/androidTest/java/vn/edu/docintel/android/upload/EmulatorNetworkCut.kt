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
    private val uid = context.applicationInfo.uid.also { check(it >= 10_000) }
    private val marker = "docintel175-$uid"
    private val rule = "-d 10.0.2.2/32 -p tcp --dport 18098 -m owner --uid-owner $uid -m comment --comment $marker -j REJECT"
    private var attempted = false
    private val originalOutput: String
    private val originalChain: String
    private val originalPackage: String

    init {
        if (api == 24) {
            check(shell("su 0 id").startsWith("uid=0(")) { "API24 disposable AOSP root control required" }
            originalOutput = shell("su 0 iptables -S OUTPUT")
            check(originalOutput.startsWith("-P OUTPUT ") && !originalOutput.contains(marker)) {
                "Cannot establish clean, exclusively owned API24 firewall state"
            }
            originalChain = ""
            originalPackage = ""
        } else {
            originalOutput = ""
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
            shell("su 0 iptables -I OUTPUT 1 $rule")
            val owned = shell("su 0 iptables -S OUTPUT").lineSequence().filter { it.contains(marker) }.toList()
            check(owned.size == 1 && owned.single().contains("--uid-owner $uid") &&
                owned.single().contains("--dport 18098") && owned.single().contains("-j REJECT")) {
                "Owned API24 deny rule was not installed"
            }
        } else {
            shell("cmd connectivity set-chain3-enabled true")
            shell("cmd connectivity set-package-networking-enabled false $packageName")
            assertEquals("chain:enabled", shell("cmd connectivity get-chain3-enabled"))
            assertEquals("$packageName:deny", shell("cmd connectivity get-package-networking-enabled $packageName"))
        }
    }

    override fun close() {
        if (attempted) {
            if (api == 24) shell("su 0 iptables -D OUTPUT $rule")
            else try { shell("cmd connectivity set-package-networking-enabled ${packageBoolean(originalPackage)} $packageName") }
            finally { shell("cmd connectivity set-chain3-enabled ${chainBoolean(originalChain)}") }
        }
        if (api == 24) assertEquals(originalOutput, shell("su 0 iptables -S OUTPUT"))
        else {
            assertEquals(originalChain, shell("cmd connectivity get-chain3-enabled"))
            assertEquals(originalPackage, shell("cmd connectivity get-package-networking-enabled $packageName"))
        }
        attempted = false
    }
}
