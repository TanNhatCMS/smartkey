package vn.io.tannhatcms.smartkey

import vn.io.tannhatcms.smartkey.ble.MyApplication

/**
 * A one-shot, in-memory authorization for one specific device and command.
 * The entry point supplies current device and policy state again after any UI
 * or authentication delay. A cancelled or consumed request cannot be reused.
 */
internal class QuickActionAuthorization(
    private val command: Int,
    private val targetMac: String,
    private val initiallyBiometricEnabled: Boolean
) {
    private var confirmed = false
    private var biometricAuthenticated = false
    private var consumed = false

    fun confirm() {
        if (!consumed) confirmed = true
    }

    fun authenticate() {
        if (confirmed && !consumed) biometricAuthenticated = true
    }

    fun cancel() {
        consumed = true
    }

    fun requiresBiometric(currentlyEnabled: Boolean): Boolean =
        (initiallyBiometricEnabled || currentlyEnabled) &&
            (command == MyApplication.CMD_ENGINE || command == MyApplication.CMD_POWER)

    fun consume(
        currentMac: String,
        unlocked: Boolean,
        connected: Boolean,
        currentlyBiometricEnabled: Boolean,
        sameSession: Boolean
    ): Boolean {
        if (consumed) return false
        consumed = true
        return command in MyApplication.CMD_UNLOCK..MyApplication.CMD_ENGINE &&
            confirmed && targetMac.isNotBlank() && targetMac == currentMac &&
            unlocked && connected && sameSession &&
            (!requiresBiometric(currentlyBiometricEnabled) || biometricAuthenticated)
    }
}
