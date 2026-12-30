package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt
import android.os.Message

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.ServiceDiscoverListener
import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse
import com.inuker.bluetooth.library.model.BleGattProfile
import com.inuker.bluetooth.library.utils.BluetoothLog

class BleConnectRequest(options: BleConnectOptions?, response: BleGeneralResponse?) : BleRequest(response), ServiceDiscoverListener {

    companion object {
        private const val MSG_CONNECT = 1
        private const val MSG_DISCOVER_SERVICE = 2
        private const val MSG_CONNECT_TIMEOUT = 3
        private const val MSG_DISCOVER_SERVICE_TIMEOUT = 4
        private const val MSG_RETRY_DISCOVER_SERVICE = 5
    }

    private var mConnectOptions: BleConnectOptions

    private var mConnectCount = 0

    private var mServiceDiscoverCount = 0

    init {
        this.mConnectOptions = options ?: BleConnectOptions.Builder().build()
    }

    override fun processRequest() {
        processConnect()
    }

    private fun processConnect() {
        mHandler.removeCallbacksAndMessages(null)
        mServiceDiscoverCount = 0

        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_CONNECTED -> processDiscoverService()

            Constants.STATUS_DEVICE_DISCONNECTED -> {
                if (!doOpenNewGatt()) {
                    closeGatt()
                } else {
                    mHandler.sendEmptyMessageDelayed(MSG_CONNECT_TIMEOUT, mConnectOptions.getConnectTimeout().toLong())
                }
            }

            Constants.STATUS_DEVICE_SERVICE_READY -> onConnectSuccess()
        }
    }

    private fun doOpenNewGatt(): Boolean {
        mConnectCount++
        return openGatt()
    }

    private fun doDiscoverService(): Boolean {
        mServiceDiscoverCount++
        return discoverService()
    }

    private fun retryConnectIfNeeded() {
        if (mConnectCount < mConnectOptions.getConnectRetry() + 1) {
            retryConnectLater()
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun retryDiscoverServiceIfNeeded() {
        if (mServiceDiscoverCount < mConnectOptions.getServiceDiscoverRetry() + 1) {
            retryDiscoverServiceLater()
        } else {
            closeGatt()
        }
    }

    private fun onServiceDiscoverFailed() {
        BluetoothLog.v("onServiceDiscoverFailed")
        refreshDeviceCache()
        mHandler.sendEmptyMessage(MSG_RETRY_DISCOVER_SERVICE)
    }

    private fun processDiscoverService() {
        BluetoothLog.v(String.format("processDiscoverService, status = %s", getStatusText()))

        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_CONNECTED -> {
                if (!doDiscoverService()) {
                    onServiceDiscoverFailed()
                } else {
                    mHandler.sendEmptyMessageDelayed(MSG_DISCOVER_SERVICE_TIMEOUT, mConnectOptions.getServiceDiscoverTimeout().toLong())
                }
            }

            Constants.STATUS_DEVICE_DISCONNECTED -> retryConnectIfNeeded()

            Constants.STATUS_DEVICE_SERVICE_READY -> onConnectSuccess()
        }
    }

    private fun retryConnectLater() {
        log("retry connect later")
        mHandler.removeCallbacksAndMessages(null)
        mHandler.sendEmptyMessageDelayed(MSG_CONNECT, 1000)
    }

    private fun retryDiscoverServiceLater() {
        log("retry discover service later")
        mHandler.removeCallbacksAndMessages(null)
        mHandler.sendEmptyMessageDelayed(MSG_DISCOVER_SERVICE, 1000)
    }

    private fun processConnectTimeout() {
        log("connect timeout")
        mHandler.removeCallbacksAndMessages(null)
        closeGatt()
    }

    private fun processDiscoverServiceTimeout() {
        log("service discover timeout")
        mHandler.removeCallbacksAndMessages(null)
        closeGatt()
    }

    override fun handleMessage(msg: Message): Boolean {
        when (msg.what) {
            MSG_CONNECT -> processConnect()

            MSG_DISCOVER_SERVICE -> processDiscoverService()

            MSG_RETRY_DISCOVER_SERVICE -> retryDiscoverServiceIfNeeded()

            MSG_CONNECT_TIMEOUT -> processConnectTimeout()

            MSG_DISCOVER_SERVICE_TIMEOUT -> processDiscoverServiceTimeout()
        }
        return super.handleMessage(msg)
    }

    override fun toString(): String {
        return "BleConnectRequest{" +
                "options=" + mConnectOptions +
                '}'
    }

    override fun onConnectStatusChanged(connectedOrDisconnected: Boolean) {
        checkRuntime()

        mHandler.removeMessages(MSG_CONNECT_TIMEOUT)

        if (connectedOrDisconnected) {
            mHandler.sendEmptyMessageDelayed(MSG_DISCOVER_SERVICE, 300)
        } else {
            mHandler.removeCallbacksAndMessages(null)
            retryConnectIfNeeded()
        }
    }

    override fun onServicesDiscovered(status: Int, profile: BleGattProfile?) {
        checkRuntime()

        mHandler.removeMessages(MSG_DISCOVER_SERVICE_TIMEOUT)

        if (status == BluetoothGatt.GATT_SUCCESS) {
            onConnectSuccess()
        } else {
            onServiceDiscoverFailed()
        }
    }

    private fun onConnectSuccess() {
        val profile = getGattProfile()
        if (profile != null) {
            putParcelable(Constants.EXTRA_GATT_PROFILE, profile)
        }
        onRequestCompleted(Code.REQUEST_SUCCESS)
    }
}
