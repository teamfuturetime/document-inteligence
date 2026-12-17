package vn.edu.docintel.android.acceptance

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry

/** API36 remains the default; API24 requires an explicit, matching instrumentation argument. */
internal object DedicatedEmulatorGate {
    fun requireExpectedApi(): Int = validate(
        InstrumentationRegistry.getArguments().getString("expected_api"),
        Build.VERSION.SDK_INT,
        Build.HARDWARE,
    )

    fun validate(argument: String?, actualApi: Int, hardware: String): Int {
        val expected = when (argument) {
            null, "36" -> 36
            "24" -> 24
            else -> error("expected_api must be exactly 24 or 36")
        }
        check(hardware.contains("ranchu") && actualApi == expected) {
            "Dedicated API$expected ranchu emulator required"
        }
        return expected
    }
}
