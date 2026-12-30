package com.inuker.bluetooth.library

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import com.inuker.bluetooth.library.Constants.Companion.CODE_CLEAR_REQUEST
import com.inuker.bluetooth.library.Constants.Companion.CODE_CONNECT
import com.inuker.bluetooth.library.Constants.Companion.CODE_DISCONNECT
import com.inuker.bluetooth.library.Constants.Companion.CODE_INDICATE
import com.inuker.bluetooth.library.Constants.Companion.CODE_NOTIFY
import com.inuker.bluetooth.library.Constants.Companion.CODE_READ
import com.inuker.bluetooth.library.Constants.Companion.CODE_READ_DESCRIPTOR
import com.inuker.bluetooth.library.Constants.Companion.CODE_READ_RSSI
import com.inuker.bluetooth.library.Constants.Companion.CODE_REFRESH_CACHE
import com.inuker.bluetooth.library.Constants.Companion.CODE_REQUEST_MTU
import com.inuker.bluetooth.library.Constants.Companion.CODE_REQUEST_PRIORITY
import com.inuker.bluetooth.library.Constants.Companion.CODE_SEARCH
import com.inuker.bluetooth.library.Constants.Companion.CODE_STOP_SESARCH
import com.inuker.bluetooth.library.Constants.Companion.CODE_UNNOTIFY
import com.inuker.bluetooth.library.Constants.Companion.CODE_WRITE
import com.inuker.bluetooth.library.Constants.Companion.CODE_WRITE_DESCRIPTOR
import com.inuker.bluetooth.library.Constants.Companion.CODE_WRITE_NORSP
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_BYTE_VALUE
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_CHARACTER_UUID
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_DESCRIPTOR_UUID
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_MAC
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_MTU
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_OPTIONS
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_PRIORITY
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_REQUEST
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_SERVICE_UUID
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_TYPE
import com.inuker.bluetooth.library.connect.BleConnectManager
import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse
import com.inuker.bluetooth.library.search.BluetoothSearchManager
import com.inuker.bluetooth.library.search.SearchRequest
import androidx.core.os.BundleCompat
import com.inuker.bluetooth.library.utils.BluetoothLog
import java.util.UUID

/**
 * Created by dingjikenbo on 2015-10-29.
 */
class BluetoothServiceImpl private constructor() : IBluetoothService.Stub(), Handler.Callback {

    private val mHandler: Handler = Handler(Looper.getMainLooper(), this)

    override fun callBluetoothApi(code: Int, args: Bundle?, response: IResponse?) {
        val msg = mHandler.obtainMessage(code, object : BleGeneralResponse {
            override fun onResponse(code: Int, data: Bundle?) {
                if (response != null) {
                    var bundle = data
                    if (bundle == null) {
                        bundle = Bundle()
                    }
                    try {
                        response.onResponse(code, bundle)
                    } catch (e: Throwable) {
                        BluetoothLog.e(e)
                    }
                }
            }
        })

        args!!.setClassLoader(javaClass.classLoader)
        msg.setData(args)
        msg.sendToTarget()
    }

    override fun handleMessage(msg: Message): Boolean {
        val args = msg.getData()
        val mac = args.getString(EXTRA_MAC)
        val service = BundleCompat.getSerializable(args, EXTRA_SERVICE_UUID, UUID::class.java)
        val character = BundleCompat.getSerializable(args, EXTRA_CHARACTER_UUID, UUID::class.java)
        val descriptor = BundleCompat.getSerializable(args, EXTRA_DESCRIPTOR_UUID, UUID::class.java)
        val value = args.getByteArray(EXTRA_BYTE_VALUE)
        val response = msg.obj as BleGeneralResponse?

        when (msg.what) {
            CODE_CONNECT -> {
                val options = BundleCompat.getParcelable(args, EXTRA_OPTIONS, BleConnectOptions::class.java)
                BleConnectManager.connect(mac!!, options, response)
            }

            CODE_DISCONNECT -> BleConnectManager.disconnect(mac!!)

            CODE_READ -> BleConnectManager.read(mac!!, service!!, character!!, response)

            CODE_WRITE -> BleConnectManager.write(mac!!, service!!, character!!, value, response)

            CODE_WRITE_NORSP -> BleConnectManager.writeNoRsp(mac!!, service!!, character!!, value, response)

            CODE_READ_DESCRIPTOR -> BleConnectManager.readDescriptor(mac!!, service!!, character!!, descriptor!!, response)

            CODE_WRITE_DESCRIPTOR -> BleConnectManager.writeDescriptor(mac!!, service!!, character!!, descriptor!!, value, response)

            CODE_NOTIFY -> BleConnectManager.notify(mac!!, service!!, character!!, response)

            CODE_UNNOTIFY -> BleConnectManager.unnotify(mac!!, service!!, character!!, response)

            CODE_READ_RSSI -> BleConnectManager.readRssi(mac!!, response)

            CODE_SEARCH -> {
                val request = BundleCompat.getParcelable(args, EXTRA_REQUEST, SearchRequest::class.java)
                BluetoothSearchManager.search(request, response!!)
            }

            CODE_STOP_SESARCH -> BluetoothSearchManager.stopSearch()

            CODE_INDICATE -> BleConnectManager.indicate(mac!!, service!!, character!!, response)

            CODE_REQUEST_MTU -> {
                val mtu = args.getInt(EXTRA_MTU)
                BleConnectManager.requestMtu(mac!!, mtu, response)
            }

            CODE_CLEAR_REQUEST -> {
                val clearType = args.getInt(EXTRA_TYPE, 0)
                BleConnectManager.clearRequest(mac!!, clearType)
            }

            CODE_REFRESH_CACHE -> BleConnectManager.refreshCache(mac!!)

            CODE_REQUEST_PRIORITY -> {
                val priority = args.getInt(EXTRA_PRIORITY)
                BleConnectManager.requestConnectionPriority(mac!!, priority)
            }
        }
        return true
    }

    companion object {
        @Volatile
        private var sInstance: BluetoothServiceImpl? = null

        @JvmStatic
        fun getInstance(): BluetoothServiceImpl {
            if (sInstance == null) {
                synchronized(BluetoothServiceImpl::class.java) {
                    if (sInstance == null) {
                        sInstance = BluetoothServiceImpl()
                    }
                }
            }
            return sInstance!!
        }
    }
}
