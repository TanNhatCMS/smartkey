package vn.io.tannhatcms.smartkey.ble

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ring buffer of BLE traffic between the app and the lock (TX/RX/SIM). */
object BleLogStore {

    const val DIR_TX = "Gửi"
    const val DIR_RX = "Nhận"

    data class Entry(
        val time: Long,
        val dir: String,   // "Gửi" | "Nhận" | "SIM"
        val hex: String,
        val note: String
    )

    private fun isRx(dir: String): Boolean = dir == DIR_RX || dir == "RX"
    private fun isTx(dir: String): Boolean = dir == DIR_TX || dir == "TX"

    private const val MAX = 300
    private val entries = ArrayDeque<Entry>()

    @Synchronized
    fun add(dir: String, data: ByteArray, note: String) {
        entries.addLast(
            Entry(
                System.currentTimeMillis(), dir,
                data.joinToString(" ") { String.format("%02X", it) },
                note
            )
        )
        while (entries.size > MAX) entries.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<Entry> = entries.toList()

    @Synchronized
    fun clear() = entries.clear()

    /** Plain-text dump for sharing/exporting. */
    fun exportText(): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        return snapshot().joinToString("\n") { e ->
            "${fmt.format(Date(e.time))} ${e.dir} | ${e.note} | ${e.hex}"
        }
    }

    /** Human-readable meaning of a known protocol frame, with decoded field values. */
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
            (-87).toByte() -> describeKeepAlive(data)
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
            val pwd = bytesToUint32(data[2], data[3], data[4], data[5])
            return "Đồng bộ mật khẩu: %06d".format(pwd)
        }
        if (sub == 0) return "Hỏi mật khẩu khóa"
        return "Lệnh mật khẩu 0xB0 (sub=0x%02X)".format(sub ?: 0)
    }

    private fun describeBattery(data: ByteArray): String {
        val sub = data.getOrNull(1)?.toInt()?.and(0xFF)
        if (sub == 3 && data.size >= 5) {
            val vInt = data[2].toInt() and 0xFF
            val vDec = data[3].toInt() and 0xFF
            val level = data[4].toInt() and 0xFF
            return "Pin/ắc quy: ${vInt}.${vDec}V (${level}%)"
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
            val oldPwd = bytesToUint32(data[2], data[3], data[4], data[5])
            val newPwd = bytesToUint32(data[6], data[7], data[8], data[9])
            return "Đổi mật khẩu: %06d → %06d".format(oldPwd, newPwd)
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
            val name = String(data, 2, len, Charsets.UTF_8)
            return "Đổi tên thiết bị: \"$name\""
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
        return "Cài khoảng cách PKE: Mở=$openDist, Khóa=$closeDist"
    }

    private fun describeFullState(data: ByteArray, dir: String): String {
        if (isTx(dir) || (data.size >= 3 && data[1] == 0.toByte() && data[2] == 0.toByte())) {
            return "Hỏi trạng thái xe"
        }
        if (data.size < 10) return "Trạng thái đầy đủ"
        val lock = data[2].toInt() and 0xFF
        val acc = data[3].toInt() and 0xFF
        val door = data[4].toInt() and 0xFF
        val alarm = data[5].toInt() and 0xFF
        val engine = data[6].toInt() and 0xFF
        val auto = data[7].toInt() and 0xFF
        val openDist = data[8].toInt() and 0xFF
        val closeDist = data[9].toInt() and 0xFF

        val valid = (lock in 0..2) && (acc in 0..2) && (door in 0..2) &&
            (alarm in 0..2) && (engine in 0..3) && (auto in 0..2)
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
        when (door) {
            1 -> parts.add("Cửa đóng")
            2 -> parts.add("Cửa mở")
        }
        when (alarm) {
            1 -> parts.add("Chống trộm tắt")
            2 -> parts.add("Chống trộm bật")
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
        if (openDist > 0 || closeDist > 0) {
            parts.add("KC mở=$openDist/khóa=$closeDist")
        }
        return if (parts.isEmpty()) "Trạng thái đầy đủ" else "Trạng thái: ${parts.joinToString(" | ")}"
    }

    private fun describeKeepAlive(data: ByteArray): String {
        val seq = data.getOrNull(2)?.toInt()?.and(0xFF)
        return if (seq != null && data.size >= 4 && data[2] == data[3]) {
            "Nhịp tim / Keep-alive (seq=$seq)"
        } else {
            "Nhịp tim / Keep-alive 0xA9"
        }
    }

    private fun bytesToUint32(b0: Byte, b1: Byte, b2: Byte, b3: Byte): Long {
        return ((b0.toLong() and 0xFF) shl 24) or
            ((b1.toLong() and 0xFF) shl 16) or
            ((b2.toLong() and 0xFF) shl 8) or
            (b3.toLong() and 0xFF)
    }
}
