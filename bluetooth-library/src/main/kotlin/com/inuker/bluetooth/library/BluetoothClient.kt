package com.inuker.bluetooth.library

import android.content.Context
import com.inuker.bluetooth.library.connect.listener.BleConnectStatusListener
import com.inuker.bluetooth.library.connect.listener.BluetoothStateListener
import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleConnectResponse
import com.inuker.bluetooth.library.connect.response.BleMtuResponse
import com.inuker.bluetooth.library.connect.response.BleNotifyResponse
import com.inuker.bluetooth.library.connect.response.BleReadResponse
import com.inuker.bluetooth.library.connect.response.BleReadRssiResponse
import com.inuker.bluetooth.library.connect.response.BleUnnotifyResponse
import com.inuker.bluetooth.library.connect.response.BleWriteResponse
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondListener
import com.inuker.bluetooth.library.search.SearchRequest
import com.inuker.bluetooth.library.search.response.SearchResponse
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils
import com.inuker.bluetooth.library.utils.ByteUtils
import com.inuker.bluetooth.library.utils.proxy.ProxyUtils
import java.util.UUID

/**
 * Created by dingjikenbo on 2016/9/1.
 */
class BluetoothClient(context: Context?) : IBluetoothClient {

    private val mClient: IBluetoothClient

    init {
        if (context == null) {
            throw NullPointerException("Context null")
        }
        mClient = BluetoothClientImpl.getInstance(context)
    }

    fun connect(mac: String?, response: BleConnectResponse?) {
        connect(mac, null, response)
    }

    override fun connect(mac: String?, options: BleConnectOptions?, response: BleConnectResponse?) {
        BluetoothLog.v(String.format("connect %s", mac))

        val uiResponse = ProxyUtils.getUIProxy<BleConnectResponse>(response!!)
        mClient.connect(mac, options, uiResponse)
    }

    override fun disconnect(mac: String?) {
        BluetoothLog.v(String.format("disconnect %s", mac))

        mClient.disconnect(mac)
    }

    override fun read(mac: String?, service: UUID?, character: UUID?, response: BleReadResponse?) {
        BluetoothLog.v(String.format("read character for %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleReadResponse>(response!!)
        mClient.read(mac, service, character, uiResponse)
    }

    override fun write(mac: String?, service: UUID?, character: UUID?, value: ByteArray?, response: BleWriteResponse?) {
        BluetoothLog.v(String.format("write character for %s: service = %s, character = %s, value = %s",
                mac, service, character, ByteUtils.byteToString(value)))

        val uiResponse = ProxyUtils.getUIProxy<BleWriteResponse>(response!!)
        mClient.write(mac, service, character, value, uiResponse)
    }

    override fun readDescriptor(mac: String?, service: UUID?, character: UUID?, descriptor: UUID?, response: BleReadResponse?) {
        BluetoothLog.v(String.format("readDescriptor for %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleReadResponse>(response!!)
        mClient.readDescriptor(mac, service, character, descriptor, uiResponse)
    }

    override fun writeDescriptor(mac: String?, service: UUID?, character: UUID?, descriptor: UUID?, value: ByteArray?, response: BleWriteResponse?) {
        BluetoothLog.v(String.format("writeDescriptor for %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleWriteResponse>(response!!)
        mClient.writeDescriptor(mac, service, character, descriptor, value, uiResponse)
    }

    override fun writeNoRsp(mac: String?, service: UUID?, character: UUID?, value: ByteArray?, response: BleWriteResponse?) {
        BluetoothLog.v(String.format("writeNoRsp %s: service = %s, character = %s, value = %s", mac, service, character, ByteUtils.byteToString(value)))

        val uiResponse = ProxyUtils.getUIProxy<BleWriteResponse>(response!!)
        mClient.writeNoRsp(mac, service, character, value, uiResponse)
    }

    override fun notify(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse?) {
        BluetoothLog.v(String.format("notify %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleNotifyResponse>(response!!)
        mClient.notify(mac, service, character, uiResponse)
    }

    override fun unnotify(mac: String?, service: UUID?, character: UUID?, response: BleUnnotifyResponse?) {
        BluetoothLog.v(String.format("unnotify %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleUnnotifyResponse>(response!!)
        mClient.unnotify(mac, service, character, uiResponse)
    }

    override fun indicate(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse?) {
        BluetoothLog.v(String.format("indicate %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleNotifyResponse>(response!!)
        mClient.indicate(mac, service, character, uiResponse)
    }

    override fun unindicate(mac: String?, service: UUID?, character: UUID?, response: BleUnnotifyResponse?) {
        BluetoothLog.v(String.format("indicate %s: service = %s, character = %s", mac, service, character))

        val uiResponse = ProxyUtils.getUIProxy<BleUnnotifyResponse>(response!!)
        mClient.unindicate(mac, service, character, uiResponse)
    }

    override fun readRssi(mac: String?, response: BleReadRssiResponse?) {
        BluetoothLog.v(String.format("readRssi %s", mac))

        val uiResponse = ProxyUtils.getUIProxy<BleReadRssiResponse>(response!!)
        mClient.readRssi(mac, uiResponse)
    }

    override fun requestMtu(mac: String?, mtu: Int, response: BleMtuResponse?) {
        BluetoothLog.v(String.format("requestMtu %s", mac))

        val uiResponse = ProxyUtils.getUIProxy<BleMtuResponse>(response!!)
        mClient.requestMtu(mac, mtu, uiResponse)
    }

    override fun requestConnectionPriority(mac: String?, connectionPriority: Int) {
        BluetoothLog.v(String.format("requestConnectionPriority %s", mac))

        mClient.requestConnectionPriority(mac, connectionPriority)
    }

    override fun search(request: SearchRequest?, response: SearchResponse?) {
        BluetoothLog.v(String.format("search %s", request))

        val uiResponse = ProxyUtils.getUIProxy<SearchResponse>(response!!)
        mClient.search(request, uiResponse)
    }

    override fun stopSearch() {
        BluetoothLog.v("stopSearch")

        mClient.stopSearch()
    }

    override fun registerConnectStatusListener(mac: String?, listener: BleConnectStatusListener?) {
        mClient.registerConnectStatusListener(mac, listener)
    }

    override fun unregisterConnectStatusListener(mac: String?, listener: BleConnectStatusListener?) {
        mClient.unregisterConnectStatusListener(mac, listener)
    }

    override fun registerBluetoothStateListener(listener: BluetoothStateListener?) {
        mClient.registerBluetoothStateListener(listener)
    }

    override fun unregisterBluetoothStateListener(listener: BluetoothStateListener?) {
        mClient.unregisterBluetoothStateListener(listener)
    }

    override fun registerBluetoothBondListener(listener: BluetoothBondListener?) {
        mClient.registerBluetoothBondListener(listener)
    }

    override fun unregisterBluetoothBondListener(listener: BluetoothBondListener?) {
        mClient.unregisterBluetoothBondListener(listener)
    }

    fun getConnectStatus(mac: String?): Int {
        return BluetoothUtils.getConnectStatus(mac)
    }

    fun isBluetoothOpened(): Boolean {
        return BluetoothUtils.isBluetoothEnabled()
    }

    @Deprecated("Use BluetoothAdapter.ACTION_REQUEST_ENABLE from an Activity")
    @Suppress("DEPRECATION")
    fun openBluetooth(): Boolean {
        return BluetoothUtils.openBluetooth()
    }

    fun isBleSupported(): Boolean {
        return BluetoothUtils.isBleSupported()
    }

    fun getBondState(mac: String?): Int {
        return BluetoothUtils.getBondState(mac)
    }

    override fun clearRequest(mac: String?, type: Int) {
        mClient.clearRequest(mac, type)
    }

    override fun refreshCache(mac: String?) {
        mClient.refreshCache(mac)
    }
}
