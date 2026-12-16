package vn.edu.docintel.android.acceptance

import org.junit.Assert.*
import org.junit.Test

class DedicatedEmulatorGateTest {
    @Test fun defaultStillRequiresApi36() {
        assertEquals(36, DedicatedEmulatorGate.validate(null, 36, "ranchu"))
        assertThrows(IllegalStateException::class.java) { DedicatedEmulatorGate.validate(null, 24, "ranchu") }
    }

    @Test fun api24RequiresMatchingExplicitOptIn() {
        assertEquals(24, DedicatedEmulatorGate.validate("24", 24, "ranchu"))
        assertThrows(IllegalStateException::class.java) { DedicatedEmulatorGate.validate("24", 36, "ranchu") }
        assertThrows(IllegalStateException::class.java) { DedicatedEmulatorGate.validate("36", 24, "ranchu") }
    }

    @Test fun physicalDevicesRemainRejected() {
        for (api in listOf(24, 36)) {
            assertThrows(IllegalStateException::class.java) { DedicatedEmulatorGate.validate(api.toString(), api, "physical") }
        }
    }

    @Test fun malformedAndUnsupportedArgumentsFailClosed() {
        for (argument in listOf("", "25", "024", "24 ", "API24")) {
            assertThrows(IllegalStateException::class.java) { DedicatedEmulatorGate.validate(argument, 24, "ranchu") }
        }
    }
}
