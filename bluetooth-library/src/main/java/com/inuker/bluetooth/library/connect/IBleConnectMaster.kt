package com.inuker.bluetooth.library.connect

import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.UUID

/**
 * Created by dingjikerbo on 2016/8/24.
 */
interface IBleConnectMaster {

    fun connect(options: BleConnectOptions?, response: BleGeneralResponse?)

    fun disconnect()

    fun read(service: UUID, character: UUID, response: BleGeneralResponse?)

    fun write(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?)

    fun writeNoRsp(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?)

    fun readDescriptor(service: UUID, character: UUID, descriptor: UUID, response: BleGeneralResponse?)

    fun writeDescriptor(service: UUID, character: UUID, descriptor: UUID, value: ByteArray?, response: BleGeneralResponse?)

    fun notify(service: UUID, character: UUID, response: BleGeneralResponse?)

    fun unnotify(service: UUID, character: UUID, response: BleGeneralResponse?)

    fun readRssi(response: BleGeneralResponse?)

    fun indicate(service: UUID, character: UUID, response: BleGeneralResponse?)

    fun requestMtu(mtu: Int, response: BleGeneralResponse?)

    fun requestConnectionPriority(connectionPriority: Int)

    fun clearRequest(clearType: Int)

    fun refreshCache()
}
