package com.inuker.bluetooth.library.connect

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.RuntimeChecker
import com.inuker.bluetooth.library.connect.listener.GattResponseListener
import com.inuker.bluetooth.library.connect.listener.IBluetoothGattResponse
import com.inuker.bluetooth.library.connect.listener.ReadCharacterListener
import com.inuker.bluetooth.library.connect.listener.ReadDescriptorListener
import com.inuker.bluetooth.library.connect.listener.ReadRssiListener
import com.inuker.bluetooth.library.connect.listener.RequestMtuListener
import com.inuker.bluetooth.library.connect.listener.ServiceDiscoverListener
import com.inuker.bluetooth.library.connect.listener.WriteCharacterListener
import com.inuker.bluetooth.library.connect.listener.WriteDescriptorListener
import com.inuker.bluetooth.library.connect.response.BluetoothGattResponse
import com.inuker.bluetooth.library.model.BleGattProfile
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils
import com.inuker.bluetooth.library.utils.ByteUtils
import com.inuker.bluetooth.library.utils.GattCompat
import com.inuker.bluetooth.library.utils.Version
import com.inuker.bluetooth.library.utils.proxy.ProxyBulk
import com.inuker.bluetooth.library.utils.proxy.ProxyInterceptor
import com.inuker.bluetooth.library.utils.proxy.ProxyUtils

import java.lang.reflect.Method
import java.util.UUID

@SuppressLint("MissingPermission")
class BleConnectWorker(mac: String, runtimeChecker: RuntimeChecker) : Handler.Callback, IBleConnectWorker, IBluetoothGattResponse, ProxyInterceptor, RuntimeChecker {

    private var mBluetoothGatt: BluetoothGatt? = null

    private val mBluetoothDevice: BluetoothDevice

    private var mGattResponseListener: GattResponseListener? = null

    private var mWorkerHandler: Handler

    @Volatile
    private var mConnectStatus = 0

    private var mBleGattProfile: BleGattProfile? = null

    private var mDeviceProfile: MutableMap<UUID, MutableMap<UUID, BluetoothGattCharacteristic>> = HashMap()

    private var mBluetoothGattResponse: IBluetoothGattResponse

    private var mRuntimeChecker: RuntimeChecker

    companion object {
        private const val MSG_GATT_RESPONSE = 0x120
    }

    init {
        val adapter: BluetoothAdapter? = BluetoothUtils.getBluetoothAdapter()
        if (adapter != null) {
            mBluetoothDevice = adapter.getRemoteDevice(mac)
        } else {
            throw IllegalStateException("ble adapter null")
        }

        mRuntimeChecker = runtimeChecker
        mWorkerHandler = Handler(Looper.myLooper()!!, this)
        mBluetoothGattResponse = ProxyUtils.getProxy(this, IBluetoothGattResponse::class.java, this)
    }

    private fun refreshServiceProfile() {
        BluetoothLog.v(String.format("refreshServiceProfile for %s", mBluetoothDevice.getAddress()))

        val services: List<BluetoothGattService> = mBluetoothGatt!!.getServices()

        val newProfiles = HashMap<UUID, MutableMap<UUID, BluetoothGattCharacteristic>>()

        for (service in services) {
            val serviceUUID = service.getUuid()
            var map = newProfiles[serviceUUID]
            if (map == null) {
                BluetoothLog.v("Service: " + serviceUUID)
                map = HashMap()
                newProfiles[service.getUuid()] = map
            }

            val characters: List<BluetoothGattCharacteristic> = service.getCharacteristics()
            for (character in characters) {
                val characterUUID = character.getUuid()
                BluetoothLog.v("character: uuid = " + characterUUID)
                map[character.getUuid()] = character
            }
        }

        mDeviceProfile.clear()
        mDeviceProfile.putAll(newProfiles)
        mBleGattProfile = BleGattProfile(mDeviceProfile)
    }

    private fun getCharacter(service: UUID?, character: UUID?): BluetoothGattCharacteristic? {
        var characteristic: BluetoothGattCharacteristic? = null

        if (service != null && character != null) {
            val characters = mDeviceProfile[service]
            if (characters != null) {
                characteristic = characters[character]
            }
        }

        if (characteristic == null) {
            val gatt = mBluetoothGatt
            if (gatt != null) {
                val gattService = gatt.getService(service)
                if (gattService != null) {
                    characteristic = gattService.getCharacteristic(character)
                }
            }
        }
        return characteristic
    }

    private fun setConnectStatus(status: Int) {
        BluetoothLog.v(String.format("setConnectStatus status = %s", Constants.getStatusText(status)))
        mConnectStatus = status
    }

    override fun onConnectionStateChange(status: Int, newState: Int) {
        checkRuntime()
        BluetoothLog.v(String.format("onConnectionStateChange for %s: status = %d, newState = %d", mBluetoothDevice.getAddress(), status, newState))
        if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
            setConnectStatus(Constants.STATUS_DEVICE_CONNECTED)
            mGattResponseListener?.onConnectStatusChanged(true)
        } else {
            closeGatt()
        }
    }

    override fun onServicesDiscovered(status: Int) {
        checkRuntime()
        BluetoothLog.v(String.format("onServicesDiscovered for %s: status = %d",
                mBluetoothDevice.getAddress(), status))
        if (status == BluetoothGatt.GATT_SUCCESS) {
            setConnectStatus(Constants.STATUS_DEVICE_SERVICE_READY)
            broadcastConnectStatus(Constants.STATUS_CONNECTED)
            refreshServiceProfile()
        }
        val listener = mGattResponseListener
        if (listener != null && listener is ServiceDiscoverListener) {
            listener.onServicesDiscovered(status, mBleGattProfile)
        }
    }

    override fun onCharacteristicRead(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray) {
        checkRuntime()
        BluetoothLog.v(String.format("onCharacteristicRead for %s: status = %d, service = 0x%s, character = 0x%s, value = %s",
                mBluetoothDevice.getAddress(),
                status,
                characteristic.getService().getUuid(),
                characteristic.getUuid(),
                ByteUtils.byteToString(value)))

        val listener = mGattResponseListener
        if (listener != null && listener is ReadCharacterListener) {
            listener.onCharacteristicRead(characteristic, status, value)
        }
    }

    override fun onCharacteristicWrite(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray) {
        checkRuntime()
        BluetoothLog.v(String.format("onCharacteristicWrite for %s: status = %d, service = 0x%s, character = 0x%s, value = %s",
                mBluetoothDevice.getAddress(),
                status,
                characteristic.getService().getUuid(),
                characteristic.getUuid(),
                ByteUtils.byteToString(value)))

        val listener = mGattResponseListener
        if (listener != null && listener is WriteCharacterListener) {
            listener.onCharacteristicWrite(characteristic, status, value)
        }
    }

    override fun onCharacteristicChanged(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        checkRuntime()
        BluetoothLog.v(String.format("onCharacteristicChanged for %s: value = %s, service = 0x%s, character = 0x%s",
                mBluetoothDevice.getAddress(),
                ByteUtils.byteToString(value),
                characteristic.getService().getUuid(),
                characteristic.getUuid()))
        broadcastCharacterChanged(characteristic.getService().getUuid(), characteristic.getUuid(), value)
    }

    override fun onDescriptorRead(descriptor: BluetoothGattDescriptor, status: Int, value: ByteArray) {
        checkRuntime()
        BluetoothLog.v(String.format("onDescriptorRead for %s: status = %d, service = 0x%s, character = 0x%s, descriptor = 0x%s",
                mBluetoothDevice.getAddress(),
                status,
                descriptor.getCharacteristic().getService().getUuid(),
                descriptor.getCharacteristic().getUuid(),
                descriptor.getUuid()))
        val listener = mGattResponseListener
        if (listener != null && listener is ReadDescriptorListener) {
            listener.onDescriptorRead(descriptor, status, value)
        }
    }

    override fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int) {
        checkRuntime()
        BluetoothLog.v(String.format("onDescriptorWrite for %s: status = %d, service = 0x%s, character = 0x%s, descriptor = 0x%s",
                mBluetoothDevice.getAddress(),
                status,
                descriptor.getCharacteristic().getService().getUuid(),
                descriptor.getCharacteristic().getUuid(),
                descriptor.getUuid()))
        val listener = mGattResponseListener
        if (listener != null && listener is WriteDescriptorListener) {
            listener.onDescriptorWrite(descriptor, status)
        }
    }

    override fun onReadRemoteRssi(rssi: Int, status: Int) {
        checkRuntime()
        BluetoothLog.v(String.format("onReadRemoteRssi for %s, rssi = %d, status = %d", mBluetoothDevice.getAddress(), rssi, status))
        val listener = mGattResponseListener
        if (listener != null && listener is ReadRssiListener) {
            listener.onReadRemoteRssi(rssi, status)
        }
    }

    override fun onMtuChanged(mtu: Int, status: Int) {
        checkRuntime()
        BluetoothLog.v(String.format("onMtuChanged for %s, mtu = %d, status = %d", mBluetoothDevice.getAddress(), mtu, status))
        val listener = mGattResponseListener
        if (listener != null && listener is RequestMtuListener) {
            listener.onMtuChanged(mtu, status)
        }
    }

    private fun broadcastConnectStatus(status: Int) {
        val intent = Intent(Constants.ACTION_CONNECT_STATUS_CHANGED)
        intent.putExtra(Constants.EXTRA_MAC, mBluetoothDevice.getAddress())
        intent.putExtra(Constants.EXTRA_STATUS, status)
        BluetoothUtils.sendBroadcast(intent)
    }

    private fun broadcastCharacterChanged(service: UUID, character: UUID, value: ByteArray) {
        val intent = Intent(Constants.ACTION_CHARACTER_CHANGED)
        intent.putExtra(Constants.EXTRA_MAC, mBluetoothDevice.getAddress())
        intent.putExtra(Constants.EXTRA_SERVICE_UUID, service)
        intent.putExtra(Constants.EXTRA_CHARACTER_UUID, character)
        intent.putExtra(Constants.EXTRA_BYTE_VALUE, value)
        BluetoothUtils.sendBroadcast(intent)
    }

    @Suppress("DEPRECATION")
    override fun openGatt(): Boolean {
        checkRuntime()

        BluetoothLog.v(String.format("openGatt for %s", getAddress()))

        if (mBluetoothGatt != null) {
            BluetoothLog.e("Previous gatt not closed")
            return true
        }

        val context = BluetoothUtils.getContext()
        val callback: BluetoothGattCallback = BluetoothGattResponse(mBluetoothGattResponse)

        // BluetoothGattConnectionSettings chỉ có từ API 37 nên chưa dùng được (minSdk 24);
        // bản deprecated vẫn là API duy nhất, giữ nguyên hành vi LE + PHY 1M.
        mBluetoothGatt = if (Build.VERSION.SDK_INT >= 26) {
            mBluetoothDevice.connectGatt(
                context, false, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK
            )
        } else {
            mBluetoothDevice.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        }

        if (mBluetoothGatt == null) {
            BluetoothLog.e("openGatt failed: connectGatt return null!")
            return false
        }
        return true
    }

    private fun getAddress(): String {
        return mBluetoothDevice.getAddress()
    }

    override fun closeGatt() {
        checkRuntime()

        BluetoothLog.v(String.format("closeGatt for %s", getAddress()))

        val gatt = mBluetoothGatt
        if (gatt != null) {
            gatt.close()
            mBluetoothGatt = null
        }

        mGattResponseListener?.onConnectStatusChanged(false)

        setConnectStatus(Constants.STATUS_DEVICE_DISCONNECTED)
        broadcastConnectStatus(Constants.STATUS_DISCONNECTED)
    }

    override fun discoverService(): Boolean {
        checkRuntime()

        BluetoothLog.v(String.format("discoverService for %s", getAddress()))

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("discoverService but gatt is null!")
            return false
        }

        if (!gatt.discoverServices()) {
            BluetoothLog.e("discoverServices failed")
            return false
        }
        return true
    }

    override fun getCurrentStatus(): Int {
        checkRuntime()
        return mConnectStatus
    }

    override fun registerGattResponseListener(listener: GattResponseListener?) {
        checkRuntime()
        mGattResponseListener = listener
    }

    override fun clearGattResponseListener(listener: GattResponseListener?) {
        checkRuntime()
        if (mGattResponseListener === listener) {
            mGattResponseListener = null
        }
    }

    override fun refreshDeviceCache(): Boolean {
        BluetoothLog.v(String.format("refreshDeviceCache for %s", getAddress()))
        checkRuntime()
        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!BluetoothUtils.refreshGattCache(gatt)) {
            BluetoothLog.e("refreshDeviceCache failed")
            return false
        }
        return true
    }

    override fun readCharacteristic(service: UUID, character: UUID): Boolean {
        BluetoothLog.v(String.format("readCharacteristic for %s: service = 0x%s, character = 0x%s", mBluetoothDevice.getAddress(), service, character))
        checkRuntime()
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }
        // if (!isCharacteristicReadable(characteristic)) {
        //     BluetoothLog.e(String.format("characteristic not readable!"));
        //     return false;
        // }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.readCharacteristic(characteristic)) {
            BluetoothLog.e("readCharacteristic failed")
            return false
        }
        return true
    }

    override fun writeCharacteristic(service: UUID, character: UUID, value: ByteArray?): Boolean {
        BluetoothLog.v(String.format("writeCharacteristic for %s: service = 0x%s, character = 0x%s, value = 0x%s", mBluetoothDevice.getAddress(), service, character, ByteUtils.byteToString(value)))
        checkRuntime()
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }
        // if (!isCharacteristicWritable(characteristic)) {
        //     BluetoothLog.e(String.format("characteristic not writable!"));
        //     return false;
        // }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!GattCompat.writeCharacteristic(
                gatt, characteristic, value ?: ByteUtils.EMPTY_BYTES, characteristic.writeType
            )
        ) {
            BluetoothLog.e("writeCharacteristic failed")
            return false
        }
        return true
    }

    override fun readDescriptor(service: UUID, character: UUID, descriptor: UUID): Boolean {
        BluetoothLog.v(String.format("readDescriptor for %s: service = 0x%s, character = 0x%s, descriptor = 0x%s", mBluetoothDevice.getAddress(), service, character, descriptor))
        checkRuntime()
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }

        val gattDescriptor = characteristic.getDescriptor(descriptor)
        if (gattDescriptor == null) {
            BluetoothLog.e("descriptor not exist")
            return false
        }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.readDescriptor(gattDescriptor)) {
            BluetoothLog.e("readDescriptor failed")
            return false
        }
        return true
    }

    override fun writeDescriptor(service: UUID, character: UUID, descriptor: UUID, value: ByteArray?): Boolean {
        BluetoothLog.v(String.format("writeDescriptor for %s: service = 0x%s, character = 0x%s, descriptor = 0x%s, value = %s", mBluetoothDevice.getAddress(), service, character, descriptor, ByteUtils.byteToString(value)))
        checkRuntime()
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }

        val gattDescriptor = characteristic.getDescriptor(descriptor)
        if (gattDescriptor == null) {
            BluetoothLog.e("descriptor not exist")
            return false
        }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!GattCompat.writeDescriptor(gatt, gattDescriptor, value ?: ByteUtils.EMPTY_BYTES)) {
            BluetoothLog.e("writeDescriptor failed")
            return false
        }
        return true
    }

    override fun writeCharacteristicWithNoRsp(service: UUID, character: UUID, value: ByteArray?): Boolean {
        BluetoothLog.v(String.format("writeCharacteristicWithNoRsp for %s: service = 0x%s, character = 0x%s, value = 0x%s", mBluetoothDevice.getAddress(), service, character, ByteUtils.byteToString(value)))
        checkRuntime()
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }
        // if (!isCharacteristicNoRspWritable(characteristic)) {
        //     BluetoothLog.e(String.format("characteristic not norsp writable!"));
        //     return false;
        // }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!GattCompat.writeCharacteristic(
                gatt, characteristic, value ?: ByteUtils.EMPTY_BYTES,
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            )
        ) {
            BluetoothLog.e("writeCharacteristic failed")
            return false
        }
        return true
    }

    override fun setCharacteristicNotification(service: UUID, character: UUID, enable: Boolean): Boolean {
        checkRuntime()
        BluetoothLog.v(String.format("setCharacteristicNotification for %s, service = %s, character = %s, enable = %b", getAddress(), service, character, enable))
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }
        // if (!isCharacteristicNotifyable(characteristic)) {
        //     BluetoothLog.e(String.format("characteristic not notifyable!"));
        //     return false;
        // }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.setCharacteristicNotification(characteristic, enable)) {
            BluetoothLog.e("setCharacteristicNotification failed")
            return false
        }

        val descriptor = characteristic.getDescriptor(Constants.CLIENT_CHARACTERISTIC_CONFIG)
        if (descriptor == null) {
            BluetoothLog.e("getDescriptor for notify null!")
            return false
        }

        val value: ByteArray = if (enable) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
        if (!GattCompat.writeDescriptor(gatt, descriptor, value)) {
            BluetoothLog.e("writeDescriptor for notify failed")
            return false
        }

        return true
    }

    override fun setCharacteristicIndication(service: UUID, character: UUID, enable: Boolean): Boolean {
        checkRuntime()
        BluetoothLog.v(String.format("setCharacteristicIndication for %s, service = %s, character = %s, enable = %b", getAddress(), service, character, enable))
        val characteristic = getCharacter(service, character)
        if (characteristic == null) {
            BluetoothLog.e("characteristic not exist!")
            return false
        }
        // if (!isCharacteristicIndicatable(characteristic)) {
        //     BluetoothLog.e(String.format("characteristic not indicatable!"));
        //     return false;
        // }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.setCharacteristicNotification(characteristic, enable)) {
            BluetoothLog.e("setCharacteristicIndication failed")
            return false
        }

        val descriptor = characteristic.getDescriptor(Constants.CLIENT_CHARACTERISTIC_CONFIG)
        if (descriptor == null) {
            BluetoothLog.e("getDescriptor for indicate null!")
            return false
        }

        val value: ByteArray = if (enable) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
        if (!GattCompat.writeDescriptor(gatt, descriptor, value)) {
            BluetoothLog.e("writeDescriptor for indicate failed")
            return false
        }

        return true
    }

    override fun readRemoteRssi(): Boolean {
        checkRuntime()
        BluetoothLog.v(String.format("readRemoteRssi for %s", getAddress()))
        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.readRemoteRssi()) {
            BluetoothLog.e("readRemoteRssi failed")
            return false
        }
        return true
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    override fun requestMtu(mtu: Int): Boolean {
        checkRuntime()
        BluetoothLog.v(String.format("requestMtu for %s, mtu = %d", getAddress(), mtu))
        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.requestMtu(mtu)) {
            BluetoothLog.e("requestMtu failed")
            return false
        }
        return true
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    override fun requestConnectionPriority(connectionPriority: Int): Boolean {
        checkRuntime()
        BluetoothLog.v(String.format("requestConnectionPriority for %s, priority = %s", getAddress(), connectionPriority))
        if (connectionPriority < Constants.PRIORITY_BALANCED || connectionPriority > Constants.PRIORITY_LOW_POWER) {
            BluetoothLog.e(String.format("requestConnectionPriority- params: %s not within valid range", connectionPriority))
            return false
        }

        val gatt = mBluetoothGatt
        if (gatt == null) {
            BluetoothLog.e("ble gatt null")
            return false
        }

        if (!gatt.requestConnectionPriority(connectionPriority)) {
            BluetoothLog.e("requestConnectionPriority failed")
            return false
        }
        return true
    }

    override fun getGattProfile(): BleGattProfile? {
        return mBleGattProfile
    }

    private fun isCharacteristicReadable(characteristic: BluetoothGattCharacteristic?): Boolean {
        return characteristic != null && (characteristic.getProperties() and BluetoothGattCharacteristic.PROPERTY_READ) != 0
    }

    private fun isCharacteristicWritable(characteristic: BluetoothGattCharacteristic?): Boolean {
        return characteristic != null && (characteristic.getProperties() and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
    }

    private fun isCharacteristicNoRspWritable(characteristic: BluetoothGattCharacteristic?): Boolean {
        return characteristic != null && (characteristic.getProperties() and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
    }

    private fun isCharacteristicNotifyable(characteristic: BluetoothGattCharacteristic?): Boolean {
        return characteristic != null && (characteristic.getProperties() and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
    }

    private fun isCharacteristicIndicatable(characteristic: BluetoothGattCharacteristic?): Boolean {
        return characteristic != null && (characteristic.getProperties() and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
    }

    override fun handleMessage(msg: Message): Boolean {
        if (msg.what == MSG_GATT_RESPONSE) {
            ProxyBulk.safeInvoke(msg.obj)
        }
        return true
    }

    override fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean {
        mWorkerHandler.obtainMessage(MSG_GATT_RESPONSE,
                ProxyBulk(`object`, method, args)).sendToTarget()
        return true
    }

    override fun checkRuntime() {
        mRuntimeChecker.checkRuntime()
    }
}
