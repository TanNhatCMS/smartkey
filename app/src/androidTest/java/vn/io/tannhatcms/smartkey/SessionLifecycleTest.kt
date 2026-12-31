package vn.io.tannhatcms.smartkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.BleSession

/** Pure lifecycle regression tests: no Bluetooth device or vehicle commands. */
@RunWith(AndroidJUnit4::class)
class SessionLifecycleTest {
    @Test
    fun switchingProfileInvalidatesAllOldWork() {
        val sessions = BleSession()
        val first = sessions.begin("profile-A")
        assertTrue(sessions.isCurrent(first, "profile-A"))
        sessions.invalidate()
        assertFalse(sessions.isCurrent(first, "profile-A"))
        val second = sessions.begin("profile-B")
        assertFalse(sessions.isCurrent(first, "profile-B"))
        assertFalse(sessions.isCurrent(second, "profile-A"))
        assertTrue(sessions.isCurrent(second, "profile-B"))
    }

    @Test
    fun reconnectSameProfileRejectsOldGeneration() {
        val sessions = BleSession()
        val old = sessions.begin("profile-A")
        sessions.invalidate()
        val fresh = sessions.begin("profile-A")
        assertNotEquals(old, fresh)
        assertFalse(sessions.isCurrent(old, "profile-A"))
        assertTrue(sessions.isCurrent(fresh, "profile-A"))
    }

    @Test
    fun toggleOffAndOnRejectsPendingPreviousPoll() {
        val token = BleSession().begin("profile-A")
        val poll = WalkAwayPollState(-80, 3)
        poll.start(token)
        val retiredRead = poll.beginRead(token, 0)!!
        poll.stop()
        assertFalse(poll.completeRead(retiredRead, -90))
        poll.start(token)
        val currentRead = poll.beginRead(token, 10_000)!!
        assertFalse(poll.completeRead(retiredRead, -90))
        assertFalse(poll.completeRead(currentRead, -90))
        assertFalse(poll.completeRead(poll.beginRead(token, 20_000)!!, -91))
        assertTrue(poll.completeRead(poll.beginRead(token, 30_000)!!, -92))
    }

    @Test
    fun reconnectDiscardsSamplesAndOldCallback() {
        val sessions = BleSession()
        val old = sessions.begin("profile-A")
        val poll = WalkAwayPollState(-80, 3)
        poll.start(old)
        assertFalse(poll.completeRead(poll.beginRead(old, 0)!!, -90))
        assertFalse(poll.completeRead(poll.beginRead(old, 10_000)!!, -90))
        val inFlight = poll.beginRead(old, 20_000)!!
        sessions.invalidate()
        val fresh = sessions.begin("profile-A")
        poll.start(fresh)
        assertFalse(poll.completeRead(inFlight, -90))
        assertFalse(poll.completeRead(poll.beginRead(fresh, 30_000)!!, -90))
        assertFalse(poll.completeRead(poll.beginRead(fresh, 40_000)!!, -90))
        assertTrue(poll.completeRead(poll.beginRead(fresh, 50_000)!!, -90))
    }

    @Test
    fun noDuplicateInFlightReadAndTimedOutCallbackIgnored() {
        val token = BleSession().begin("profile-A")
        val poll = WalkAwayPollState(-80, 3)
        poll.start(token)
        val old = poll.beginRead(token, 0)!!
        poll.start(token) // duplicate UI event does not reset or duplicate the read
        assertNull(poll.beginRead(token, 10_000))
        val next = poll.beginRead(token, 30_000)!!
        assertFalse(poll.isCurrentRead(old))
        assertFalse(poll.completeRead(old, -90))
        assertTrue(poll.isCurrentRead(next))
        assertFalse(poll.completeRead(next, -90))
    }

    @Test
    fun failedSampleCannotCountTowardConsecutiveMissesAndNearResets() {
        val token = BleSession().begin("profile-A")
        val poll = WalkAwayPollState(-80, 3)
        poll.start(token)
        assertFalse(poll.completeRead(poll.beginRead(token, 0)!!, -90))
        assertFalse(poll.completeRead(poll.beginRead(token, 10_000)!!, null))
        assertFalse(poll.completeRead(poll.beginRead(token, 20_000)!!, -90))
        assertFalse(poll.completeRead(poll.beginRead(token, 30_000)!!, -91))
        assertTrue(poll.completeRead(poll.beginRead(token, 40_000)!!, -92))
        repeat(4) { i ->
            assertFalse(poll.completeRead(poll.beginRead(token, 50_000L + i * 10_000L)!!, -92))
        }
        assertFalse(poll.completeRead(poll.beginRead(token, 90_000)!!, -80))
        assertFalse(poll.completeRead(poll.beginRead(token, 100_000)!!, -90))
        assertFalse(poll.completeRead(poll.beginRead(token, 110_000)!!, -91))
        assertTrue(poll.completeRead(poll.beginRead(token, 120_000)!!, -92))
    }
}
