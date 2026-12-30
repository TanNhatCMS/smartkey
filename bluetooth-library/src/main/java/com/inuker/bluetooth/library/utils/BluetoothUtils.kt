package com.inuker.bluetooth.library.utils

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.inuker.bluetooth.library.BluetoothContext
import com.inuker.bluetooth.library.Constants
import java.util.ArrayList

class BluetoothUtils {

    companion object {

        private var mBluetoothManager: BluetoothManager? = null
        private var mBluetoothAdapter: BluetoothAdapter? = null

        private var mHandler: Handler? = null

        @JvmStatic
        fun getContext(): Context? {
            return BluetoothContext.get()
        }

        @JvmStatic
        private fun getHandler(): Handler {
            if (mHandler == null) {
                mHandler = Handler(Looper.getMainLooper())
            }
            return mHandler!!
        }

        @JvmStatic
        fun post(runnable: Runnable) {
            getHandler().post(runnable)
        }

        @JvmStatic
        fun registerReceiver(receiver: BroadcastReceiver, filter: IntentFilter) {
            registerGlobalReceiver(receiver, filter)
        }

        @JvmStatic
        private fun registerGlobalReceiver(receiver: BroadcastReceiver, filter: IntentFilter) {
            // RECEIVER_EXPORTED: the library receives system Bluetooth broadcasts
            // and broadcasts sent from its own service; required on Android 14+
            // (targetSdk 34+), ContextCompat back-ports the flag to older APIs.
            ContextCompat.registerReceiver(getContext()!!, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }

        @JvmStatic
        fun unregisterReceiver(receiver: BroadcastReceiver) {
            unregisterGlobalReceiver(receiver)
        }

        @JvmStatic
        private fun unregisterGlobalReceiver(receiver: BroadcastReceiver) {
            getContext()!!.unregisterReceiver(receiver)
        }

        @JvmStatic
        fun sendBroadcast(intent: Intent) {
            sendGlobalBroadcast(intent)
        }

        @JvmStatic
        fun sendBroadcast(action: String) {
            sendGlobalBroadcast(Intent(action))
        }

        @JvmStatic
        private fun sendGlobalBroadcast(intent: Intent) {
            getContext()!!.sendBroadcast(intent)
        }

        @JvmStatic
        fun isBleSupported(): Boolean {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2
                    && getContext() != null
                    && getContext()!!.packageManager.hasSystemFeature(
                    PackageManager.FEATURE_BLUETOOTH_LE)
        }

        @JvmStatic
        fun isBluetoothEnabled(): Boolean {
            return getBluetoothState() == BluetoothAdapter.STATE_ON
        }

        @JvmStatic
        fun getBluetoothState(): Int {
            val adapter = getBluetoothAdapter()
            return if (adapter != null) adapter.state else 0
        }

        @SuppressLint("MissingPermission")
        @JvmStatic
        @Suppress("DEPRECATION")
        fun openBluetooth(): Boolean {
            val adapter = getBluetoothAdapter()
            if (adapter != null) {
                return adapter.enable()
            }
            return false
        }

        @SuppressLint("MissingPermission")
        @JvmStatic
        @Suppress("DEPRECATION")
        fun closeBluetooth(): Boolean {
            val adapter = getBluetoothAdapter()
            if (adapter != null) {
                return adapter.disable()
            }
            return false
        }

        @JvmStatic
        fun getBluetoothManager(): BluetoothManager? {
            if (isBleSupported()) {
                if (mBluetoothManager == null) {
                    mBluetoothManager = getContext()!!
                            .getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?
                }
                return mBluetoothManager
            }
            return null
        }

        @JvmStatic
        fun getBluetoothAdapter(): BluetoothAdapter? {
            if (mBluetoothAdapter == null) {
                mBluetoothAdapter = getBluetoothManager()?.adapter
            }
            return mBluetoothAdapter
        }

        @JvmStatic
        fun getRemoteDevice(mac: String?): BluetoothDevice? {
            if (!TextUtils.isEmpty(mac)) {
                val adapter = getBluetoothAdapter()
                if (adapter != null) {
                    return adapter.getRemoteDevice(mac)
                }
            }
            return null
        }

        @SuppressLint("MissingPermission")
        @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR2)
        @JvmStatic
        fun getConnectedBluetoothLeDevices(): List<BluetoothDevice> {
            val devices: MutableList<BluetoothDevice> = ArrayList()

            val manager = getBluetoothManager()

            if (manager != null) {
                devices.addAll(manager.getConnectedDevices(BluetoothProfile.GATT))
            }

            return devices
        }

        @SuppressLint("MissingPermission")
        @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR2)
        @JvmStatic
        fun getConnectStatus(mac: String?): Int {
            val manager = getBluetoothManager()
            if (manager != null) {
                try {
                    val device = getRemoteDevice(mac)
                    return manager.getConnectionState(device, BluetoothProfile.GATT)
                } catch (e: Throwable) {
                    BluetoothLog.e(e)
                }
            }
            return Constants.STATUS_UNKNOWN
        }

        @SuppressLint("MissingPermission")
        @JvmStatic
        fun getBondState(mac: String?): Int {
            val manager = getBluetoothManager()
            if (manager != null) {
                try {
                    val device = getRemoteDevice(mac)
                    return device!!.bondState
                } catch (e: Throwable) {
                    BluetoothLog.e(e)
                }
            }
            return BluetoothDevice.BOND_NONE
        }

        @JvmStatic
        fun getBondedBluetoothClassicDevices(): List<BluetoothDevice> {
            val adapter = getBluetoothAdapter()
            val devices: MutableList<BluetoothDevice> = ArrayList()
            if (adapter != null) {
                @SuppressLint("MissingPermission") val sets = adapter.bondedDevices
                if (sets != null) {
                    devices.addAll(sets)
                }
            }
            return devices
        }

        @SuppressLint("MissingPermission")
        @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR2)
        @JvmStatic
        fun isDeviceConnected(mac: String?): Boolean {
            if (!TextUtils.isEmpty(mac) && isBleSupported()) {
                val device = getBluetoothAdapter()!!.getRemoteDevice(mac)
                return getBluetoothManager()!!.getConnectionState(device, BluetoothProfile.GATT) == BluetoothProfile.STATE_CONNECTED
            }
            return false
        }

        @JvmStatic
        fun checkMainThread(): Boolean {
            return Looper.myLooper() == Looper.getMainLooper()
        }

        @JvmStatic
        fun refreshGattCache(gatt: BluetoothGatt?): Boolean {
            var result = false
            try {
                if (gatt != null) {
                    val refresh = BluetoothGatt::class.java.getMethod("refresh")
                    if (refresh != null) {
                        refresh.isAccessible = true
                        result = refresh.invoke(gatt) as Boolean
                    }
                }
            } catch (e: Exception) {
                BluetoothLog.e(e)
            }

            BluetoothLog.v(String.format("refreshDeviceCache return %b", result))

            return result
        }
    }
}
