package com.inuker.bluetooth.library.receiver

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.receiver.listener.BluetoothReceiverListener
import com.inuker.bluetooth.library.utils.BluetoothUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Uses a recording Context, so no Bluetooth hardware or real broadcast is exercised. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class BluetoothReceiverRoutingTest {
    private class RecordingContext(base: Context) : ContextWrapper(base) {
        data class Registration(
            val receiver: BroadcastReceiver?,
            val filter: IntentFilter,
            val flags: Int
        )

        val registrations = mutableListOf<Registration>()
        var sent: Intent? = null

        override fun registerReceiver(
            receiver: BroadcastReceiver?,
            filter: IntentFilter,
            broadcastPermission: String?,
            scheduler: Handler?,
            flags: Int
        ): Intent? {
            registrations.add(Registration(receiver, filter, flags))
            return null
        }

        override fun sendBroadcast(intent: Intent) {
            sent = Intent(intent)
        }
    }

    @Test
    fun systemAndLibraryEventsUseSeparateRegistrations() {
        val context = RecordingContext(InstrumentationRegistry.getInstrumentation().targetContext)
        BluetoothReceiver(context)

        assertEquals(2, context.registrations.size)
        val system = context.registrations.single { it.flags == ContextCompat.RECEIVER_EXPORTED }
        val internal = context.registrations.single { it.flags == ContextCompat.RECEIVER_NOT_EXPORTED }

        assertNotSame(system.receiver, internal.receiver)
        assertEquals(2, system.filter.countActions())
        assertTrue(system.filter.hasAction(BluetoothAdapter.ACTION_STATE_CHANGED))
        assertTrue(system.filter.hasAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
        assertFalse(system.filter.hasAction(Constants.ACTION_CHARACTER_CHANGED))
        assertFalse(system.filter.hasAction(Constants.ACTION_CONNECT_STATUS_CHANGED))

        assertEquals(2, internal.filter.countActions())
        assertTrue(internal.filter.hasAction(Constants.ACTION_CHARACTER_CHANGED))
        assertTrue(internal.filter.hasAction(Constants.ACTION_CONNECT_STATUS_CHANGED))
        assertFalse(internal.filter.hasAction(BluetoothAdapter.ACTION_STATE_CHANGED))
        assertFalse(internal.filter.hasAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
    }

    @Test
    fun internalEventTargetsOnlyHostPackageWithoutMutatingCallerIntent() {
        val context = RecordingContext(InstrumentationRegistry.getInstrumentation().targetContext)
        val event = Intent(Constants.ACTION_CONNECT_STATUS_CHANGED)

        BluetoothUtils.sendInternalBroadcast(event, context)

        assertNull(event.`package`)
        assertEquals(context.packageName, context.sent?.`package`)
        assertEquals(event.action, context.sent?.action)
    }

    @Test
    fun actionMatcherOnlyAcceptsItsOwnNonEmptyActions() {
        val dispatcher = object : IReceiverDispatcher {
            override fun getListeners(clazz: Class<*>): List<BluetoothReceiverListener> = emptyList()
        }
        val receiver = BluetoothStateReceiver.newInstance(dispatcher)

        assertTrue(receiver.containsAction(BluetoothAdapter.ACTION_STATE_CHANGED))
        assertFalse(receiver.containsAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
        assertFalse(receiver.containsAction(null))
        assertFalse(receiver.containsAction(""))
    }
}
