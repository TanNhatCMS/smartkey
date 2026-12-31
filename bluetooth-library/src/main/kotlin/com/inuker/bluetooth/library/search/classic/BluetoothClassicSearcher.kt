package com.inuker.bluetooth.library.search.classic

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

import androidx.core.content.IntentCompat
import com.inuker.bluetooth.library.search.BluetoothSearcher
import com.inuker.bluetooth.library.search.SearchResult
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
import com.inuker.bluetooth.library.utils.BluetoothUtils

/**
 * @author dingjikenbo
 */
@SuppressLint("MissingPermission")
class BluetoothClassicSearcher private constructor() : BluetoothSearcher() {

    private var mReceiver: BluetoothSearchReceiver? = null

    init {
        mBluetoothAdapter = BluetoothUtils.getBluetoothAdapter()
    }

    override fun startScanBluetooth(callback: BluetoothSearchResponse) {
        super.startScanBluetooth(callback)
        registerReceiver()
        if (mBluetoothAdapter!!.isDiscovering()) {
            mBluetoothAdapter!!.cancelDiscovery()
        }
        mBluetoothAdapter!!.startDiscovery()
    }

    override fun stopScanBluetooth() {
        unregisterReceiver()
        if (mBluetoothAdapter!!.isDiscovering()) {
            mBluetoothAdapter!!.cancelDiscovery()
        }
        super.stopScanBluetooth()
    }

    override fun cancelScanBluetooth() {
        unregisterReceiver()
        if (mBluetoothAdapter!!.isDiscovering()) {
            mBluetoothAdapter!!.cancelDiscovery()
        }
        super.cancelScanBluetooth()
    }

    private fun registerReceiver() {
        if (mReceiver == null) {
            mReceiver = BluetoothSearchReceiver()
            val intentFilter = IntentFilter()
            intentFilter.addAction(BluetoothDevice.ACTION_FOUND)
            BluetoothUtils.registerSystemReceiver(mReceiver!!, intentFilter)
        }
    }

    private fun unregisterReceiver() {
        if (mReceiver != null) {
            BluetoothUtils.unregisterReceiver(mReceiver!!)
            mReceiver = null
        }
    }

    companion object {
        @JvmStatic
        fun getInstance(): BluetoothClassicSearcher {
            return BluetoothClassicSearcherHolder.instance
        }
    }

    private class BluetoothClassicSearcherHolder {
        companion object {
            val instance: BluetoothClassicSearcher = BluetoothClassicSearcher()
        }
    }

    private inner class BluetoothSearchReceiver : BroadcastReceiver() {

        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            if (BluetoothDevice.ACTION_FOUND == action) {
                val device: BluetoothDevice? = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, 0.toShort())
                val result = SearchResult(device, rssi.toInt(), null)
                notifyDeviceFounded(result)
            }
        }
    }
}
