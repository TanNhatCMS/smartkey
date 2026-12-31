package com.inuker.bluetooth.library.connect

/**
 * A callback's originating GATT must still be the active handle when its queued work runs.
 * The current handle is read only on the serial worker, never from the Bluetooth callback thread.
 */
internal class GattCallbackDispatcher<T : Any>(
    private val enqueue: (() -> Unit) -> Unit,
    private val currentGatt: () -> T?
) {
    fun dispatch(origin: T, callback: () -> Unit) {
        enqueue {
            if (currentGatt() === origin) {
                callback()
            }
        }
    }
}
