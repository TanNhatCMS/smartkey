package com.inuker.bluetooth.library

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import java.util.UUID

/**
 * Created by dingjikenbo on 2016-10-21.
 */
class Constants {

    companion object {
        const val EXTRA_MAC = "extra.mac"
        const val EXTRA_SERVICE_UUID = "extra.service.uuid"
        const val EXTRA_CHARACTER_UUID = "extra.character.uuid"
        const val EXTRA_DESCRIPTOR_UUID = "extra.descriptor.uuid"
        const val EXTRA_BYTE_VALUE = "extra.byte.value"
        const val EXTRA_CODE = "extra.code"
        const val EXTRA_STATUS = "extra.status"
        const val EXTRA_STATE = "extra.state"
        const val EXTRA_RSSI = "extra.rssi"
        const val EXTRA_VERSION = "extra.version"
        const val EXTRA_REQUEST = "extra.request"
        const val EXTRA_SEARCH_RESULT = "extra.search.result"
        const val EXTRA_GATT_PROFILE = "extra.gatt.profile"
        const val EXTRA_OPTIONS = "extra.options"
        const val EXTRA_TYPE = "extra.type"
        const val EXTRA_MTU = "extra.mtu"
        const val EXTRA_PRIORITY = "extra.priority"

        /**
         * CallBluetoothApi response code
         */
        const val REQUEST_SUCCESS = Code.REQUEST_SUCCESS
        const val REQUEST_FAILED = Code.REQUEST_FAILED
        const val REQUEST_CANCELED = Code.REQUEST_CANCELED
        const val ILLEGAL_ARGUMENT = Code.ILLEGAL_ARGUMENT
        const val BLE_NOT_SUPPORTED = Code.BLE_NOT_SUPPORTED
        const val BLUETOOTH_DISABLED = Code.BLUETOOTH_DISABLED
        const val SERVICE_UNREADY = Code.SERVICE_UNREADY
        const val REQUEST_TIMEDOUT = Code.REQUEST_TIMEDOUT
        const val REQUEST_OVERFLOW = Code.REQUEST_OVERFLOW
        const val REQUEST_DENIED = Code.REQUEST_DENIED
        const val REQUEST_EXCEPTION = Code.REQUEST_EXCEPTION

        /**
         * Scan Response code
         */
        const val SEARCH_START = 1
        const val SEARCH_STOP = 2
        const val SEARCH_CANCEL = 3
        const val DEVICE_FOUND = 4

        const val STATUS_CONNECTED = 0x10
        const val STATUS_DISCONNECTED = 0x20

        const val ACTION_CONNECT_STATUS_CHANGED = "action.connect_status_changed"
        const val ACTION_CHARACTER_CHANGED = "action.character_changed"

        const val SEARCH_TYPE_CLASSIC = 1
        const val SEARCH_TYPE_BLE = 2

        @JvmField
        val CLIENT_CHARACTERISTIC_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        const val CODE_CONNECT = 1
        const val CODE_DISCONNECT = 2
        const val CODE_READ = 3
        const val CODE_WRITE = 4
        const val CODE_WRITE_NORSP = 5
        const val CODE_NOTIFY = 6
        const val CODE_UNNOTIFY = 7
        const val CODE_READ_RSSI = 8
        const val CODE_INDICATE = 10
        const val CODE_SEARCH = 11
        const val CODE_STOP_SESARCH = 12
        const val CODE_READ_DESCRIPTOR = 13
        const val CODE_WRITE_DESCRIPTOR = 14
        const val CODE_CLEAR_REQUEST = 20
        const val CODE_REFRESH_CACHE = 21
        const val CODE_REQUEST_MTU = 22
        const val CODE_REQUEST_PRIORITY = 23

        const val STATUS_UNKNOWN = -1
        const val STATUS_DEVICE_CONNECTED = BluetoothProfile.STATE_CONNECTED
        const val STATUS_DEVICE_CONNECTING = BluetoothProfile.STATE_CONNECTING
        const val STATUS_DEVICE_DISCONNECTING = BluetoothProfile.STATE_DISCONNECTING
        const val STATUS_DEVICE_DISCONNECTED = BluetoothProfile.STATE_DISCONNECTED
        const val STATUS_DEVICE_SERVICE_READY = 0x13

        const val STATE_OFF = BluetoothAdapter.STATE_OFF
        const val STATE_TURNING_OFF = BluetoothAdapter.STATE_TURNING_OFF
        const val STATE_ON = BluetoothAdapter.STATE_ON
        const val STATE_TURNING_ON = BluetoothAdapter.STATE_TURNING_ON

        @JvmStatic
        fun getStatusText(status: Int): String {
            return when (status) {
                STATUS_DEVICE_CONNECTED -> "Connected"
                STATUS_DEVICE_CONNECTING -> "Connecting"
                STATUS_DEVICE_DISCONNECTING -> "Disconnecting"
                STATUS_DEVICE_DISCONNECTED -> "Disconnected"
                STATUS_DEVICE_SERVICE_READY -> "Service Ready"
                else -> String.format("Unknown %d", status)
            }
        }

        const val REQUEST_READ = 0x1
        const val REQUEST_WRITE = 0x2
        const val REQUEST_NOTIFY = 0x4
        const val REQUEST_RSSI = 0x8

        const val BOND_NONE = BluetoothDevice.BOND_NONE
        const val BOND_BONDING = BluetoothDevice.BOND_BONDING
        const val BOND_BONDED = BluetoothDevice.BOND_BONDED

        const val GATT_DEF_BLE_MTU_SIZE = 23
        const val GATT_MAX_MTU_SIZE = 517

        const val PRIORITY_BALANCED = 0
        const val PRIORITY_HIGH = 1
        const val PRIORITY_LOW_POWER = 2
    }
}
