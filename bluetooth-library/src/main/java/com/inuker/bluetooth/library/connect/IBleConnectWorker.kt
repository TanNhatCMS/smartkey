package com.inuker.bluetooth.library.connect

import com.inuker.bluetooth.library.connect.listener.GattResponseListener
import com.inuker.bluetooth.library.model.BleGattProfile

import java.util.UUID

/**
 * Created by dingjikerbo on 2016/11/16.
 */

interface IBleConnectWorker {

    fun openGatt(): Boolean

    fun closeGatt()

    fun discoverService(): Boolean

    fun getCurrentStatus(): Int

    fun registerGattResponseListener(listener: GattResponseListener?)

    fun clearGattResponseListener(listener: GattResponseListener?)

    fun refreshDeviceCache(): Boolean

    fun readCharacteristic(service: UUID, characteristic: UUID): Boolean

    fun writeCharacteristic(service: UUID, character: UUID, value: ByteArray?): Boolean

    fun readDescriptor(service: UUID, characteristic: UUID, descriptor: UUID): Boolean

    fun writeDescriptor(service: UUID, characteristic: UUID, descriptor: UUID, value: ByteArray?): Boolean

    fun writeCharacteristicWithNoRsp(service: UUID, character: UUID, value: ByteArray?): Boolean

    fun setCharacteristicNotification(service: UUID, character: UUID, enable: Boolean): Boolean

    fun setCharacteristicIndication(service: UUID, character: UUID, enable: Boolean): Boolean

    fun readRemoteRssi(): Boolean

    fun requestMtu(mtu: Int): Boolean

    fun requestConnectionPriority(connectionPriority: Int): Boolean

    fun getGattProfile(): BleGattProfile?
}
