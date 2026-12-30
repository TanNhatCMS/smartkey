package com.inuker.bluetooth.library.connect

import android.os.HandlerThread
import android.os.Looper

import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.HashMap
import java.util.UUID

/**
 * Created by dingjikerbo on 2016/8/24.
 */
class BleConnectManager {

    companion object {

        private val TAG = BleConnectManager::class.java.simpleName

        private var mBleConnectMasters: HashMap<String, IBleConnectMaster> = HashMap()

        private var mWorkerThread: HandlerThread? = null

        private fun getWorkerLooper(): Looper {
            if (mWorkerThread == null) {
                mWorkerThread = HandlerThread(TAG)
                mWorkerThread!!.start()
            }
            return mWorkerThread!!.looper
        }

        private fun getBleConnectMaster(mac: String): IBleConnectMaster {
            var master = mBleConnectMasters[mac]

            if (master == null) {
                master = BleConnectMaster.newInstance(mac, getWorkerLooper())
                mBleConnectMasters[mac] = master
            }

            return master
        }

        @JvmStatic
        fun connect(mac: String, options: BleConnectOptions?, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).connect(options, response)
        }

        @JvmStatic
        fun disconnect(mac: String) {
            getBleConnectMaster(mac).disconnect()
        }

        @JvmStatic
        fun read(mac: String, service: UUID, character: UUID, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).read(service, character, response)
        }

        @JvmStatic
        fun write(mac: String, service: UUID, character: UUID, value: ByteArray?, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).write(service, character, value, response)
        }

        @JvmStatic
        fun writeNoRsp(mac: String, service: UUID, character: UUID, value: ByteArray?, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).writeNoRsp(service, character, value, response)
        }

        @JvmStatic
        fun readDescriptor(mac: String, service: UUID, character: UUID, descriptor: UUID, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).readDescriptor(service, character, descriptor, response)
        }

        @JvmStatic
        fun writeDescriptor(mac: String, service: UUID, character: UUID, descriptor: UUID, value: ByteArray?, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).writeDescriptor(service, character, descriptor, value, response)
        }

        @JvmStatic
        fun notify(mac: String, service: UUID, character: UUID, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).notify(service, character, response)
        }

        @JvmStatic
        fun unnotify(mac: String, service: UUID, character: UUID, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).unnotify(service, character, response)
        }

        @JvmStatic
        fun readRssi(mac: String, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).readRssi(response)
        }

        @JvmStatic
        fun indicate(mac: String, service: UUID, character: UUID, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).indicate(service, character, response)
        }

        @JvmStatic
        fun requestMtu(mac: String, mtu: Int, response: BleGeneralResponse?) {
            getBleConnectMaster(mac).requestMtu(mtu, response)
        }

        @JvmStatic
        fun requestConnectionPriority(mac: String, priority: Int) {
            getBleConnectMaster(mac).requestConnectionPriority(priority)
        }

        @JvmStatic
        fun clearRequest(mac: String, type: Int) {
            getBleConnectMaster(mac).clearRequest(type)
        }

        @JvmStatic
        fun refreshCache(mac: String) {
            getBleConnectMaster(mac).refreshCache()
        }
    }
}
