package vn.io.tannhatcms.smartkey

import vn.io.tannhatcms.smartkey.ble.BleSession

/** Explicit user-operated, read-only calibration. Current-session rolling median only. */
internal object AccAwayCalibration {
    data class Reading(val value: Int?, val stable: Int?, val count: Int)
    private data class Sample(val value: Int, val time: Long)
    var session: BleSession.Token? = null
        private set
    var generation = 0L
        private set
    private val samples = ArrayDeque<Sample>()

    fun begin(token: BleSession.Token) {
        session = token
        generation++
        samples.clear()
    }

    fun resetSamples() {
        generation++
        samples.clear()
    }

    fun end() {
        session = null
        resetSamples()
    }

    fun isActive() = session != null

    fun onSample(token: BleSession.Token, readGeneration: Long, value: Int?, now: Long) {
        if (session != token || readGeneration != generation) return
        if (value == null || value !in -120..-1) {
            samples.clear()
            return
        }
        samples.addLast(Sample(value, now))
        while (samples.size > 3) samples.removeFirst()
    }

    fun reading(token: BleSession.Token, now: Long): Reading {
        if (session != token) return Reading(null, null, 0)
        while (samples.isNotEmpty() && (now < samples.first().time || now - samples.first().time > 8_000L)) {
            samples.removeFirst()
        }
        val values = samples.map { it.value }.sorted()
        val stable = if (values.size == 3 && values.last() - values.first() <= 8) values[1] else null
        return Reading(samples.lastOrNull()?.value, stable, values.size)
    }
}
