package com.inuker.bluetooth.library

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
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
import com.inuker.bluetooth.library.Constants.Companion.DEVICE_FOUND
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_BYTE_VALUE
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_CHARACTER_UUID
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_DESCRIPTOR_UUID
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_GATT_PROFILE
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_MAC
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_MTU
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_OPTIONS
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_PRIORITY
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_REQUEST
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_RSSI
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_SEARCH_RESULT
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_SERVICE_UUID
import com.inuker.bluetooth.library.Constants.Companion.EXTRA_TYPE
import com.inuker.bluetooth.library.Constants.Companion.GATT_DEF_BLE_MTU_SIZE
import com.inuker.bluetooth.library.Constants.Companion.REQUEST_SUCCESS
import com.inuker.bluetooth.library.Constants.Companion.SEARCH_CANCEL
import com.inuker.bluetooth.library.Constants.Companion.SEARCH_START
import com.inuker.bluetooth.library.Constants.Companion.SEARCH_STOP
import com.inuker.bluetooth.library.Constants.Companion.SERVICE_UNREADY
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
import com.inuker.bluetooth.library.connect.response.BluetoothResponse
import com.inuker.bluetooth.library.model.BleGattProfile
import com.inuker.bluetooth.library.receiver.BluetoothReceiver
import com.inuker.bluetooth.library.receiver.listener.BleCharacterChangeListener
import com.inuker.bluetooth.library.receiver.listener.BleConnectStatusChangeListener
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondListener
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondStateChangeListener
import com.inuker.bluetooth.library.receiver.listener.BluetoothStateChangeListener
import com.inuker.bluetooth.library.search.SearchRequest
import com.inuker.bluetooth.library.search.SearchResult
import com.inuker.bluetooth.library.search.response.SearchResponse
import androidx.core.os.BundleCompat
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.ListUtils
import com.inuker.bluetooth.library.utils.proxy.ProxyBulk
import com.inuker.bluetooth.library.utils.proxy.ProxyInterceptor
import com.inuker.bluetooth.library.utils.proxy.ProxyUtils
import java.lang.reflect.Method
import java.util.LinkedList
import java.util.UUID
import java.util.concurrent.CountDownLatch

/**
 * Created by dingjikenbo on 2016/4/8.
 */
class BluetoothClientImpl private constructor(context: Context?) : IBluetoothClient, ProxyInterceptor, Handler.Callback {

    private val mContext: Context = context!!.applicationContext

    @Volatile
    private var mBluetoothService: IBluetoothService? = null

    private var mCountDownLatch: CountDownLatch? = null

    private val mWorkerThread: HandlerThread = HandlerThread(TAG)

    private val mWorkerHandler: Handler

    private val mNotifyResponses = HashMap<String?, HashMap<String, MutableList<BleNotifyResponse>>>()
    private val mConnectStatusListeners = HashMap<String?, MutableList<BleConnectStatusListener>>()
    private val mBluetoothStateListeners: MutableList<BluetoothStateListener> = LinkedList()
    private val mBluetoothBondListeners: MutableList<BluetoothBondListener> = LinkedList()

    private val mConnection: ServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            mBluetoothService = IBluetoothService.Stub.asInterface(service)
            notifyBluetoothManagerReady()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            mBluetoothService = null
        }
    }

    init {
        BluetoothContext.set(mContext)

        mWorkerThread.start()

        mWorkerHandler = Handler(mWorkerThread.looper, this)

        mWorkerHandler.obtainMessage(MSG_REG_RECEIVER).sendToTarget()

//        BluetoothHooker.hook();
    }

    private fun getBluetoothService(): IBluetoothService? {
        if (mBluetoothService == null) {
            bindServiceSync()
        }
        return mBluetoothService
    }

    private fun bindServiceSync() {
        checkRuntime(true)

        mCountDownLatch = CountDownLatch(1)

        val intent = Intent()
        intent.setClass(mContext, BluetoothService::class.java)

        if (mContext.bindService(intent, mConnection, Context.BIND_AUTO_CREATE)) {
            waitBluetoothManagerReady()
        } else {
            mBluetoothService = BluetoothServiceImpl.getInstance()
        }
    }

    override fun connect(mac: String?, options: BleConnectOptions?, response: BleConnectResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putParcelable(EXTRA_OPTIONS, options)
        safeCallBluetoothApi(CODE_CONNECT, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    data.setClassLoader(javaClass.classLoader)
                    val profile = BundleCompat.getParcelable(data, EXTRA_GATT_PROFILE, BleGattProfile::class.java)
                    response.onResponse(code, profile)
                }
            }
        })
    }

    override fun disconnect(mac: String?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        safeCallBluetoothApi(CODE_DISCONNECT, args, null)
        clearNotifyListener(mac)
    }

    override fun registerConnectStatusListener(mac: String?, listener: BleConnectStatusListener?) {
        checkRuntime(true)
        var listeners = mConnectStatusListeners[mac]
        if (listeners == null) {
            listeners = ArrayList()
            mConnectStatusListeners[mac] = listeners
        }
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    override fun unregisterConnectStatusListener(mac: String?, listener: BleConnectStatusListener?) {
        checkRuntime(true)
        val listeners = mConnectStatusListeners[mac]
        if (listener != null && ListUtils.isEmpty(listeners)) {
            listeners!!.remove(listener)
        }
    }

    override fun read(mac: String?, service: UUID?, character: UUID?, response: BleReadResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        safeCallBluetoothApi(CODE_READ, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code, data.getByteArray(EXTRA_BYTE_VALUE))
                }
            }
        })
    }

    override fun write(mac: String?, service: UUID?, character: UUID?, value: ByteArray?, response: BleWriteResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        args.putByteArray(EXTRA_BYTE_VALUE, value)
        safeCallBluetoothApi(CODE_WRITE, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code)
                }
            }
        })
    }

    override fun readDescriptor(mac: String?, service: UUID?, character: UUID?, descriptor: UUID?, response: BleReadResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        args.putSerializable(EXTRA_DESCRIPTOR_UUID, descriptor)
        safeCallBluetoothApi(CODE_READ_DESCRIPTOR, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code, data.getByteArray(EXTRA_BYTE_VALUE))
                }
            }
        })
    }

    override fun writeDescriptor(mac: String?, service: UUID?, character: UUID?, descriptor: UUID?, value: ByteArray?, response: BleWriteResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        args.putSerializable(EXTRA_DESCRIPTOR_UUID, descriptor)
        args.putByteArray(EXTRA_BYTE_VALUE, value)
        safeCallBluetoothApi(CODE_WRITE_DESCRIPTOR, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code)
                }
            }
        })
    }

    override fun writeNoRsp(mac: String?, service: UUID?, character: UUID?, value: ByteArray?, response: BleWriteResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        args.putByteArray(EXTRA_BYTE_VALUE, value)
        safeCallBluetoothApi(CODE_WRITE_NORSP, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code)
                }
            }
        })
    }

    private fun saveNotifyListener(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse) {
        checkRuntime(true)
        var listenerMap = mNotifyResponses[mac]
        if (listenerMap == null) {
            listenerMap = HashMap()
            mNotifyResponses[mac] = listenerMap
        }

        val key = generateCharacterKey(service, character)
        var responses = listenerMap[key]
        if (responses == null) {
            responses = ArrayList()
            listenerMap[key] = responses
        }

        responses.add(response)
    }

    private fun removeNotifyListener(mac: String?, service: UUID?, character: UUID?) {
        checkRuntime(true)
        val listenerMap = mNotifyResponses[mac]
        if (listenerMap != null) {
            val key = generateCharacterKey(service, character)
            listenerMap.remove(key)
        }
    }

    private fun clearNotifyListener(mac: String?) {
        checkRuntime(true)
        mNotifyResponses.remove(mac)
    }

    // 这里service和character用"_"隔开,防止UUID自身有"_"
    private fun generateCharacterKey(service: UUID?, character: UUID?): String {
        return String.format("%s_%s", service, character)
    }

    override fun notify(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        safeCallBluetoothApi(CODE_NOTIFY, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    if (code == REQUEST_SUCCESS) {
                        saveNotifyListener(mac, service, character, response)
                    }
                    response.onResponse(code)
                }
            }
        })
    }

    override fun unnotify(mac: String?, service: UUID?, character: UUID?, response: BleUnnotifyResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        safeCallBluetoothApi(CODE_UNNOTIFY, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)

                removeNotifyListener(mac, service, character)

                if (response != null) {
                    response.onResponse(code)
                }
            }
        })
    }

    override fun indicate(mac: String?, service: UUID?, character: UUID?, response: BleNotifyResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putSerializable(EXTRA_SERVICE_UUID, service)
        args.putSerializable(EXTRA_CHARACTER_UUID, character)
        safeCallBluetoothApi(CODE_INDICATE, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    if (code == REQUEST_SUCCESS) {
                        saveNotifyListener(mac, service, character, response)
                    }
                    response.onResponse(code)
                }
            }
        })
    }

    override fun unindicate(mac: String?, service: UUID?, character: UUID?, response: BleUnnotifyResponse?) {
        unnotify(mac, service, character, response)
    }

    override fun readRssi(mac: String?, response: BleReadRssiResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        safeCallBluetoothApi(CODE_READ_RSSI, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code, data.getInt(EXTRA_RSSI, 0))
                }
            }
        })
    }

    override fun requestMtu(mac: String?, mtu: Int, response: BleMtuResponse?) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putInt(EXTRA_MTU, mtu)
        safeCallBluetoothApi(CODE_REQUEST_MTU, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)
                if (response != null) {
                    response.onResponse(code, data.getInt(EXTRA_MTU, GATT_DEF_BLE_MTU_SIZE))
                }
            }
        })
    }

    override fun requestConnectionPriority(mac: String?, connectionPriority: Int) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putInt(EXTRA_PRIORITY, connectionPriority)
        safeCallBluetoothApi(CODE_REQUEST_PRIORITY, args, null)
    }

    override fun search(request: SearchRequest?, response: SearchResponse?) {
        val args = Bundle()
        args.putParcelable(EXTRA_REQUEST, request)
        safeCallBluetoothApi(CODE_SEARCH, args, object : BluetoothResponse() {
            override fun onAsyncResponse(code: Int, data: Bundle) {
                checkRuntime(true)

                if (response == null) {
                    return
                }

                data.setClassLoader(javaClass.classLoader)

                when (code) {
                    SEARCH_START -> response.onSearchStarted()

                    SEARCH_CANCEL -> response.onSearchCanceled()

                    SEARCH_STOP -> response.onSearchStopped()

                    DEVICE_FOUND -> {
                        val device = BundleCompat.getParcelable(data, EXTRA_SEARCH_RESULT, SearchResult::class.java)
                        response.onDeviceFounded(device!!)
                    }

                    else -> throw IllegalStateException("unknown code")
                }
            }
        })
    }

    override fun stopSearch() {
        safeCallBluetoothApi(CODE_STOP_SESARCH, null, null)
    }

    override fun registerBluetoothStateListener(listener: BluetoothStateListener?) {
        checkRuntime(true)
        if (listener != null && !mBluetoothStateListeners.contains(listener)) {
            mBluetoothStateListeners.add(listener)
        }
    }

    override fun unregisterBluetoothStateListener(listener: BluetoothStateListener?) {
        checkRuntime(true)
        if (listener != null) {
            mBluetoothStateListeners.remove(listener)
        }
    }

    override fun registerBluetoothBondListener(listener: BluetoothBondListener?) {
        checkRuntime(true)
        if (listener != null && !mBluetoothBondListeners.contains(listener)) {
            mBluetoothBondListeners.add(listener)
        }
    }

    override fun unregisterBluetoothBondListener(listener: BluetoothBondListener?) {
        checkRuntime(true)
        if (listener != null) {
            mBluetoothBondListeners.remove(listener)
        }
    }

    override fun clearRequest(mac: String?, type: Int) {
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        args.putInt(EXTRA_TYPE, type)
        safeCallBluetoothApi(CODE_CLEAR_REQUEST, args, null)
    }

    override fun refreshCache(mac: String?) {
        checkRuntime(true)
        val args = Bundle()
        args.putString(EXTRA_MAC, mac)
        safeCallBluetoothApi(CODE_REFRESH_CACHE, args, null)
    }

    private fun safeCallBluetoothApi(code: Int, args: Bundle?, response: BluetoothResponse?) {
        checkRuntime(true)

        try {
            val service = getBluetoothService()

            if (service != null) {
                val bundle = args ?: Bundle()
                service.callBluetoothApi(code, bundle, response)
            } else {
                response!!.onResponse(SERVICE_UNREADY, null)
            }
        } catch (e: Throwable) {
            BluetoothLog.e(e)
        }
    }

    override fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean {
        mWorkerHandler.obtainMessage(MSG_INVOKE_PROXY, ProxyBulk(`object`, method, args))
                .sendToTarget()
        return true
    }

    private fun notifyBluetoothManagerReady() {
        val latch = mCountDownLatch
        if (latch != null) {
            latch.countDown()
            mCountDownLatch = null
        }
    }

    private fun waitBluetoothManagerReady() {
        try {
            mCountDownLatch!!.await()
        } catch (e: InterruptedException) {
            e.printStackTrace()
        }
    }

    override fun handleMessage(msg: Message): Boolean {
        when (msg.what) {
            MSG_INVOKE_PROXY -> ProxyBulk.safeInvoke(msg.obj)
            MSG_REG_RECEIVER -> registerBluetoothReceiver()
        }
        return true
    }

    private fun registerBluetoothReceiver() {
        checkRuntime(true)
        BluetoothReceiver.getInstance().register(object : BluetoothStateChangeListener() {
            override fun onBluetoothStateChanged(prevState: Int, curState: Int) {
                checkRuntime(true)
                dispatchBluetoothStateChanged(curState)
            }
        })
        BluetoothReceiver.getInstance().register(object : BluetoothBondStateChangeListener() {
            override fun onBondStateChanged(mac: String?, bondState: Int) {
                checkRuntime(true)
                dispatchBondStateChanged(mac, bondState)
            }
        })
        BluetoothReceiver.getInstance().register(object : BleConnectStatusChangeListener() {
            override fun onConnectStatusChanged(mac: String?, status: Int) {
                checkRuntime(true)
                if (status == Constants.STATUS_DISCONNECTED) {
                    clearNotifyListener(mac)
                }
                dispatchConnectionStatus(mac, status)
            }
        })
        BluetoothReceiver.getInstance().register(object : BleCharacterChangeListener() {
            public override fun onCharacterChanged(mac: String?, service: UUID, character: UUID, value: ByteArray) {
                checkRuntime(true)
                dispatchCharacterNotify(mac, service, character, value)
            }
        })
    }

    private fun dispatchCharacterNotify(mac: String?, service: UUID, character: UUID, value: ByteArray) {
        checkRuntime(true)
        val notifyMap = mNotifyResponses[mac]
        if (notifyMap != null) {
            val key = generateCharacterKey(service, character)
            val responses = notifyMap[key]
            if (responses != null) {
                for (response in responses) {
                    response.onNotify(service, character, value)
                }
            }
        }
    }

    private fun dispatchConnectionStatus(mac: String?, status: Int) {
        checkRuntime(true)
        val listeners = mConnectStatusListeners[mac]
        if (ListUtils.isEmpty(listeners)) {
            for (listener in listeners!!) {
                listener.invokeSync(mac, status)
            }
        }
    }

    private fun dispatchBluetoothStateChanged(currentState: Int) {
        checkRuntime(true)
        if (currentState == Constants.STATE_OFF || currentState == Constants.STATE_ON) {
            for (listener in mBluetoothStateListeners) {
                listener.invokeSync(currentState == Constants.STATE_ON)
            }
        }
    }

    private fun dispatchBondStateChanged(mac: String?, bondState: Int) {
        checkRuntime(true)
        for (listener in mBluetoothBondListeners) {
            listener.invokeSync(mac, bondState)
        }
    }

    private fun checkRuntime(async: Boolean) {
        val targetLooper = if (async) mWorkerHandler.looper else Looper.getMainLooper()
        if (Looper.myLooper() != targetLooper) {
            throw RuntimeException()
        }
    }

    companion object {
        private const val MSG_INVOKE_PROXY = 1
        private const val MSG_REG_RECEIVER = 2

        private val TAG: String = BluetoothClientImpl::class.java.simpleName

        @Volatile
        private var sInstance: IBluetoothClient? = null

        @JvmStatic
        fun getInstance(context: Context?): IBluetoothClient {
            if (sInstance == null) {
                synchronized(BluetoothClientImpl::class.java) {
                    if (sInstance == null) {
                        val client = BluetoothClientImpl(context)
                        sInstance = ProxyUtils.getProxy<IBluetoothClient>(client, IBluetoothClient::class.java, client)
                    }
                }
            }
            return sInstance!!
        }
    }
}
