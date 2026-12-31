package com.inuker.bluetooth.library.connect

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.ArrayDeque

@RunWith(AndroidJUnit4::class)
class GattCallbackDispatcherTest {
    // Same logical device, distinct connection handle.
    private data class FakeGatt(val device: String)

    private class Fixture {
        val pending = ArrayDeque<() -> Unit>()
        var current: FakeGatt? = null
        val dispatcher = GattCallbackDispatcher<FakeGatt>(
            enqueue = { pending.addLast(it) },
            currentGatt = { current }
        )
        val delivered = mutableListOf<String>()

        fun post(origin: FakeGatt, event: String) {
            dispatcher.dispatch(origin) { delivered.add(event) }
        }

        fun drain() {
            while (pending.isNotEmpty()) {
                pending.removeFirst()()
            }
        }
    }

    @Test
    fun activeHandleAcceptedEvenWhenCallbackWasQueuedBeforeOpenCompleted() {
        val f = Fixture()
        val gatt = FakeGatt("device")
        f.post(gatt, "active")
        f.current = gatt
        f.drain()
        assertEquals(listOf("active"), f.delivered)
    }

    @Test
    fun queuedOldHandleRejectedAfterSameDeviceReconnect() {
        val f = Fixture()
        val old = FakeGatt("device")
        val new = FakeGatt("device")
        f.current = old
        f.post(old, "old")
        f.current = new
        f.post(new, "new")
        f.drain()
        assertEquals(listOf("new"), f.delivered)
    }

    @Test
    fun lateCallbacksFromClosedHandlesRejected() {
        val f = Fixture()
        val old = FakeGatt("device")
        val new = FakeGatt("device")
        f.current = null
        f.post(old, "closed")
        f.drain()
        f.current = new
        f.post(old, "late")
        f.post(new, "active")
        f.drain()
        assertEquals(listOf("active"), f.delivered)
    }
}
