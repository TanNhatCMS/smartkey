package com.inuker.bluetooth.library.search.le

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.bluetooth.BluetoothAdapter.LeScanCallback
import android.os.Build

import com.inuker.bluetooth.library.search.BluetoothSearcher
import com.inuker.bluetooth.library.search.SearchResult
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils

/**
 * @author dingjikenbo
 */
class BluetoothLESearcher private constructor() : BluetoothSearcher() {

    init {
        mBluetoothAdapter = BluetoothUtils.getBluetoothAdapter()
    }

    @SuppressLint("MissingPermission")
    @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR2)
    @Suppress("DEPRECATION")
    override fun startScanBluetooth(response: BluetoothSearchResponse) {
        super.startScanBluetooth(response)

        mBluetoothAdapter!!.startLeScan(mLeScanCallback)
    }

    @SuppressLint("MissingPermission")
    @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR2)
    @Suppress("DEPRECATION")
    override fun stopScanBluetooth() {
        try {
            mBluetoothAdapter!!.stopLeScan(mLeScanCallback)
        } catch (e: Exception) {
            BluetoothLog.e(e)
        }

        super.stopScanBluetooth()
    }

    @SuppressLint("MissingPermission")
    @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR2)
    @Suppress("DEPRECATION")
    override fun cancelScanBluetooth() {
        mBluetoothAdapter!!.stopLeScan(mLeScanCallback)
        super.cancelScanBluetooth()
    }

    private val mLeScanCallback = LeScanCallback { device, rssi, scanRecord ->
        notifyDeviceFounded(SearchResult(device, rssi, scanRecord))
    }

    companion object {
        @JvmStatic
        fun getInstance(): BluetoothLESearcher {
            return BluetoothLESearcherHolder.instance
        }
    }

    private class BluetoothLESearcherHolder {
        companion object {
            val instance: BluetoothLESearcher = BluetoothLESearcher()
        }
    }
}
