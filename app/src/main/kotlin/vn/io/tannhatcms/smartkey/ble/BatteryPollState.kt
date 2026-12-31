package vn.io.tannhatcms.smartkey.ble

/** Main-looper state for a battery query. Write completion and notification
 * are separate events; do not queue another operation while a write is pending. */
internal class BatteryPollState {
    companion object {
        const val INITIAL_DELAY_MS = 5_000L
        const val HEALTHY_INTERVAL_MS = 60_000L
        const val RESPONSE_TIMEOUT_MS = 10_000L
        const val FIRST_FAILURE_INTERVAL_MS = 120_000L
        const val MAX_FAILURE_INTERVAL_MS = 300_000L
    }

    private data class Pending(
        val id: Long,
        var writeFinished: Boolean = false,
        var replyUsable: Boolean? = null,
        var responseDeadline: Long = Long.MAX_VALUE,
        var abandoned: Boolean = false
    )

    private var nextId = 0L
    private var nextAllowedAt = Long.MAX_VALUE
    private var failures = 0
    private var pending: Pending? = null
    private var active = false
    private var enabled = false
    val isBusy: Boolean get() = pending != null

    fun startSession(now: Long, enabled: Boolean = true) {
        reset()
        active = true
        setEnabled(now, enabled)
    }

    /** Do not cancel all BLE writes; keep a queued battery write's barrier until
     * its callback, even across a quick disable/re-enable. */
    fun setEnabled(now: Long, enabled: Boolean) {
        if (!active || this.enabled == enabled) return
        this.enabled = enabled
        failures = 0
        nextAllowedAt = if (enabled) now + INITIAL_DELAY_MS else Long.MAX_VALUE
        if (!enabled) {
            val current = pending
            if (current?.writeFinished == true) pending = null
            else current?.abandoned = true
        }
    }

    fun reset() {
        active = false
        enabled = false
        pending = null
        failures = 0
        nextAllowedAt = Long.MAX_VALUE
    }

    fun beginIfDue(now: Long, busy: Boolean): Long? {
        if (!active || !enabled) return null
        val current = pending
        if (current != null && current.writeFinished && now >= current.responseDeadline) {
            finish(now, usable = false)
        }
        if (pending != null || busy || now < nextAllowedAt) return null
        return (++nextId).also { pending = Pending(it) }
    }

    fun onWriteResult(id: Long, now: Long, success: Boolean) {
        val current = pending?.takeIf { it.id == id } ?: return
        if (current.abandoned || !enabled) {
            pending = null
            return
        }
        if (!success) {
            finish(now, usable = false)
            return
        }
        if (current.writeFinished) return
        current.writeFinished = true
        val reply = current.replyUsable
        if (reply != null) finish(now, reply)
        else current.responseDeadline = now + RESPONSE_TIMEOUT_MS
    }

    fun onNotification(now: Long, usable: Boolean) {
        if (!active || !enabled) return
        val current = pending
        if (current?.abandoned == true) return
        if (current == null) {
            // Also accept unsolicited valid data, but do not shorten backoff.
            if (usable) {
                failures = 0
                nextAllowedAt = maxOf(nextAllowedAt, now + HEALTHY_INTERVAL_MS)
            }
            return
        }
        current.replyUsable = current.replyUsable == true || usable
        if (current.writeFinished) finish(now, current.replyUsable == true)
    }

    private fun finish(now: Long, usable: Boolean) {
        pending = null
        if (usable) {
            failures = 0
            nextAllowedAt = now + HEALTHY_INTERVAL_MS
        } else {
            failures = (failures + 1).coerceAtMost(3)
            val delay = (FIRST_FAILURE_INTERVAL_MS * (1L shl (failures - 1)))
                .coerceAtMost(MAX_FAILURE_INTERVAL_MS)
            nextAllowedAt = now + delay
        }
    }
}
