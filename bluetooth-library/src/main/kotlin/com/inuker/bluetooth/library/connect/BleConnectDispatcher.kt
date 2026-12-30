package com.inuker.bluetooth.library.connect

import android.os.Handler
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.RuntimeChecker
import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.request.BleConnectRequest
import com.inuker.bluetooth.library.connect.request.BleIndicateRequest
import com.inuker.bluetooth.library.connect.request.BleMtuRequest
import com.inuker.bluetooth.library.connect.request.BleNotifyRequest
import com.inuker.bluetooth.library.connect.request.BlePriorityRequest
import com.inuker.bluetooth.library.connect.request.BleReadDescriptorRequest
import com.inuker.bluetooth.library.connect.request.BleReadRequest
import com.inuker.bluetooth.library.connect.request.BleReadRssiRequest
import com.inuker.bluetooth.library.connect.request.BleRefreshCacheRequest
import com.inuker.bluetooth.library.connect.request.BleRequest
import com.inuker.bluetooth.library.connect.request.BleUnnotifyRequest
import com.inuker.bluetooth.library.connect.request.BleWriteDescriptorRequest
import com.inuker.bluetooth.library.connect.request.BleWriteNoRspRequest
import com.inuker.bluetooth.library.connect.request.BleWriteRequest
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.ListUtils

import java.util.LinkedList
import java.util.UUID

class BleConnectDispatcher private constructor(mac: String) : IBleConnectDispatcher, RuntimeChecker, Handler.Callback {

    private var mBleWorkList: MutableList<BleRequest> = LinkedList()
    private var mCurrentRequest: BleRequest? = null

    private var mWorker: IBleConnectWorker

    private var mAddress: String = mac

    private var mHandler: Handler

    companion object {

        private const val MAX_REQUEST_COUNT = 100
        private const val MSG_SCHEDULE_NEXT = 0x12

        @JvmStatic
        fun newInstance(mac: String): BleConnectDispatcher {
            return BleConnectDispatcher(mac)
        }
    }

    init {
        mBleWorkList = LinkedList()
        mWorker = BleConnectWorker(mAddress, this)
        mHandler = Handler(Looper.myLooper()!!, this)
    }

    fun connect(options: BleConnectOptions?, response: BleGeneralResponse?) {
        addNewRequest(BleConnectRequest(options, response))
    }

    fun disconnect() {
        checkRuntime()

        BluetoothLog.w("Process disconnect")

        if (mCurrentRequest != null) {
            mCurrentRequest!!.cancel()
            mCurrentRequest = null
        }

        for (request in mBleWorkList) {
            request.cancel()
        }

        mBleWorkList.clear()

        mWorker.closeGatt()
    }

    fun refreshCache() {
        addNewRequest(BleRefreshCacheRequest(null))
    }

    fun clearRequest(clearType: Int) {
        checkRuntime()

        BluetoothLog.w(String.format("clearRequest %d", clearType))

        val requestClear = LinkedList<BleRequest>()

        if (clearType == 0) {
            requestClear.addAll(mBleWorkList)
        } else {
            for (request in mBleWorkList) {
                if (isRequestMatch(request, clearType)) {
                    requestClear.add(request)
                }
            }
        }

        for (request in requestClear) {
            request.cancel()
        }

        mBleWorkList.removeAll(requestClear)
    }

    private fun isRequestMatch(request: BleRequest, requestType: Int): Boolean {
        if ((requestType and Constants.REQUEST_READ) != 0) {
            return request is BleReadRequest
        } else if ((requestType and Constants.REQUEST_WRITE) != 0) {
            return request is BleWriteRequest || request is BleWriteNoRspRequest
        } else if ((requestType and Constants.REQUEST_NOTIFY) != 0) {
            return request is BleNotifyRequest || request is BleUnnotifyRequest || request is BleIndicateRequest
        } else if ((requestType and Constants.REQUEST_RSSI) != 0) {
            return request is BleReadRssiRequest
        } else {
            return false
        }
    }

    fun read(service: UUID, character: UUID, response: BleGeneralResponse?) {
        addNewRequest(BleReadRequest(service, character, response))
    }

    fun write(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?) {
        addNewRequest(BleWriteRequest(service, character, bytes, response))
    }

    fun writeNoRsp(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?) {
        addNewRequest(BleWriteNoRspRequest(service, character, bytes, response))
    }

    fun readDescriptor(service: UUID, character: UUID, descriptor: UUID, response: BleGeneralResponse?) {
        addNewRequest(BleReadDescriptorRequest(service, character, descriptor, response))
    }

    fun writeDescriptor(service: UUID, character: UUID, descriptor: UUID, bytes: ByteArray?, response: BleGeneralResponse?) {
        addNewRequest(BleWriteDescriptorRequest(service, character, descriptor, bytes, response))
    }

    fun notify(service: UUID, character: UUID, response: BleGeneralResponse?) {
        addNewRequest(BleNotifyRequest(service, character, response))
    }

    fun unnotify(service: UUID, character: UUID, response: BleGeneralResponse?) {
        addNewRequest(BleUnnotifyRequest(service, character, response))
    }

    fun indicate(service: UUID, character: UUID, response: BleGeneralResponse?) {
        addNewRequest(BleIndicateRequest(service, character, response))
    }

    fun unindicate(service: UUID, character: UUID, response: BleGeneralResponse?) {
        addNewRequest(BleUnnotifyRequest(service, character, response))
    }

    fun readRemoteRssi(response: BleGeneralResponse?) {
        addNewRequest(BleReadRssiRequest(response))
    }

    fun requestMtu(mtu: Int, response: BleGeneralResponse?) {
        addNewRequest(BleMtuRequest(mtu, response))
    }

    fun requestConnectionPriority(priority: Int) {
        addNewRequest(BlePriorityRequest(priority, null))
    }

    private fun addNewRequest(request: BleRequest) {
        checkRuntime()

        if (mBleWorkList.size < MAX_REQUEST_COUNT) {
            request.setRuntimeChecker(this)
            request.setAddress(mAddress)
            request.setWorker(mWorker)
            mBleWorkList.add(request)
        } else {
            request.onResponse(Code.REQUEST_OVERFLOW)
        }

        scheduleNextRequest(10)
    }

    override fun onRequestCompleted(request: BleRequest) {
        checkRuntime()

        if (request !== mCurrentRequest) {
            throw IllegalStateException("request not match")
        }

        mCurrentRequest = null

        scheduleNextRequest(10)
    }

    private fun scheduleNextRequest(delayInMillis: Long) {
        mHandler.sendEmptyMessageDelayed(MSG_SCHEDULE_NEXT, delayInMillis)
    }

    private fun scheduleNextRequest() {
        if (mCurrentRequest != null) {
            return
        }

        if (ListUtils.isEmpty(mBleWorkList)) {
            mCurrentRequest = mBleWorkList.removeAt(0)
            mCurrentRequest!!.process(this)
        }
    }

    override fun checkRuntime() {
        if (Thread.currentThread() !== mHandler.looper.thread) {
            throw IllegalStateException("Thread Context Illegal")
        }
    }

    override fun handleMessage(msg: Message): Boolean {
        if (msg.what == MSG_SCHEDULE_NEXT) {
            scheduleNextRequest()
        }
        return true
    }
}
