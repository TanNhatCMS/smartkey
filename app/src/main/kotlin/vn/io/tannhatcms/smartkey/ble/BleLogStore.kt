package vn.io.tannhatcms.smartkey.ble

/** Ring buffer of BLE traffic between the app and the lock (TX/RX/SIM). */
object BleLogStore {

    data class Entry(
        val time: Long,
        val dir: String,   // "TX" | "RX" | "SIM"
        val hex: String,
        val note: String
    )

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

    /** Human-readable meaning of a known protocol frame. */
    fun describe(data: ByteArray): String {
        if (data.isEmpty()) return ""
        return when (data[0]) {
            (-91).toByte() -> when (data[2]) {
                1.toByte() -> "Mở khóa (press)"
                2.toByte() -> "Khóa xe (press)"
                3.toByte() -> "Tắt tiếng (press)"
                4.toByte() -> "Tìm xe (press)"
                5.toByte() -> "Lệnh 5"
                6.toByte() -> "Nổ máy (press)"
                7.toByte() -> "Học mã khóa (press)"
                17.toByte() -> "Mở khóa (release)"
                18.toByte() -> "Khóa xe (release)"
                19.toByte() -> "Tắt tiếng (release)"
                20.toByte() -> "Tìm xe (release)"
                22.toByte() -> "Nổ máy (release)"
                23.toByte() -> "Học mã khóa (release)"
                else -> "Lệnh 0x%02X".format(data[2])
            }
            (-95).toByte() -> "Phản hồi đổi mật khẩu"
            (-94).toByte() -> "Phản hồi đổi tên"
            (-93).toByte() -> "Bật/tắt tự động khóa"
            (-92).toByte() -> "Cài khoảng cách tự động"
            (-90).toByte() -> "Trạng thái đầy đủ (khóa/ACC/pin)"
            (-88).toByte() -> "Sai mật khẩu"
            else -> "Dữ liệu 0x%02X".format(data[0])
        }
    }
}
