package vn.io.tannhatcms.smartkey

import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState

/** Signal strength, not a physical meter estimate. */
internal data class AccAwayThresholds(val nearRssi: Int, val weakRssi: Int, val totalDropDb: Int)
internal data class AccAwayCalibrationPoints(val near: Int, val far: Int) {
    fun thresholds(): AccAwayThresholds? {
        if (near !in -100..-1 || far !in -110..-1 || near - far < 16) return null
        return AccAwayThresholds(near - 4, far + 1, maxOf(12, near - far - 4))
    }
}

internal enum class AccAwayCalibrationTarget(val key: String) {
    REMINDER("accAway"), AUTO_LOCK("autoLockAway")
}

internal enum class AccAwayDistance(val weakRssi: Int, val totalDropDb: Int, val labelRes: Int) {
    NEAR(-77, 12, R.string.acc_away_distance_near),
    MEDIUM(-80, 15, R.string.acc_away_distance_medium),
    FAR(-88, 20, R.string.acc_away_distance_far);

    fun thresholds() = AccAwayThresholds(-70, weakRssi, totalDropDb)

    companion object {
        fun fromPreference(value: String?): AccAwayDistance =
            values().firstOrNull { it.name == value } ?: MEDIUM
    }
}

/** Pure evidence policy. No commands, and no alert on loss of connection. */
internal class AccAwayReminderState(private val qualifyingAcc: ConfirmedSwitchState = ConfirmedSwitchState.ON) {
    enum class SampleResult { NONE, ALERT, RETURNED_NEAR }

    private var thresholds = AccAwayDistance.MEDIUM.thresholds()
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
        transportReady: Boolean,
        selectedDistance: AccAwayDistance = AccAwayDistance.MEDIUM,
        customThresholds: AccAwayThresholds? = null
    ): Boolean {
        val effective = customThresholds ?: selectedDistance.thresholds()
        val distanceChanged = thresholds != effective
        if (distanceChanged) {
            thresholds = effective
            generation++
            resetTrend()
        }
        val profileChanged = profile != selectedProfile
        if (profileChanged) {
            profile = selectedProfile
            alerted = false
            changeConnection(null)
        }
        val eligible = if (enabled && transportReady && profile.isNotBlank() &&
            token?.mac == profile && acc == qualifyingAcc
        ) token else null
        changeConnection(eligible)
        val confirmedOpposite = transportReady && token?.mac == profile &&
            acc != ConfirmedSwitchState.UNKNOWN && acc != qualifyingAcc
        if (!enabled || profile.isBlank() || confirmedOpposite) {
            alerted = false
            resetTrend()
            return true
        }
        return profileChanged || distanceChanged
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

        if (rssi >= thresholds.nearRssi) {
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

        weakSamples = if (rssi < thresholds.weakRssi) weakSamples + 1 else 0
        if (weakSamples < WEAK_SAMPLES || weakeningSteps < MIN_WEAKENING_STEPS ||
            near - rssi < thresholds.totalDropDb
        ) return SampleResult.NONE

        alerted = true
        return SampleResult.ALERT
    }

    companion object {
        private const val WEAK_SAMPLES = 3
        private const val NEAR_RETURN_SAMPLES = 2
        private const val STEP_DROP_DB = 3
        private const val REBOUND_DB = 6
        private const val MIN_WEAKENING_STEPS = 2
        private const val BASELINE_MAX_AGE_MS = 180_000L
        private const val MAX_SAMPLE_GAP_MS = 25_000L

        /** A report that the bike is locked is authoritative: never issue another lock request. */
        fun shouldRequestAutoLock(result: SampleResult, locked: Boolean, currentSession: Boolean,
                                  acc: ConfirmedSwitchState, engine: ConfirmedSwitchState): Boolean =
            result == SampleResult.ALERT && !locked && currentSession &&
                acc == ConfirmedSwitchState.OFF && engine != ConfirmedSwitchState.ON

        /** The optional pre-existing auto-lock is independent of reminders. */
        fun autoLockEligible(enabled: Boolean, acc: ConfirmedSwitchState): Boolean =
            enabled && acc == ConfirmedSwitchState.OFF
    }
}
