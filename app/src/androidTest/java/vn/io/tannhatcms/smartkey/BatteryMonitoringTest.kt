package vn.io.tannhatcms.smartkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.BatteryPollState
import vn.io.tannhatcms.smartkey.ble.BatteryReading

/** Synthetic input and monotonic time only; no physical device or BLE I/O. */
@RunWith(AndroidJUnit4::class)
class BatteryMonitoringTest {
    private fun legacy(v: Int, d: Int, level: Int) =
        byteArrayOf((-79).toByte(), 3, v.toByte(), d.toByte(), level.toByte())

    @Test
    fun healthyPollIsBoundedAndCannotOverlap() {
        val s = BatteryPollState()
        s.startSession(0)
        assertNull(s.beginIfDue(4_999, false))
        assertNull(s.beginIfDue(5_000, true))
        val id = requireNotNull(s.beginIfDue(5_000, false))
        assertNull(s.beginIfDue(6_000, false))
        s.onNotification(6_000, true)
        assertNull(s.beginIfDue(70_000, false)) // write callback not yet delivered
        s.onWriteResult(id, 70_000, true)
        assertNull(s.beginIfDue(129_999, false))
        assertNotNull(s.beginIfDue(130_000, false))
    }

    @Test
    fun failureAndMissingReplyBackOff() {
        val s = BatteryPollState()
        s.startSession(0)
        val first = requireNotNull(s.beginIfDue(5_000, false))
        s.onWriteResult(first, 6_000, false)
        assertNull(s.beginIfDue(125_999, false))
        val second = requireNotNull(s.beginIfDue(126_000, false))
        s.onWriteResult(second, 127_000, true)
        assertNull(s.beginIfDue(137_000, false)) // timeout starts backoff
        assertNull(s.beginIfDue(376_999, false))
        assertNotNull(s.beginIfDue(377_000, false))
    }

    @Test
    fun disabledSessionAndRapidToggleDoNotQueueSecondWrite() {
        val s = BatteryPollState()
        s.startSession(0, enabled = false)
        assertNull(s.beginIfDue(60_000, false))
        s.setEnabled(60_000, true)
        val first = requireNotNull(s.beginIfDue(65_000, false))
        s.setEnabled(66_000, false)
        s.onNotification(66_100, true)
        assertNull(s.beginIfDue(120_000, false))
        s.setEnabled(120_000, true)
        assertTrue(s.isBusy)
        assertNull(s.beginIfDue(126_000, false))
        s.onWriteResult(first, 127_000, true)
        assertFalse(s.isBusy)
        assertNotNull(s.beginIfDue(127_000, false))
    }

    @Test
    fun resetDiscardsOldWriteAndUnsolicitedSampleDefersPolling() {
        val s = BatteryPollState()
        s.startSession(0)
        val first = requireNotNull(s.beginIfDue(5_000, false))
        s.reset()
        assertNull(s.beginIfDue(60_000, false))
        s.startSession(70_000)
        s.onWriteResult(first, 71_000, true)
        s.onNotification(72_000, true)
        assertNull(s.beginIfDue(131_999, false))
        assertNotNull(s.beginIfDue(132_000, false))
    }

    @Test
    fun batteryReadingsNeverInventCapacityOrVoltage() {
        assertNull(BatteryReading.fromProprietary(legacy(0, 0, 0)))
        assertNull(BatteryReading.fromProprietary(byteArrayOf(1, 2)))
        assertNull(BatteryReading.fromStandard(byteArrayOf(101)))
        val standardZero = requireNotNull(BatteryReading.fromStandard(byteArrayOf(0)))
        assertEquals(0, standardZero.level)
        assertNull(standardZero.voltage)
        val reportedZero = requireNotNull(BatteryReading.fromProprietary(legacy(12, 1, 0)))
        assertEquals("12.1", reportedZero.voltage)
        assertEquals(0, reportedZero.level)
        val voltageOnly = requireNotNull(BatteryReading.fromProprietary(legacy(12, 4, 255)))
        assertNull(voltageOnly.level)
        val known = requireNotNull(BatteryReading.fromStandard(byteArrayOf(72))).merge(voltageOnly)
        assertEquals("12.4", known.voltage)
        assertEquals(72, known.level)
    }
}
