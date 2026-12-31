package vn.io.tannhatcms.smartkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState

/** Synthetic signal history only, never communicates with a bike. */
@RunWith(AndroidJUnit4::class)
class AccAwayReminderStateTest {
    private val on = ConfirmedSwitchState.ON
    private val off = ConfirmedSwitchState.OFF
    private val unknown = ConfirmedSwitchState.UNKNOWN

    private class Fixture {
        val state = AccAwayReminderState()
        val sessions = BleSession()
        var token = sessions.begin("bike")
        var elapsed = 0L

        fun observe(acc: ConfirmedSwitchState = ConfirmedSwitchState.ON, enabled: Boolean = true, transport: Boolean = true,
                    distance: AccAwayDistance = AccAwayDistance.MEDIUM) {
            state.observe(token.mac, token, acc, enabled, transport, distance)
        }

        fun sample(rssi: Int?): AccAwayReminderState.SampleResult {
            elapsed += 10_000L
            return state.onSample(token, state.generation, rssi, elapsed)
        }
    }

    @Test fun progressiveWeakeningAlertsOnceAndReturnNearRearms() {
        val f = Fixture()
        f.observe()
        val seq = listOf(-63, -73, -82, -87, -91)
        assertEquals(listOf(
            AccAwayReminderState.SampleResult.NONE, AccAwayReminderState.SampleResult.NONE,
            AccAwayReminderState.SampleResult.NONE, AccAwayReminderState.SampleResult.NONE,
            AccAwayReminderState.SampleResult.ALERT
        ), seq.map(f::sample))
        repeat(5) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-95)) }
        assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-65))
        assertEquals(AccAwayReminderState.SampleResult.RETURNED_NEAR, f.sample(-65))
        assertEquals(AccAwayReminderState.SampleResult.ALERT, seq.map(f::sample).last())
    }

    @Test fun weakWithoutNearBaselineNeverAlerts() {
        val f = Fixture(); f.observe()
        repeat(6) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-92)) }
    }

    @Test fun abruptDropThenStableWeakNeverAlerts() {
        val f = Fixture(); f.observe(); f.sample(-64)
        repeat(5) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-88)) }
    }

    @Test fun disconnectDoesNotWarnAndReconnectRequiresNewBaseline() {
        val f = Fixture(); f.observe()
        f.sample(-63); f.sample(-74); f.sample(-83); f.sample(-88)
        val retired = f.token; val epoch = f.state.generation
        assertFalse(f.state.observe("bike", null, unknown, true, true))
        assertEquals(AccAwayReminderState.SampleResult.NONE, f.state.onSample(retired, epoch, -92, 50_000L))
        f.sessions.invalidate(); f.token = f.sessions.begin("bike"); f.observe()
        repeat(4) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-92)) }
    }

    @Test fun invalidSampleAndLongGapBreakWeakeningEvidence() {
        for (sample in listOf(null, 0, -127)) {
            val f = Fixture(); f.observe()
            f.sample(-64); f.sample(-74); f.sample(-82); f.sample(-88); f.sample(sample)
            repeat(3) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-92)) }
        }
        val f = Fixture(); f.observe()
        f.sample(-64); f.sample(-76); f.sample(-84); f.sample(-88)
        f.elapsed += 30_000L
        assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-93))
    }

    @Test fun unknownOffAndDisabledDoNotAlert() {
        for (acc in listOf(unknown, off)) {
            val f = Fixture(); f.observe(acc)
            assertFalse(listOf(-65, -73, -82, -89, -94).map(f::sample).contains(AccAwayReminderState.SampleResult.ALERT))
        }
        val f = Fixture(); f.observe(enabled = false)
        assertFalse(listOf(-65, -73, -82, -89, -94).map(f::sample).contains(AccAwayReminderState.SampleResult.ALERT))
    }

    @Test fun profilePermissionAndPreferenceChangesInvalidateOldEvidence() {
        for (change in listOf("profile", "permission", "preference", "acc")) {
            val f = Fixture(); f.observe()
            f.sample(-64); f.sample(-75); f.sample(-83); f.sample(-88)
            val retired = f.token; val epoch = f.state.generation
            when (change) {
                "profile" -> f.state.observe("other", f.sessions.begin("other"), on, true, true)
                "permission" -> f.observe(transport = false)
                "preference" -> f.observe(enabled = false)
                "acc" -> f.observe(unknown)
            }
            assertEquals(AccAwayReminderState.SampleResult.NONE, f.state.onSample(retired, epoch, -94, 50_000))
        }
    }

    @Test fun autoLockRemainsSeparateAndRequiresConfirmedAccOff() {
        assertFalse(AccAwayReminderState.autoLockEligible(true, on))
        assertFalse(AccAwayReminderState.autoLockEligible(true, unknown))
        assertFalse(AccAwayReminderState.autoLockEligible(false, off))
        assertTrue(AccAwayReminderState.autoLockEligible(true, off))
    }

    @Test fun disablingLockEvidenceDoesNotCreateDuplicateSharedRead() {
        val token = BleSession().begin("bike")
        val poll = WalkAwayPollState(-80, 3)
        poll.start(token)
        val inFlight = poll.beginRead(token, 0L)!!
        poll.resetExcursion()
        assertNull(poll.beginRead(token, 10_000L))
        assertFalse(poll.completeRead(inFlight, -94, false))
        assertFalse(poll.completeRead(poll.beginRead(token, 20_000L)!!, -94, true))
    }

    @Test fun distanceLevelsChangeTimingButKeepProgressiveTrend() {
        val samples = listOf(-64, -74, -78, -79, -80, -84, -86, -89, -92, -94)
        val alertAt = AccAwayDistance.values().map { distance ->
            val f = Fixture(); f.observe(distance = distance)
            samples.map(f::sample).indexOf(AccAwayReminderState.SampleResult.ALERT)
        }
        assertEquals(listOf(4, 7, 9), alertAt)
        for (distance in AccAwayDistance.values()) {
            val f = Fixture(); f.observe(distance = distance); f.sample(-64)
            repeat(8) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-99)) }
        }
    }

    @Test fun changingDistanceInvalidatesInFlightEvidence() {
        val f = Fixture(); f.observe(); f.sample(-64); f.sample(-74); f.sample(-84)
        val generation = f.state.generation
        f.observe(distance = AccAwayDistance.NEAR)
        assertEquals(AccAwayReminderState.SampleResult.NONE,
            f.state.onSample(f.token, generation, -92, 40_000L))
        repeat(4) { assertEquals(AccAwayReminderState.SampleResult.NONE, f.sample(-92)) }
    }

    @Test fun customCalibrationRequiresDistinctPointsAndUsesBothThresholds() {
        assertNull(AccAwayCalibrationPoints(-65, -73).thresholds())
        val custom = AccAwayCalibrationPoints(-61, -82).thresholds()!!
        assertEquals(-65, custom.nearRssi)
        assertEquals(-81, custom.weakRssi)
        val f = Fixture()
        f.state.observe(f.token.mac, f.token, on, true, true, customThresholds = custom)
        assertEquals(AccAwayReminderState.SampleResult.ALERT,
            listOf(-63, -72, -82, -84, -86).map(f::sample).last())
    }

    @Test fun calibrationSamplesRequireStableFreshCurrentSessionAndResetBetweenPoints() {
        val sessions = BleSession(); val first = sessions.begin("bike")
        try {
            AccAwayCalibration.begin(first)
            val generation = AccAwayCalibration.generation
            AccAwayCalibration.onSample(first, generation, -59, 1_000L)
            AccAwayCalibration.onSample(first, generation, -61, 3_000L)
            AccAwayCalibration.onSample(first, generation, -60, 5_000L)
            assertEquals(-60, AccAwayCalibration.reading(first, 5000L).stable)
            AccAwayCalibration.resetSamples()
            AccAwayCalibration.onSample(first, generation, -61, 6000L)
            assertNull(AccAwayCalibration.reading(first, 6000L).stable)
            val farGeneration = AccAwayCalibration.generation
            for ((i, rssi) in listOf(-88, -89, -90).withIndex())
                AccAwayCalibration.onSample(first, farGeneration, rssi, 7000L + i * 2000L)
            assertEquals(-89, AccAwayCalibration.reading(first, 11000L).stable)
            assertNull(AccAwayCalibration.reading(first, 20000L).stable)
            assertNull(AccAwayCalibration.reading(sessions.begin("bike"), 11000L).stable)
        } finally { AccAwayCalibration.end() }
    }

    @Test fun autoLockRequiresNearToFarTrendAndNeverRepeatsOnWeakSignalJitter() {
        val state = AccAwayReminderState(off)
        val token = BleSession().begin("fixture-bike")
        state.observe(token.mac, token, off, true, true)
        var time = 0L
        fun sample(rssi: Int): AccAwayReminderState.SampleResult {
            time += 10_000
            return state.onSample(token, state.generation, rssi, time)
        }
        repeat(5) { assertEquals(AccAwayReminderState.SampleResult.NONE, sample(-92)) }
        val result = listOf(-64, -74, -82, -87, -91).map(::sample).last()
        assertEquals(AccAwayReminderState.SampleResult.ALERT, result)
        assertTrue(AccAwayReminderState.shouldRequestAutoLock(result, false, true, off, off))
        assertFalse(AccAwayReminderState.shouldRequestAutoLock(result, true, true, off, off))
        assertFalse(AccAwayReminderState.shouldRequestAutoLock(result, false, true, on, off))
        assertFalse(AccAwayReminderState.shouldRequestAutoLock(result, false, true, unknown, off))
        assertFalse(AccAwayReminderState.shouldRequestAutoLock(result, false, true, off, on))
        assertFalse(AccAwayReminderState.shouldRequestAutoLock(result, false, false, off, off))
        repeat(5) {
            for (rssi in listOf(-79, -82, -87, -91))
                assertEquals(AccAwayReminderState.SampleResult.NONE, sample(rssi))
        }
        assertEquals(AccAwayReminderState.SampleResult.NONE, sample(-65))
        assertEquals(AccAwayReminderState.SampleResult.RETURNED_NEAR, sample(-65))
        assertEquals(AccAwayReminderState.SampleResult.ALERT, listOf(-64, -74, -82, -87, -91).map(::sample).last())
    }

    @Test fun separateAutoLockCalibrationThresholdsNeverModifyReminder() {
        val reminder = AccAwayReminderState()
        val autoLock = AccAwayReminderState(off)
        val token = BleSession().begin("fixture-bike")
        val nearLock = AccAwayCalibrationPoints(-60, -78).thresholds()!!
        reminder.observe(token.mac, token, on, true, true, selectedDistance = AccAwayDistance.FAR)
        autoLock.observe(token.mac, token, off, true, true, customThresholds = nearLock)
        val signals = listOf(-60, -72, -78, -79, -80)
        val lock = signals.mapIndexed { i, rssi ->
            autoLock.onSample(token, autoLock.generation, rssi, (i+1) * 10_000L)
        }
        val alerts = signals.mapIndexed { i, rssi ->
            reminder.onSample(token, reminder.generation, rssi, (i+1) * 10_000L)
        }
        assertEquals(AccAwayReminderState.SampleResult.ALERT, lock.last())
        assertFalse(alerts.contains(AccAwayReminderState.SampleResult.ALERT))
    }

    @Test fun distancePreferencePersistsAndHasMediumFallback() {
        val setting = AppSetting.getInstance()
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("save", 0)
        val old = setting.accAwayDistance
        val previouslySaved = prefs.contains("accAwayDistance")
        try {
            assertEquals(AccAwayDistance.MEDIUM, AccAwayDistance.fromPreference(null))
            assertEquals(AccAwayDistance.MEDIUM, AccAwayDistance.fromPreference("invalid"))
            for (distance in AccAwayDistance.values()) {
                setting.setAccAwayDistance(distance)
                assertEquals(distance.name, prefs.getString("accAwayDistance", null))
                assertEquals(distance, setting.accAwayDistance)
            }
        } finally {
            setting.setAccAwayDistance(old)
            if (!previouslySaved) prefs.edit().remove("accAwayDistance").commit()
        }
    }

    @Test fun actionNoticeIsOneShotAndBoundToSessionAndTime() {
        val sessions = BleSession()
        val first = sessions.begin("fixture-bike")
        try {
            val id = AccAwayNoticeActions.issue(first, 100L)
            assertFalse(AccAwayNoticeActions.consume("wrong", first, 200L))
            assertTrue(AccAwayNoticeActions.consume(id, first, 200L))
            assertFalse(AccAwayNoticeActions.consume(id, first, 201L))
            val stale = AccAwayNoticeActions.issue(first, 300L)
            sessions.invalidate()
            val second = sessions.begin("fixture-bike")
            assertFalse(AccAwayNoticeActions.consume(stale, second, 400L))
            val expired = AccAwayNoticeActions.issue(second, 500L)
            assertFalse(AccAwayNoticeActions.consume(expired, second, 121_000L))
            val cancelled = AccAwayNoticeActions.issue(second, 1000L)
            AccAwayNoticeActions.invalidate()
            assertFalse(AccAwayNoticeActions.consume(cancelled, second, 1001L))
        } finally { AccAwayNoticeActions.invalidate() }
    }

    @Test fun actionPolicyRequiresConfirmedAccAndBlocksReportedRunningEngine() {
        assertTrue(AccAwayNoticeActions.mayRequestOff(on, off))
        assertFalse(AccAwayNoticeActions.mayRequestOff(on, on))
        assertFalse(AccAwayNoticeActions.mayRequestOff(unknown, off))
        assertFalse(AccAwayNoticeActions.mayRequestLock(on, off))
        assertFalse(AccAwayNoticeActions.mayRequestLock(unknown, off))
        assertFalse(AccAwayNoticeActions.mayRequestLock(off, on))
        assertTrue(AccAwayNoticeActions.mayRequestLock(off, off))
    }

    @Test
    @androidx.test.filters.SdkSuppress(minSdkVersion = 31)
    fun notificationButtonsArePrivateImmutableAndDistinct() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val offIntent = AccAwayReminderActionActivity.actionIntent(context, "fixture-notice", false)
        val lockIntent = AccAwayReminderActionActivity.actionIntent(context, "fixture-notice", true)
        assertFalse(offIntent.filterEquals(lockIntent))
        assertFalse(context.packageManager.getActivityInfo(offIntent.component!!, 0).exported)
        val offPi = AccAwayReminderActionActivity.pendingIntent(context, "fixture-notice", false)
        val lockPi = AccAwayReminderActionActivity.pendingIntent(context, "fixture-notice", true)
        try {
            assertTrue(offPi.isActivity && offPi.isImmutable)
            assertTrue(lockPi.isActivity && lockPi.isImmutable)
            assertNotEquals(offPi, lockPi)
        } finally { offPi.cancel(); lockPi.cancel() }
    }

    @Test fun reminderPreferencePersistsAndCanBeDisabled() {
        val key = "isAccAwayReminderOn"
        val setting = AppSetting.getInstance()
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("save", 0)
        val previous = setting.isAccAwayReminderOn
        val previouslySaved = prefs.contains(key)
        try {
            setting.setBooleanPref(key, false)
            assertFalse(setting.isAccAwayReminderOn)
            assertFalse(prefs.getBoolean(key, true))
            setting.setBooleanPref(key, true)
            assertTrue(setting.isAccAwayReminderOn)
            assertTrue(prefs.getBoolean(key, false))
        } finally {
            setting.setBooleanPref(key, previous)
            if (!previouslySaved) prefs.edit().remove(key).commit()
        }
    }
}
