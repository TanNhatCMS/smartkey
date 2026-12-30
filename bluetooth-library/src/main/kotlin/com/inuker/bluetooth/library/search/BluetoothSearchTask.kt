package com.inuker.bluetooth.library.search

import android.os.Handler
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse

class BluetoothSearchTask(task: SearchTask) : Handler.Callback {

    private var searchType: Int = 0

    private var searchDuration: Int = 0

    private var mBluetoothSearcher: BluetoothSearcher? = null

    private val mHandler: Handler

    init {
        setSearchType(task.getSearchType())
        setSearchDuration(task.getSearchDuration())
        mHandler = Handler(Looper.myLooper()!!, this)
    }

    fun setSearchType(searchType: Int) {
        this.searchType = searchType
    }

    fun setSearchDuration(searchDuration: Int) {
        this.searchDuration = searchDuration
    }

    fun isBluetoothLeSearch(): Boolean {
        return searchType == Constants.SEARCH_TYPE_BLE
    }

    fun isBluetoothClassicSearch(): Boolean {
        return searchType == Constants.SEARCH_TYPE_CLASSIC
    }

    private fun getBluetoothSearcher(): BluetoothSearcher {
        if (mBluetoothSearcher == null) {
            mBluetoothSearcher = BluetoothSearcher.newInstance(searchType)
        }
        return mBluetoothSearcher!!
    }

    fun start(response: BluetoothSearchResponse) {
        getBluetoothSearcher().startScanBluetooth(response)
        mHandler.sendEmptyMessageDelayed(MSG_SEARCH_TIMEOUT, searchDuration.toLong())
    }

    fun cancel() {
        mHandler.removeCallbacksAndMessages(null)
        getBluetoothSearcher().cancelScanBluetooth()
    }

    override fun toString(): String {
        val type: String
        if (isBluetoothLeSearch()) {
            type = "Ble"
        } else if (isBluetoothClassicSearch()) {
            type = "classic"
        } else {
            type = "unknown"
        }
        if (searchDuration >= 1000) {
            return String.format("%s search (%ds)", type, searchDuration / 1000)
        } else {
            return String.format("%s search (%.1fs)", type, 1.0 * searchDuration / 1000)
        }
    }

    override fun handleMessage(msg: Message): Boolean {
        if (msg.what == MSG_SEARCH_TIMEOUT) {
            getBluetoothSearcher().stopScanBluetooth()
        }
        return true
    }

    companion object {
        private const val MSG_SEARCH_TIMEOUT = 0x22
    }
}
