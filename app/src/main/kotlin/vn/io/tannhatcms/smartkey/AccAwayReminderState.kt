package vn.io.tannhatcms.smartkey

import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState

/** Pure evidence policy. No commands, and no alert on loss of connection. */
internal class AccAwayReminderState {
    enum class SampleResult { NONE, ALERT, RETURNED_NEAR }

    private var profile = ""
    private var connection: BleSession.Token? = null
    var generation: Long = 0L
        private set
    private var alerted = false
    private var nearSamplesAfterAlert = 0
    private var baseline: Int? = null
    private var baselineAtMs: Long = 0L
    private var stepReference: Int? = null
    private var weakest: Int? = null
    private var weakeningSteps = 0
    private var weakSamples = 0
    private var lastSampleAtMs: Long? = null

    /**
     * Returns true only when an old notification should be dismissed.
     * A disconnect, radio disable or unknown ACC discards trend evidence but
     * never generates an alert. Reconnection must establish a new baseline.
     */
    fun observe(
        selectedProfile: String,
        token: BleSession.Token?,
        acc: ConfirmedSwitchState,
        enabled: Boolean,
        transportReady: Boolean
    ): Boolean {
        val profileChanged = profile != selectedProfile
        if (profileChanged) {
            profile = selectedProfile
            alerted = false
            changeConnection(null)
        }
        val eligible = if (enabled && transportReady && profile.isNotBlank() &&
            token?.mac == profile && acc == ConfirmedSwitchState.ON
        ) token else null
        changeConnection(eligible)
        val confirmedOff = transportReady && token?.mac == profile &&
            acc == ConfirmedSwitchState.OFF
        if (!enabled || profile.isBlank() || confirmedOff) {
            alerted = false
            resetTrend()
            return true
        }
        return profileChanged
    }

    private fun changeConnection(token: BleSession.Token?) {
        if (connection == token) return
        connection = token
        generation++
        resetTrend()
    }

    private fun resetTrend() {
        baseline = null
        baselineAtMs = 0L
        stepReference = null
        weakest = null
        weakeningSteps = 0
        weakSamples = 0
        lastSampleAtMs = null
        nearSamplesAfterAlert = 0
    }

    /** Only a continuous, current-session, near-to-far weakening trend can warn. */
    fun onSample(
        token: BleSession.Token,
        readGeneration: Long,
        rssi: Int?,
        nowMs: Long
    ): SampleResult {
        if (connection != token || readGeneration != generation) return SampleResult.NONE
        val lastMs = lastSampleAtMs
        if (lastMs != null && (nowMs < lastMs || nowMs - lastMs > MAX_SAMPLE_GAP_MS)) {
            resetTrend()
        }
        if (rssi == null || rssi !in -120..-1) {
            resetTrend()
            return SampleResult.NONE
        }
        lastSampleAtMs = nowMs

        if (rssi >= NEAR_RSSI) {
            baseline = rssi
            baselineAtMs = nowMs
            stepReference = rssi
            weakest = rssi
            weakeningSteps = 0
            weakSamples = 0
            if (alerted && ++nearSamplesAfterAlert >= NEAR_RETURN_SAMPLES) {
                alerted = false
                nearSamplesAfterAlert = 0
                return SampleResult.RETURNED_NEAR
            }
            return SampleResult.NONE
        }
        nearSamplesAfterAlert = 0
        if (alerted) return SampleResult.NONE
        val near = baseline ?: return SampleResult.NONE
        if (nowMs - baselineAtMs > BASELINE_MAX_AGE_MS) {
            resetTrend()
            return SampleResult.NONE
        }

        // A material rebound restarts both trends; small RSSI jitter is OK.
        val low = weakest ?: near
        if (rssi - low >= REBOUND_DB) {
            weakeningSteps = 0
            weakSamples = 0
            stepReference = rssi
            weakest = rssi
        } else {
            weakest = minOf(low, rssi)
            val reference = stepReference ?: near
            if (reference - rssi >= STEP_DROP_DB) {
                weakeningSteps++
                stepReference = rssi
            }
        }

        weakSamples = if (rssi < WEAK_RSSI) weakSamples + 1 else 0
        if (weakSamples < WEAK_SAMPLES || weakeningSteps < MIN_WEAKENING_STEPS ||
            near - rssi < MIN_TOTAL_DROP_DB
        ) return SampleResult.NONE

        alerted = true
        return SampleResult.ALERT
    }

    companion object {
        private const val NEAR_RSSI = -70
        private const val WEAK_RSSI = -80
        private const val WEAK_SAMPLES = 3
        private const val NEAR_RETURN_SAMPLES = 2
        private const val STEP_DROP_DB = 3
        private const val REBOUND_DB = 6
        private const val MIN_WEAKENING_STEPS = 2
        private const val MIN_TOTAL_DROP_DB = 15
        private const val BASELINE_MAX_AGE_MS = 180_000L
        private const val MAX_SAMPLE_GAP_MS = 25_000L

        /** The optional pre-existing auto-lock is independent of reminders. */
        fun autoLockEligible(enabled: Boolean, acc: ConfirmedSwitchState): Boolean =
            enabled && acc == ConfirmedSwitchState.OFF
    }
}
