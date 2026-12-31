package vn.io.tannhatcms.smartkey.log

import java.util.Collections
import java.util.IdentityHashMap

/** Last-mile protection; callers must still omit sensitive values at the source. */
internal object LogPrivacy {
    private val mac = Regex("(?i)(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}")
    private val credentials = Regex("(?i)(?:\\b(?:KEY2?|raw|ascii|password)\\s*=|Đồng bộ mật khẩu:|Đổi mật khẩu:)")
    private val privatePayload = Regex("(?i)(?:\\bvalue\\s*=|\\bpayload\\s*=)")
    fun redact(text: String, tag: String): String {
        if (credentials.containsMatchIn(text) || (tag == "BLE" && privatePayload.containsMatchIn(text))) {
            return "[redacted sensitive diagnostic]"
        }
        if (tag == "ParkLocation" && text.startsWith("saved")) return "saved location"
        if (tag == "QuickAction" && text.startsWith("ignored intent")) return "ignored intent"
        if (tag == "Home" && text.startsWith("titleLogo")) return "titleLogo updated"
        return mac.replace(text, "[device]").take(8192)
    }

    /** Keep class names and stack frame locations, never untrusted exception messages. */
    fun safeStack(error: Throwable): String {
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        return buildString {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth++ < 5 && seen.add(current)) {
                if (isNotEmpty()) append("\nCaused by: ")
                append(current.javaClass.name)
                for (frame in current.stackTrace.take(24)) {
                    append("\n  at ").append(frame.toString())
                }
                current = current.cause
            }
        }.take(8192)
    }
}
