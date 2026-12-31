package vn.io.tannhatcms.smartkey.ble

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Redacted diagnostic buffers: retain only allowlisted non-sensitive decoded fields. */
object BleLogStore {

    const val DIR_TX = "Gửi"
    const val DIR_RX = "Nhận"

    data class Entry(
        val time: Long,
        val dir: String,   // "Gửi" | "Nhận" | "SIM"
        val hex: String,
        val note: String,
        val safePayload: String? = null,
        val heartbeat: Boolean = false,
        val order: Long = 0L
    )

    private fun isRx(dir: String): Boolean = dir == DIR_RX || dir == "RX"
    private fun isTx(dir: String): Boolean = dir == DIR_TX || dir == "TX"

    private const val MAX = 300
    private val entries = ArrayDeque<Entry>()
    private val heartbeats = ArrayDeque<Entry>()
    private var nextOrder = 0L
    private var heartbeatTotal = 0L

    @Synchronized
    fun add(dir: String, data: ByteArray, note: String) {
        val heartbeat = isHeartbeat(data, dir)
        val target = if (heartbeat) heartbeats else entries
        if (heartbeat) heartbeatTotal++
        target.addLast(
            Entry(
                System.currentTimeMillis(), dir,
                "payload hidden • ${data.size} B (sensitive or unverified)",
                if (dir == "SIM") note else describe(data, dir),
                safePayload(data, dir), heartbeat, ++nextOrder
            )
        )
        while (target.size > MAX) target.removeFirst()
    }

    @Synchronized
    fun snapshot(includeHeartbeat: Boolean = true): List<Entry> =
        if (includeHeartbeat) (entries + heartbeats).sortedBy { it.order } else entries.toList()

    @Synchronized
    fun heartbeatCount(): Long = heartbeatTotal

    @Synchronized
    fun clear() {
        entries.clear()
        heartbeats.clear()
        heartbeatTotal = 0
    }

    /** Plain-text dump mirrors the viewer; sensitive bytes are never retained. */
    fun exportText(includeHeartbeat: Boolean = true, detail: Boolean = false): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        return snapshot(includeHeartbeat).joinToString("\n") { e ->
            "${fmt.format(Date(e.time))} ${e.dir} | ${e.note} | ${if (detail) e.safePayload ?: e.hex else e.hex}"
        }
    }

    /**
     * Use the same repeated-sequence signature as the RX description. Real locks may have
     * a different subtype or non-zero trailing data; that is not proof of a malformed heartbeat.
     * This classification is for diagnostics only, not protocol validation or device state.
     */
    fun isHeartbeat(data: ByteArray, dir: String): Boolean =
        isRx(dir) && hasHeartbeatSequence(data)

    private fun hasHeartbeatSequence(data: ByteArray): Boolean =
        data.size in 4..16 && data[0] == 0xA9.toByte() && data[2] == data[3]

    private fun isCanonicalHeartbeat(data: ByteArray): Boolean =
        hasHeartbeatSequence(data) && data.size in listOf(4, 16) &&
            data[1] == 1.toByte() && data.drop(4).all { it == 0.toByte() }

    /**
     * Never retain an arbitrary decoded frame: unknown, credential, pairing,
     * naming and malformed payloads remain hidden. For telemetry show just
     * fields with known meaning; reserved/trailing bytes are masked.
     */
    private fun safePayload(data: ByteArray, dir: String): String? {
        if ((!isRx(dir) && !isTx(dir)) || data.size < 2) return null
        val op = data[0].toInt() and 0xFF
        val sub = data[1].toInt() and 0xFF
        fun prefix(count: Int, mask: Set<Int> = emptySet()): String {
            // Known zero padding is safe to display; never reveal nonzero unverified suffixes.
            val visibleCount = if (data.drop(count).all { it == 0.toByte() }) data.size else count
            return (0 until visibleCount).joinToString(" ") { i ->
                if (i in mask) "**" else "%02X".format(Locale.US, data[i].toInt() and 0xFF)
            } + if (data.size > visibleCount) " … (${data.size} B; remaining bytes hidden)" else ""
        }
        return when {
            // Show the identified sequence, even if the subtype or suffix has not been verified.
            isHeartbeat(data, dir) -> prefix(4, if (data[1] == 1.toByte()) emptySet() else setOf(1))
            op == 0xB1 && isRx(dir) && sub == 3 && data.size >= 5 &&
                BatteryReading.fromProprietary(data) != null -> prefix(5)
            op == 0xB1 && isTx(dir) && sub == 0 && data.drop(2).all { it == 0.toByte() } -> prefix(2)
            op == 0xA6 && isTx(dir) && sub == 0 && data.drop(2).all { it == 0.toByte() } -> prefix(2)
            op == 0xA6 && isRx(dir) && data.size >= 10 && !describeFullState(data, dir).contains("Không rõ") &&
                data[2].toInt() in 1..2 && data[3].toInt() in 0..2 -> prefix(10, if (data[5].toInt() in 0..2) setOf(4) else setOf(4, 5))
            // Button/status frames can show only validated non-credential fields.
            op == 0xA5 && sub == 1 && data.size >= 4 &&
                data[2] == data[3] && data[2].toInt() in listOf(1, 2, 3, 4, 5, 6, 17, 18, 19, 20, 22) &&
                data.drop(4).all { it == 0.toByte() } -> prefix(4)
            else -> null
        }
    }

    /** Diagnostic description of a frame; authentication/identity fields are never rendered. */
    fun describe(data: ByteArray, dir: String = ""): String {
        if (data.isEmpty()) return ""
        return when (data[0]) {
            (-1).toByte() -> {
                if (data.size == 8 && data.all { it == (-1).toByte() }) {
                    "Yêu cầu đồng bộ mật khẩu (từ khóa)"
                } else {
                    "Dữ liệu 0x%02X".format(data[0])
                }
            }
            (-80).toByte() -> describePwdSync(data)
            (-79).toByte() -> describeBattery(data)
            (-91).toByte() -> describeButton(data, dir)
            (-95).toByte() -> describeChangePwd(data, dir)
            (-94).toByte() -> describeRename(data, dir)
            (-93).toByte() -> describeAutoLockToggle(data)
            (-92).toByte() -> describeAutoLockDistance(data)
            (-90).toByte() -> describeFullState(data, dir)
            (-88).toByte() -> "Cảnh báo: Sai mật khẩu"
            (-87).toByte() -> describeKeepAlive(data, dir)
            else -> {
                if (isRx(dir) && data.size == 16) {
                    "Không rõ 0x%02X (nghi sai key AES / chưa đồng bộ MK)".format(data[0])
                } else {
                    "Dữ liệu 0x%02X".format(data[0])
                }
            }
        }
    }

    private fun describePwdSync(data: ByteArray): String {
        val sub = data.getOrNull(1)?.toInt()?.and(0xFF)
        if (sub == 4 && data.size >= 6) {
            return "Đồng bộ mật khẩu (đã ẩn giá trị)"
        }
        if (sub == 0) return "Hỏi mật khẩu khóa"
        return "Lệnh mật khẩu 0xB0 (sub=0x%02X)".format(sub ?: 0)
    }

    private fun describeBattery(data: ByteArray): String {
        val sub = data.getOrNull(1)?.toInt()?.and(0xFF)
        if (sub == 3 && data.size >= 5) {
            val sample = BatteryReading.fromProprietary(data)
                ?: return "Pin/ắc quy: chưa có dữ liệu hợp lệ"
            val parts = listOfNotNull(
                sample.voltage?.let { "${it}V" },
                sample.level?.let { "dung lượng báo ${it}%" }
            )
            return "Pin/ắc quy: ${parts.joinToString(" • ")}"
        }
        if (sub == 0) return "Hỏi điện áp / pin"
        return "Dữ liệu pin 0xB1 (sub=0x%02X)".format(sub ?: 0)
    }

    private fun describeButton(data: ByteArray, dir: String): String {
        val cmd = data.getOrNull(2)?.toInt()?.and(0xFF) ?: return "Lệnh nút (thiếu byte)"
        if (isRx(dir)) {
            return when (cmd) {
                1 -> "Phản hồi: Đã mở khóa"
                2 -> "Phản hồi: Đã khóa xe"
                else -> "Phản hồi nút 0x%02X".format(cmd)
            }
        }
        return when (cmd) {
            1 -> "Mở khóa (nhấn)"
            2 -> "Khóa xe (nhấn)"
            3 -> "Tắt tiếng (nhấn)"
            4 -> "Tìm xe (nhấn)"
            5 -> "Mở nguồn"
            6 -> "Nổ máy (nhấn)"
            7 -> "Học mã khóa (nhấn)"
            17 -> "Mở khóa (nhả)"
            18 -> "Khóa xe (nhả)"
            19 -> "Tắt tiếng (nhả)"
            20 -> "Tìm xe (nhả)"
            22 -> "Nổ máy (nhả)"
            23 -> "Học mã khóa (nhả)"
            else -> "Lệnh nút 0x%02X".format(cmd)
        }
    }

    private fun describeChangePwd(data: ByteArray, dir: String): String {
        val len = data.getOrNull(1)?.toInt()?.and(0xFF) ?: 0
        if (!isRx(dir) && len == 8 && data.size >= 10) {
            return "Đổi mật khẩu (đã ẩn giá trị)"
        }
        val status = data.getOrNull(2)?.toInt()?.and(0xFF)
        return when (status) {
            1 -> "Phản hồi đổi mật khẩu: Thành công"
            0 -> "Phản hồi đổi mật khẩu: Thất bại"
            else -> if (isRx(dir) && data.size == 16) {
                "Không rõ 0xA5 (nghi sai key AES)"
            } else {
                "Phản hồi đổi mật khẩu (mã=${status ?: "?"})"
            }
        }
    }

    private fun describeRename(data: ByteArray, dir: String): String {
        val len = data.getOrNull(1)?.toInt()?.and(0xFF) ?: 0
        if (!isRx(dir) && len in 1..13 && data.size >= 2 + len) {
            return "Đổi tên thiết bị (đã ẩn tên)"
        }
        val status = data.getOrNull(2)?.toInt()?.and(0xFF)
        val hasTrailingGarbage = isRx(dir) && data.size == 16 &&
            (3 until 16).any { data[it] != 0.toByte() }
        if (hasTrailingGarbage || (status != 0 && status != 1)) {
            return "Không rõ 0xA2 (nghi sai key AES)"
        }
        return if (status == 1) "Phản hồi đổi tên: Thành công" else "Phản hồi đổi tên: Thất bại"
    }

    private fun describeAutoLockToggle(data: ByteArray): String {
        val v = data.getOrNull(2)?.toInt()?.and(0xFF)
        return when (v) {
            1 -> "Tự động khóa (PKE): Bật"
            0 -> "Tự động khóa (PKE): Tắt"
            else -> "Tự động khóa (PKE): Giá trị ${v ?: "?"}"
        }
    }

    private fun describeAutoLockDistance(data: ByteArray): String {
        if (data.size < 4) return "Cài khoảng cách PKE"
        val openDist = data[2].toInt() and 0xFF
        val closeDist = data[3].toInt() and 0xFF
        return "Cài mức PKE: Mở=$openDist, Khóa=$closeDist"
    }

    private fun describeFullState(data: ByteArray, dir: String): String {
        if (isTx(dir) || (data.size >= 3 && data[1] == 0.toByte() && data[2] == 0.toByte())) {
            return "Hỏi trạng thái xe"
        }
        if (data.size < 10) return "Trạng thái đầy đủ"
        val lock = data[2].toInt() and 0xFF
        val acc = data[3].toInt() and 0xFF
        val engine = data[6].toInt() and 0xFF
        val auto = data[7].toInt() and 0xFF
        val openDist = data[8].toInt() and 0xFF
        val closeDist = data[9].toInt() and 0xFF

        val valid = (lock in 0..2) && (acc in 0..2) &&
            (engine in 0..3) && (auto in 0..2)
        if (!valid) {
            return "Không rõ 0xA6 (nghi sai key AES)"
        }

        val parts = ArrayList<String>(7)
        when (lock) {
            1 -> parts.add("Mở khóa")
            2 -> parts.add("Đang khóa")
        }
        when (acc) {
            1 -> parts.add("ACC tắt")
            2 -> parts.add("ACC bật")
        }
        when (engine) {
            1 -> parts.add("Máy tắt")
            2 -> parts.add("Đang nổ máy")
            3 -> parts.add("Học mã OK")
        }
        when (auto) {
            1 -> parts.add("PKE bật")
            2 -> parts.add("PKE tắt")
        }
        if (openDist in 0..9 && closeDist in 0..9) {
            parts.add("Mức PKE mở=$openDist, khóa=$closeDist")
        }
        return if (parts.isEmpty()) "Trạng thái đầy đủ" else "Trạng thái: ${parts.joinToString(" | ")}"
    }

    private fun describeKeepAlive(data: ByteArray, dir: String): String {
        return if (isHeartbeat(data, dir)) {
            val seq = data[2].toInt() and 0xFF
            val variant = if (isCanonicalHeartbeat(data)) "" else " • biến thể chưa xác minh"
            "Nhịp tim / Keep-alive (seq=$seq)$variant"
        } else {
            "Nhịp tim / Keep-alive 0xA9 (chưa xác minh)"
        }
    }

}
