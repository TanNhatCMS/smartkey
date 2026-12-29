package com.inuker.bluetooth.library.connect.request

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Parcelable

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.RuntimeChecker
import com.inuker.bluetooth.library.connect.IBleConnectDispatcher
import com.inuker.bluetooth.library.connect.IBleConnectWorker
import com.inuker.bluetooth.library.connect.listener.GattResponseListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse
import com.inuker.bluetooth.library.model.BleGattProfile
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils

import java.util.UUID

abstract class BleRequest(response: BleGeneralResponse?) : IBleConnectWorker, IBleRequest, Handler.Callback, GattResponseListener, RuntimeChecker {

    companion object {
        const val MSG_REQUEST_TIMEOUT = 0x20
    }

    protected var mResponse: BleGeneralResponse? = response

    protected var mExtra: Bundle = Bundle()

    protected var mAddress: String? = null

    protected var mDispatcher: IBleConnectDispatcher? = null

    protected var mWorker: IBleConnectWorker? = null

    protected var mHandler: Handler

    protected var mResponseHandler: Handler

    private var mRuntimeChecker: RuntimeChecker? = null

    private var mFinished = false

    protected var mRequestTimeout = false

    init {
        mHandler = Handler(Looper.myLooper()!!, this)
        mResponseHandler = Handler(Looper.getMainLooper())
    }

    fun getAddress(): String? {
        return mAddress
    }

    fun setAddress(address: String?) {
        this.mAddress = address
    }

    fun setWorker(worker: IBleConnectWorker) {
        mWorker = worker
    }

    /**
     * 请求完成回调，要避免多次回调
     *
     * @param code
     */
    fun onResponse(code: Int) {
        // TODO Auto-generated method stub
        if (mFinished) {
            return
        } else {
            mFinished = true
        }

        mResponseHandler.post {
            try {
                val response = mResponse
                if (response != null) {
                    response.onResponse(code, mExtra)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    override fun toString(): String {
        // TODO Auto-generated method stub
        return javaClass.simpleName
    }

    fun putIntExtra(key: String, value: Int) {
        mExtra.putInt(key, value)
    }

    fun getIntExtra(key: String, defaultValue: Int): Int {
        return mExtra.getInt(key, defaultValue)
    }

    fun putByteArray(key: String, bytes: ByteArray?) {
        mExtra.putByteArray(key, bytes)
    }

    fun putParcelable(key: String, `object`: Parcelable?) {
        mExtra.putParcelable(key, `object`)
    }

    fun getExtra(): Bundle {
        return mExtra
    }

    protected fun getStatusText(): String {
        return Constants.getStatusText(getCurrentStatus())
    }

    override fun readDescriptor(service: UUID, characteristic: UUID, descriptor: UUID): Boolean {
        return mWorker!!.readDescriptor(service, characteristic, descriptor)
    }

    override fun writeDescriptor(service: UUID, characteristic: UUID, descriptor: UUID, value: ByteArray?): Boolean {
        return mWorker!!.writeDescriptor(service, characteristic, descriptor, value)
    }

    abstract fun processRequest()

    override fun openGatt(): Boolean {
        return mWorker!!.openGatt()
    }

    override fun discoverService(): Boolean {
        return mWorker!!.discoverService()
    }

    override fun getCurrentStatus(): Int {
        return mWorker!!.getCurrentStatus()
    }

    override fun process(dispatcher: IBleConnectDispatcher) {
        checkRuntime()

        mDispatcher = dispatcher

        BluetoothLog.w(String.format("Process %s, status = %s", javaClass.simpleName, getStatusText()))

        if (!BluetoothUtils.isBleSupported()) {
            onRequestCompleted(Code.BLE_NOT_SUPPORTED)
        } else if (!BluetoothUtils.isBluetoothEnabled()) {
            onRequestCompleted(Code.BLUETOOTH_DISABLED)
        } else {
            try {
                registerGattResponseListener(this)
                processRequest()
            } catch (e: Throwable) {
                BluetoothLog.e(e)
                onRequestCompleted(Code.REQUEST_EXCEPTION)
            }
        }
    }

    protected fun onRequestCompleted(code: Int) {
        checkRuntime()

        log(String.format("request complete: code = %d", code))

        mHandler.removeCallbacksAndMessages(null)
        clearGattResponseListener(this)

        onResponse(code)

        mDispatcher!!.onRequestCompleted(this)
    }

    override fun closeGatt() {
        log("close gatt")
        mWorker!!.closeGatt()
    }

    override fun handleMessage(msg: Message): Boolean {
        if (msg.what == MSG_REQUEST_TIMEOUT) {
            mRequestTimeout = true
            closeGatt()
        }
        return true
    }

    override fun registerGattResponseListener(listener: GattResponseListener?) {
        mWorker!!.registerGattResponseListener(listener)
    }

    override fun clearGattResponseListener(listener: GattResponseListener?) {
        mWorker!!.clearGattResponseListener(listener)
    }

    override fun refreshDeviceCache(): Boolean {
        return mWorker!!.refreshDeviceCache()
    }

    override fun readCharacteristic(service: UUID, characteristic: UUID): Boolean {
        return mWorker!!.readCharacteristic(service, characteristic)
    }

    override fun writeCharacteristic(service: UUID, character: UUID, value: ByteArray?): Boolean {
        return mWorker!!.writeCharacteristic(service, character, value)
    }

    override fun writeCharacteristicWithNoRsp(service: UUID, character: UUID, value: ByteArray?): Boolean {
        return mWorker!!.writeCharacteristicWithNoRsp(service, character, value)
    }

    override fun setCharacteristicNotification(service: UUID, character: UUID, enable: Boolean): Boolean {
        return mWorker!!.setCharacteristicNotification(service, character, enable)
    }

    override fun setCharacteristicIndication(service: UUID, character: UUID, enable: Boolean): Boolean {
        return mWorker!!.setCharacteristicIndication(service, character, enable)
    }

    override fun readRemoteRssi(): Boolean {
        return mWorker!!.readRemoteRssi()
    }

    override fun requestMtu(mtu: Int): Boolean {
        return mWorker!!.requestMtu(mtu)
    }

    override fun requestConnectionPriority(connectionPriority: Int): Boolean {
        return mWorker!!.requestConnectionPriority(connectionPriority)
    }

    protected fun log(msg: String) {
        BluetoothLog.v(String.format("%s %s >>> %s", javaClass.simpleName, getAddress(), msg))
    }

    fun setRuntimeChecker(checker: RuntimeChecker) {
        mRuntimeChecker = checker
    }

    override fun checkRuntime() {
        mRuntimeChecker!!.checkRuntime()
    }

    override fun cancel() {
        checkRuntime()

        log("request canceled")

        mHandler.removeCallbacksAndMessages(null)
        clearGattResponseListener(this)

        onResponse(Code.REQUEST_CANCELED)
    }

    protected fun getTimeoutInMillis(): Long {
        return 30000
    }

    override fun onConnectStatusChanged(connectedOrDisconnected: Boolean) {
        if (!connectedOrDisconnected) {
            onRequestCompleted(if (mRequestTimeout) Code.REQUEST_TIMEDOUT else Code.REQUEST_FAILED)
        }
    }

    protected fun startRequestTiming() {
        mHandler.sendEmptyMessageDelayed(MSG_REQUEST_TIMEOUT, getTimeoutInMillis())
    }

    protected fun stopRequestTiming() {
        mHandler.removeMessages(MSG_REQUEST_TIMEOUT)
    }

    override fun getGattProfile(): BleGattProfile? {
        return mWorker!!.getGattProfile()
    }
}
