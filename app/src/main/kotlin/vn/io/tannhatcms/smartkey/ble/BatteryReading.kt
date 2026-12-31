package vn.io.tannhatcms.smartkey.ble

/** Voltage and capacity can be reported independently. A reported 0% can be
 * meaningful; an all-zero proprietary frame has no usable reading. */
internal data class BatteryReading(val voltage: String? = null, val level: Int? = null) {
    val hasReading: Boolean get() = voltage != null || level != null

    fun merge(sample: BatteryReading): BatteryReading = BatteryReading(
        voltage = sample.voltage ?: voltage,
        level = sample.level ?: level
    )

    companion object {
        fun fromStandard(value: ByteArray?): BatteryReading? {
            if (value == null || value.size != 1) return null
            val level = value[0].toInt() and 0xFF
            return if (level in 0..100) BatteryReading(level = level) else null
        }

        fun fromProprietary(value: ByteArray): BatteryReading? {
            if (value.size < 5 || value[0] != (-79).toByte() || value[1] != 3.toByte()) return null
            val whole = value[2].toInt() and 0xFF
            val decimal = value[3].toInt() and 0xFF
            val rawLevel = value[4].toInt() and 0xFF
            if (whole == 0 && decimal == 0 && rawLevel == 0) return null
            val voltage = if (whole != 0 || decimal != 0) "$whole.$decimal" else null
            val level = rawLevel.takeIf { it in 0..100 }
            return BatteryReading(voltage, level).takeIf { it.hasReading }
        }
    }
}
