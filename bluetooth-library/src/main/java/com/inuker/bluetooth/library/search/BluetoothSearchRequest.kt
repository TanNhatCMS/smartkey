package com.inuker.bluetooth.library.search

import android.bluetooth.BluetoothDevice
import android.os.Handler
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils

class BluetoothSearchRequest(request: SearchRequest) : Handler.Callback {

    private val mSearchTaskList: MutableList<BluetoothSearchTask> = ArrayList()
    private var mSearchResponse: BluetoothSearchResponse? = null

    private var mCurrentTask: BluetoothSearchTask? = null

    private val mHandler: Handler

    init {
        for (task in request.getTasks()!!) {
            mSearchTaskList.add(BluetoothSearchTask(task))
        }

        mHandler = Handler(Looper.myLooper()!!, this)
    }

    fun setSearchResponse(response: BluetoothSearchResponse) {
        mSearchResponse = response
    }

    fun start() {
        mSearchResponse?.onSearchStarted()

        notifyConnectedBluetoothDevices()

        mHandler.sendEmptyMessageDelayed(MSG_START_SEARCH, SCAN_INTERVAL.toLong())
    }

    override fun handleMessage(msg: Message): Boolean {
        when (msg.what) {
            MSG_START_SEARCH -> scheduleNewSearchTask()

            MSG_DEVICE_FOUND -> {
                val device = msg.obj as SearchResult
                mSearchResponse?.onDeviceFounded(device)
            }
        }
        return true
    }

    private fun scheduleNewSearchTask() {
        if (mSearchTaskList.size > 0) {
            mCurrentTask = mSearchTaskList.removeAt(0)
            mCurrentTask!!.start(BluetoothSearchTaskResponse(mCurrentTask!!))
        } else {
            mCurrentTask = null

            mSearchResponse?.onSearchStopped()
        }
    }

    fun cancel() {
        if (mCurrentTask != null) {
            mCurrentTask!!.cancel()
            mCurrentTask = null
        }

        mSearchTaskList.clear()

        mSearchResponse?.onSearchCanceled()

        mSearchResponse = null
    }

    private fun notifyConnectedBluetoothDevices() {
        var hasBleTask = false
        var hasBscTask = false

        for (task in mSearchTaskList) {
            if (task.isBluetoothLeSearch()) {
                hasBleTask = true
            } else if (task.isBluetoothClassicSearch()) {
                hasBscTask = true
            } else {
                throw IllegalArgumentException("unknown search task type!")
            }
        }

        if (hasBleTask) {
            notifyConnectedBluetoothLeDevices()
        }

        if (hasBscTask) {
            notifyBondedBluetoothClassicDevices()
        }
    }

    private fun notifyConnectedBluetoothLeDevices() {
        val devices = BluetoothUtils.getConnectedBluetoothLeDevices()

        for (device in devices) {
            notifyDeviceFounded(SearchResult(device))
        }
    }

    private fun notifyBondedBluetoothClassicDevices() {
        val devices = BluetoothUtils.getBondedBluetoothClassicDevices()

        for (device in devices) {
            notifyDeviceFounded(SearchResult(device))
        }
    }

    private fun notifyDeviceFounded(device: SearchResult) {
        mHandler.obtainMessage(MSG_DEVICE_FOUND, device).sendToTarget()
    }

    override fun toString(): String {
        val sb = StringBuilder()
        for (task in mSearchTaskList) {
            sb.append(task.toString()).append(", ")
        }
        return sb.toString()
    }

    private inner class BluetoothSearchTaskResponse(var task: BluetoothSearchTask) :
        BluetoothSearchResponse {

        override fun onSearchStarted() {
            BluetoothLog.v(String.format("%s onSearchStarted", task))
        }

        override fun onDeviceFounded(device: SearchResult) {
            BluetoothLog.v(String.format("onDeviceFounded %s", device))
            notifyDeviceFounded(device)
        }

        override fun onSearchStopped() {
            BluetoothLog.v(String.format("%s onSearchStopped", task))
            mHandler.sendEmptyMessageDelayed(MSG_START_SEARCH, SCAN_INTERVAL.toLong())
        }

        override fun onSearchCanceled() {
            BluetoothLog.v(String.format("%s onSearchCanceled", task))
        }
    }

    companion object {
        private const val SCAN_INTERVAL = 100

        private const val MSG_START_SEARCH = 0x11
        private const val MSG_DEVICE_FOUND = 0x12
    }
}
