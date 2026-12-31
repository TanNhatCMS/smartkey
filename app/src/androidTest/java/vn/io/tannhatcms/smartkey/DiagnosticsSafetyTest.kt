package vn.io.tannhatcms.smartkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.BleFrameValidation
import vn.io.tannhatcms.smartkey.ble.BleLogStore
import vn.io.tannhatcms.smartkey.log.AppLog
import vn.io.tannhatcms.smartkey.log.LogDiskStore
import vn.io.tannhatcms.smartkey.log.LogPrivacy
import vn.io.tannhatcms.smartkey.security.CredentialStorage
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DiagnosticsSafetyTest {
    @Test
    fun shortFramesAreRejectedBeforeFieldAccess() {
        assertFalse(BleFrameValidation.isValidNotification(byteArrayOf()))
        assertFalse(BleFrameValidation.isValidNotification(byteArrayOf(0)))
        assertFalse(BleFrameValidation.hasRequiredDecodedFields(byteArrayOf()))
        // Synthetic truncated response headers, not complete device commands.
        assertFalse(BleFrameValidation.hasRequiredDecodedFields(byteArrayOf((-95).toByte())))
        assertFalse(BleFrameValidation.hasRequiredDecodedFields(byteArrayOf((-90).toByte(), 0, 0)))
        assertFalse(BleFrameValidation.isValidNotification(ByteArray(15)))
        assertTrue(BleFrameValidation.isValidNotification(ByteArray(16)))
    }

    @Test
    fun diagnosticPayloadsAndSensitiveNotesAreHidden() {
        val dummyPayload = byteArrayOf(0x12, 0x34, 0x56)
        BleLogStore.clear()
        try {
            BleLogStore.add(BleLogStore.DIR_RX, dummyPayload, "SYNTHETIC_SECRET")
            val entry = BleLogStore.snapshot().last()
            assertTrue(entry.hex.contains("3 B"))
            assertFalse(entry.hex.contains("12 34 56"))
            assertFalse(BleLogStore.exportText().contains("SYNTHETIC_SECRET"))
        } finally {
            BleLogStore.clear()
        }
        assertFalse(LogPrivacy.redact("raw=SYNTHETIC_SECRET", "BLE").contains("SYNTHETIC_SECRET"))
        assertFalse(LogPrivacy.redact("device 01:23:45:67:89:AB", "BLE").contains("01:23:45:67:89:AB"))
        assertFalse(LogPrivacy.safeStack(IllegalArgumentException("SYNTHETIC_SECRET")).contains("SYNTHETIC_SECRET"))
        assertTrue(LogPrivacy.safeStack(IllegalArgumentException()).contains("IllegalArgumentException"))
        assertEquals("notify retry code=1", LogPrivacy.redact("notify retry code=1", "BLE"))
    }

    @Test
    fun safeDetailDoesNotExposeUnknownOrCredentialPayloads() {
        BleLogStore.clear()
        try {
            // Synthetic battery telemetry; remaining bytes are deliberately not rendered.
            val battery = byteArrayOf(0xB1.toByte(), 3, 12, 3, 80, 0x55, 0x66)
            val secret = byteArrayOf(0xB0.toByte(), 4, 0x12, 0x34, 0x56, 0x78)
            val unrelated = byteArrayOf(0x12, 0x34, 0x56)
            BleLogStore.add(BleLogStore.DIR_RX, battery, "")
            BleLogStore.add(BleLogStore.DIR_RX, secret, "")
            BleLogStore.add(BleLogStore.DIR_RX, unrelated, "")
            val items = BleLogStore.snapshot(false)
            assertTrue(items[0].safePayload!!.startsWith("B1 03 0C 03 50"))
            assertFalse(items[0].safePayload!!.contains("55 66"))
            assertNull(items[1].safePayload)
            assertNull(items[2].safePayload)
            assertFalse(BleLogStore.exportText(false, true).contains("12 34 56"))
            assertFalse(BleLogStore.exportText(false, false).contains("B1 03 0C"))
        } finally { BleLogStore.clear() }
    }

    @Test
    fun motorcycleStatusNeverClaimsDoorsOrAntiTheftAndLabelsPkeLevels() {
        // Synthetic status only; the unknown motorcycle field is not interpreted.
        val status = ByteArray(16)
        status[0] = 0xA6.toByte()
        status[1] = 8
        status[2] = 2
        status[3] = 1
        status[4] = 1
        status[5] = 1
        status[6] = 1
        status[7] = 1
        status[8] = 0
        status[9] = 9
        val note = BleLogStore.describe(status, BleLogStore.DIR_RX)
        assertTrue(note.contains("Đang khóa"))
        assertTrue(note.contains("ACC tắt"))
        assertTrue(note.contains("Mức PKE mở=0, khóa=9"))
        assertFalse(note.contains("Cửa"))
        assertFalse(note.contains("Chống trộm"))
        status[5] = 0x7F
        val unverified = BleLogStore.describe(status, BleLogStore.DIR_RX)
        assertTrue(unverified.contains("Đang khóa"))
        assertFalse(unverified.contains("Chống trộm"))
    }

    @Test
    fun heartbeatsHaveSeparateBoundedHistoryAndDoNotEvictOtherLogs() {
        BleLogStore.clear()
        try {
            BleLogStore.add(BleLogStore.DIR_TX, byteArrayOf(0xA6.toByte(), 0), "")
            repeat(400) {
                val seq = (it % 100).toByte()
                val heartbeat = byteArrayOf(0xA9.toByte(), 1, seq, seq)
                BleLogStore.add(BleLogStore.DIR_RX, heartbeat, "")
            }
            // Malformed heartbeat must stay in the actionable log.
            BleLogStore.add(BleLogStore.DIR_RX, byteArrayOf(0xA9.toByte(), 1, 1, 2), "")
            assertEquals(400L, BleLogStore.heartbeatCount())
            assertEquals(2, BleLogStore.snapshot(false).size)
            assertEquals(302, BleLogStore.snapshot(true).size)
            assertEquals(BleLogStore.DIR_TX, BleLogStore.snapshot(false).first().dir)
            assertFalse(BleLogStore.snapshot(false).last().heartbeat)
            assertTrue(BleLogStore.snapshot(true).any { it.heartbeat && it.safePayload != null })
        } finally { BleLogStore.clear() }
        assertEquals(0L, BleLogStore.heartbeatCount())
    }

    @Test
    fun repeatedSequenceHeartbeatVariantsShareTheFilterAndExposeOnlySafeDetail() {
        BleLogStore.clear()
        try {
            // Synthetic fixtures reproduce a repeated sequence with a different subtype or suffix.
            val variant = ByteArray(16).apply {
                this[0] = 0xA9.toByte()
                this[1] = 2
                this[2] = 130.toByte()
                this[3] = 130.toByte()
                this[4] = 0x55
                this[5] = 0x66
            }
            val canonical = ByteArray(16).apply {
                this[0] = 0xA9.toByte()
                this[1] = 1
                this[2] = 1
                this[3] = 1
            }
            BleLogStore.add(BleLogStore.DIR_RX, variant, "")
            BleLogStore.add(BleLogStore.DIR_RX, canonical, "")
            assertEquals(2L, BleLogStore.heartbeatCount())
            assertTrue(BleLogStore.snapshot(false).isEmpty())
            val visible = BleLogStore.snapshot(true)
            assertTrue(visible[0].note.contains("seq=130"))
            assertTrue(visible[0].note.contains("biến thể chưa xác minh"))
            assertTrue(visible[0].safePayload!!.startsWith("A9 ** 82 82"))
            assertFalse(visible[0].safePayload!!.contains("55 66"))
            assertEquals(16, visible[1].safePayload!!.split(" ").size)
            assertFalse(BleLogStore.exportText(false, true).contains("seq=130"))
            assertTrue(BleLogStore.exportText(true, true).contains("seq=130"))
            assertFalse(BleLogStore.exportText(true, true).contains("55 66"))

            // Non-RX and mismatched sequence remain ordinary diagnostic entries.
            BleLogStore.add(BleLogStore.DIR_TX, canonical, "")
            val malformed = variant.copyOf().apply { this[3] = 131.toByte() }
            BleLogStore.add(BleLogStore.DIR_RX, malformed, "")
            assertEquals(2L, BleLogStore.heartbeatCount())
            assertEquals(2, BleLogStore.snapshot(false).size)
            assertFalse(BleLogStore.snapshot(false).last().note.contains("seq="))
            assertNull(BleLogStore.snapshot(false).last().safePayload)
        } finally { BleLogStore.clear() }
    }

    @Test
    fun rotatedLogsRestoreAfterRestartAndCanBeCleared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "log-test-${UUID.randomUUID()}")
        try {
            val store = LogDiskStore(directory, maxBytes = 100)
            val first = AppLog.Entry(1L, AppLog.Level.D, "TEST", "first")
            val second = AppLog.Entry(2L, AppLog.Level.I, "TEST", "second\nmultiline")
            val crash = AppLog.Entry(3L, AppLog.Level.E, "CRASH", "class only")
            store.append(first)
            store.append(second)
            store.append(crash)
            // New store simulates a new process; both retained files are read oldest first.
            val reopened = LogDiskStore(directory, maxBytes = 100)
            assertEquals(listOf(second, crash), reopened.read(800))
            File(directory, "applog-v1.jsonl").appendText("not JSON\n")
            assertEquals(listOf(crash), reopened.read(1))
            reopened.clear()
            assertTrue(reopened.read(800).isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun credentialMigrationDoesNotLeavePlaintextPreference() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "credential-test-${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(name, 0)
        val synthetic = "918273"
        try {
            assertTrue(prefs.edit().putString("password", synthetic).commit())
            assertEquals(synthetic, CredentialStorage.read(prefs, "000000"))
            assertFalse(prefs.contains("password"))
            assertNotEquals(synthetic, prefs.getString("passwordEncryptedV1", null))
            assertEquals(synthetic, CredentialStorage.read(prefs, "000000"))
            assertTrue(prefs.edit().putString("passwordEncryptedV1", "corrupt").commit())
            assertNull(CredentialStorage.read(prefs, "000000"))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }
}
