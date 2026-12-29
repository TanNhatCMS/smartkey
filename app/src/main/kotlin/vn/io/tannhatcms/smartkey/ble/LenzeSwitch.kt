package vn.io.tannhatcms.smartkey.ble

/** Device state model (lock, ACC, door, arm, engine, auto distances). */
class LenzeSwitch {
    var isLocked: Boolean = true
    var currentPassword: Int = 123456
    var isAutoOpenAndClose: Boolean = false
    var autoOpenDistance: Int = 3
    var isAccIsOn: Boolean = false
    var isCarDoorIsopen: Boolean = false
    var isShefang: Boolean = false
    var isCarWoring: Boolean = false
    var autoCloseDistance: Int = 5
    var deviceVoltage: Float = 12.3f
    var deviceMac: String? = null
    var bleConnected: Boolean? = false
}
