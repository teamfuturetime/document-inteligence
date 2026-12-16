package vn.edu.docintel.android.upload

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.json.JSONObject

/** API24 SELinux forbids instrumentation shell -> su; an explicitly selected host controls its AVD. */
internal class HostApi24NetworkControl {
    private val directory = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    private val id = UUID.randomUUID().toString()

    fun request(stage: String) {
        val temporary = directory.resolve("issue175-network-request.tmp")
        temporary.writeText(JSONObject().put("id", id).put("stage", stage).toString())
        check(temporary.renameTo(directory.resolve("issue175-network-request.json")))
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            val file = directory.resolve("issue175-network-ack.json")
            if (file.exists()) {
                val ack = JSONObject(file.readText())
                if (ack.optString("id") == id && ack.optString("stage") == stage) {
                    check(ack.getBoolean("verified")) { "Host did not verify the network control" }
                    return
                }
            }
            SystemClock.sleep(50)
        }
        error("Run API24 network tests with android/tools/run_api24_recovery.py")
    }
}
