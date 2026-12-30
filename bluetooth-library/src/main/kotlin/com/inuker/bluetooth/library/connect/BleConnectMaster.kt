package com.inuker.bluetooth.library.connect

import android.os.Handler
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse
import com.inuker.bluetooth.library.utils.proxy.ProxyBulk
import com.inuker.bluetooth.library.utils.proxy.ProxyInterceptor
import com.inuker.bluetooth.library.utils.proxy.ProxyUtils

import java.lang.reflect.Method
import java.util.UUID

/**
 * Created by dingjikerbo on 16/8/24.
 */
class BleConnectMaster private constructor(mac: String, looper: Looper) : IBleConnectMaster, ProxyInterceptor, Handler.Callback {

    private val mHandler: Handler = Handler(looper, this)

    private val mAddress: String = mac

    private var mBleConnectDispatcher: BleConnectDispatcher? = null

    // Runs in worker thread
    private fun getConnectDispatcher(): BleConnectDispatcher {
        return mBleConnectDispatcher ?: BleConnectDispatcher.newInstance(mAddress).also { mBleConnectDispatcher = it }
    }

    companion object {

        @JvmStatic
        fun newInstance(mac: String, looper: Looper): IBleConnectMaster {
            val master = BleConnectMaster(mac, looper)
            return ProxyUtils.getProxy(master, IBleConnectMaster::class.java, master)
        }
    }

    override fun connect(options: BleConnectOptions?, response: BleGeneralResponse?) {
        getConnectDispatcher().connect(options, response)
    }

    override fun disconnect() {
        getConnectDispatcher().disconnect()
    }

    override fun read(service: UUID, character: UUID, response: BleGeneralResponse?) {
        getConnectDispatcher().read(service, character, response)
    }

    override fun write(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?) {
        getConnectDispatcher().write(service, character, bytes, response)
    }

    override fun writeNoRsp(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?) {
        getConnectDispatcher().writeNoRsp(service, character, bytes, response)
    }

    override fun readDescriptor(service: UUID, character: UUID, descriptor: UUID, response: BleGeneralResponse?) {
        getConnectDispatcher().readDescriptor(service, character, descriptor, response)
    }

    override fun writeDescriptor(service: UUID, character: UUID, descriptor: UUID, value: ByteArray?, response: BleGeneralResponse?) {
        getConnectDispatcher().writeDescriptor(service, character, descriptor, value, response)
    }

    override fun notify(service: UUID, character: UUID, response: BleGeneralResponse?) {
        getConnectDispatcher().notify(service, character, response)
    }

    override fun unnotify(service: UUID, character: UUID, response: BleGeneralResponse?) {
        getConnectDispatcher().unnotify(service, character, response)
    }

    override fun readRssi(response: BleGeneralResponse?) {
        getConnectDispatcher().readRemoteRssi(response)
    }

    override fun indicate(service: UUID, character: UUID, response: BleGeneralResponse?) {
        getConnectDispatcher().indicate(service, character, response)
    }

    override fun requestMtu(mtu: Int, response: BleGeneralResponse?) {
        getConnectDispatcher().requestMtu(mtu, response)
    }

    override fun requestConnectionPriority(connectionPriority: Int) {
        getConnectDispatcher().requestConnectionPriority(connectionPriority)
    }

    override fun clearRequest(clearType: Int) {
        getConnectDispatcher().clearRequest(clearType)
    }

    override fun refreshCache() {
        getConnectDispatcher().refreshCache()
    }

    override fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean {
        mHandler.obtainMessage(0, ProxyBulk(`object`, method, args)).sendToTarget()
        return true
    }

    override fun handleMessage(msg: Message): Boolean {
        ProxyBulk.safeInvoke(msg.obj)
        return true
    }
}
