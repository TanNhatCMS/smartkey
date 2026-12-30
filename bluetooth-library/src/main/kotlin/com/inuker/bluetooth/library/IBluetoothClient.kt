package com.inuker.bluetooth.library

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
import java.util.UUID

/**
 * Created by dingjikenbo on 2016/8/25.
 */
interface IBluetoothClient {

    fun connect(mac: String?, options: BleConnectOptions?, response: BleConnectResponse?)

    fun disconnect(mac: String?)

    fun registerConnectStatusListener(mac: String?, listener: BleConnectStatusListener?)

    fun unregisterConnectStatusListener(mac: String?, listener: BleConnectStatusListener?)

    fun read(mac: String?, service: UUID?, character: UUID?, response: BleReadResponse?)

    fun write(mac: String?, service: UUID?, character: UUID?, value: ByteArray?, response: BleWriteResponse?)

    fun readDescriptor(mac: String?, service: UUID?, character: UUID?, descriptor: UUID?, response: BleReadResponse?)

    fun writeDescriptor(mac: String?, service: UUID?, character: UUID?, descriptor: UUID?, value: ByteArray?, response: BleWriteResponse?)

    fun writeNoRsp(mac: String?, service: UUID?, character: UUID?, value: ByteArray?, response: BleWriteResponse?)

    fun notify(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse?)

    fun unnotify(mac: String?, service: UUID?, character: UUID?, response: BleUnnotifyResponse?)

    fun indicate(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse?)

    fun unindicate(mac: String?, service: UUID?, character: UUID?, response: BleUnnotifyResponse?)

    fun readRssi(mac: String?, response: BleReadRssiResponse?)

    fun requestMtu(mac: String?, mtu: Int, response: BleMtuResponse?)

    fun requestConnectionPriority(mac: String?, connectionPriority: Int)

    fun search(request: SearchRequest?, response: SearchResponse?)

    fun stopSearch()

    fun registerBluetoothStateListener(listener: BluetoothStateListener?)

    fun unregisterBluetoothStateListener(listener: BluetoothStateListener?)

    fun registerBluetoothBondListener(listener: BluetoothBondListener?)

    fun unregisterBluetoothBondListener(listener: BluetoothBondListener?)

    fun clearRequest(mac: String?, type: Int)

    fun refreshCache(mac: String?)
}
