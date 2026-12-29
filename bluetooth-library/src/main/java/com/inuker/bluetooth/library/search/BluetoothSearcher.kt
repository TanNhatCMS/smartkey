package com.inuker.bluetooth.library.search

import android.bluetooth.BluetoothAdapter

import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.search.classic.BluetoothClassicSearcher
import com.inuker.bluetooth.library.search.le.BluetoothLESearcher
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse

open class BluetoothSearcher {

    protected var mBluetoothAdapter: BluetoothAdapter? = null
    protected var mSearchResponse: BluetoothSearchResponse? = null

    open fun startScanBluetooth(callback: BluetoothSearchResponse) {
        mSearchResponse = callback
        notifySearchStarted()
    }

    open fun stopScanBluetooth() {
        notifySearchStopped()
        mSearchResponse = null
    }

    open fun cancelScanBluetooth() {
        notifySearchCanceled()
        mSearchResponse = null
    }

    private fun notifySearchStarted() {
        mSearchResponse?.onSearchStarted()
    }

    protected fun notifyDeviceFounded(device: SearchResult) {
        mSearchResponse?.onDeviceFounded(device)
    }

    private fun notifySearchStopped() {
        mSearchResponse?.onSearchStopped()
    }

    private fun notifySearchCanceled() {
        mSearchResponse?.onSearchCanceled()
    }

    companion object {
        @JvmStatic
        fun newInstance(type: Int): BluetoothSearcher {
            return when (type) {
                Constants.SEARCH_TYPE_CLASSIC -> BluetoothClassicSearcher.getInstance()
                Constants.SEARCH_TYPE_BLE -> BluetoothLESearcher.getInstance()
                else -> throw IllegalStateException(String.format(
                    "unknown search type %d", type))
            }
        }
    }
}
