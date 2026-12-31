package vn.io.tannhatcms.smartkey

import vn.io.tannhatcms.smartkey.ble.BleSession

/** Main-thread-only polling lifecycle; no Bluetooth or scheduling side effects. */
internal class WalkAwayPollState(
    private val threshold: Int,
    private val missLimit: Int
) {
    data class Read internal constructor(
        val connection: BleSession.Token,
        val id: Long,
        val startedAtMs: Long
    )

    private var connection: BleSession.Token? = null
    private var pending: Read? = null
    private var nextRequest = 0L
    private var misses = 0
    private var requestedInExcursion = false

    fun start(token: BleSession.Token) {
        if (isPolling(token)) return
        stop()
        connection = token
    }

    fun stop() {
        connection = null
        pending = null
        misses = 0
        requestedInExcursion = false
    }

    fun isPolling(token: BleSession.Token): Boolean = connection == token

    /** Reset legacy lock evidence without starting another transport read. */
    fun resetExcursion() {
        misses = 0
        requestedInExcursion = false
    }

    fun beginRead(token: BleSession.Token, elapsedMs: Long): Read? {
        if (!isPolling(token)) return null
        val previous = pending
        if (previous != null) {
            if (elapsedMs - previous.startedAtMs < READ_TIMEOUT_MS) return null
            // A missing response cannot contribute to consecutive samples.
            pending = null
            misses = 0
        }
        return Read(token, ++nextRequest, elapsedMs).also { pending = it }
    }

    fun isCurrentRead(read: Read): Boolean = isPolling(read.connection) && pending == read

    /** Returns true once per consecutive far-signal excursion, after valid samples only. */
    fun completeRead(read: Read, rssi: Int?, countForLock: Boolean = true): Boolean {
        if (!isCurrentRead(read)) return false
        pending = null
        if (!countForLock || rssi == null) {
            misses = 0
            return false
        }
        if (rssi >= threshold) {
            misses = 0
            requestedInExcursion = false
            return false
        }
        if (requestedInExcursion) return false
        misses++
        if (misses < missLimit) return false
        misses = 0
        requestedInExcursion = true
        return true
    }

    private companion object {
        const val READ_TIMEOUT_MS = 30_000L
    }
}
