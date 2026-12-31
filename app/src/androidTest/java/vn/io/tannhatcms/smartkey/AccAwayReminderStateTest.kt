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

        fun observe(acc: ConfirmedSwitchState = ConfirmedSwitchState.ON, enabled: Boolean = true, transport: Boolean = true) {
            state.observe(token.mac, token, acc, enabled, transport)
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
