package vn.io.tannhatcms.smartkey.ble

/**
 * Connection identity. A MAC alone is insufficient because callbacks can
 * outlive a profile switch or reconnect to the same device.
 *
 * Mutation is confined to the main looper; readers can observe current.
 */
class BleSession {
    data class Token internal constructor(val mac: String, val generation: Long)

    private var sequence = 0L

    @Volatile
    var current: Token? = null
        private set

    fun begin(mac: String): Token {
        require(mac.isNotEmpty())
        return Token(mac, ++sequence).also { current = it }
    }

    fun invalidate() {
        current = null
    }

    fun isCurrent(token: Token, selectedMac: String): Boolean =
        token == current && token.mac == selectedMac
}
