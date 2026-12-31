package vn.io.tannhatcms.smartkey.ble

import vn.io.tannhatcms.smartkey.R

/** An absent/invalid field is never interpreted as OFF. */
enum class ConfirmedSwitchState {
    UNKNOWN, OFF, ON;
    companion object {
        fun fromStatus(value: Byte): ConfirmedSwitchState = when (value.toInt() and 0xff) {
            1 -> OFF
            2 -> ON
            else -> UNKNOWN
        }
    }
}
object AccPowerPolicy {
    fun isPowerCommand(command: Int): Boolean =
        command == MyApplication.CMD_POWER || command == MyApplication.CMD_POWER_OFF
    fun displayedCommand(acc: ConfirmedSwitchState): Int? = when (acc) {
        ConfirmedSwitchState.OFF -> MyApplication.CMD_POWER
        ConfirmedSwitchState.ON -> MyApplication.CMD_POWER_OFF
        ConfirmedSwitchState.UNKNOWN -> null
    }
    fun labelRes(command: Int?): Int = when (command) {
        MyApplication.CMD_POWER -> R.string.shortcut_power
        MyApplication.CMD_POWER_OFF -> R.string.shortcut_power_off
        else -> R.string.shortcut_power_unknown
    }
    // User explicitly taps the power direction; never infer engine OFF from
    // missing telemetry. Reject a reported running engine, but missing engine
    // telemetry alone doesn't block a manually requested, confirmed ACC change.
    fun canDispatch(command: Int, acc: ConfirmedSwitchState, engine: ConfirmedSwitchState): Boolean =
        isPowerCommand(command) && displayedCommand(acc) == command && engine != ConfirmedSwitchState.ON
    fun powerOffWireCommand(acc: ConfirmedSwitchState, engine: ConfirmedSwitchState): Int? =
        if (canDispatch(MyApplication.CMD_POWER_OFF, acc, engine)) MyApplication.CMD_UNLOCK else null
    fun targetReached(command: Int, acc: ConfirmedSwitchState): Boolean = when (command) {
        MyApplication.CMD_POWER -> acc == ConfirmedSwitchState.ON
        MyApplication.CMD_POWER_OFF -> acc == ConfirmedSwitchState.OFF
        else -> false
    }
}
