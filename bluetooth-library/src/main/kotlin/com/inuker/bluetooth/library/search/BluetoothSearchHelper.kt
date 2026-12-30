package com.inuker.bluetooth.library.search

import android.os.Handler
import android.os.Handler.Callback
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
import com.inuker.bluetooth.library.utils.BluetoothUtils
import com.inuker.bluetooth.library.utils.proxy.ProxyBulk
import com.inuker.bluetooth.library.utils.proxy.ProxyInterceptor
import com.inuker.bluetooth.library.utils.proxy.ProxyUtils

import java.lang.reflect.Method

/**
 * Created by dingjikenbo on 2016/8/28.
 */
class BluetoothSearchHelper private constructor() : IBluetoothSearchHelper, ProxyInterceptor,
    Callback {

    private var mCurrentRequest: BluetoothSearchRequest? = null

    private val mHandler: Handler = Handler(Looper.getMainLooper(), this)

    override fun startSearch(request: BluetoothSearchRequest, response: BluetoothSearchResponse) {
        request.setSearchResponse(BluetoothSearchResponseImpl(response))

        if (!BluetoothUtils.isBluetoothEnabled()) {
            request.cancel()
        } else {
            stopSearch()

            if (mCurrentRequest == null) {
                mCurrentRequest = request
                mCurrentRequest!!.start()
            }
        }
    }

    private inner class BluetoothSearchResponseImpl(private val response: BluetoothSearchResponse) :
        BluetoothSearchResponse {

        override fun onSearchStarted() {
            response.onSearchStarted()
        }

        override fun onDeviceFounded(device: SearchResult) {
            response.onDeviceFounded(device)
        }

        override fun onSearchStopped() {
            response.onSearchStopped()
            mCurrentRequest = null
        }

        override fun onSearchCanceled() {
            response.onSearchCanceled()
            mCurrentRequest = null
        }
    }

    override fun stopSearch() {
        if (mCurrentRequest != null) {
            mCurrentRequest!!.cancel()
            mCurrentRequest = null
        }
    }

    override fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean {
        mHandler.obtainMessage(0, ProxyBulk(`object`, method, args)).sendToTarget()
        return true
    }

    override fun handleMessage(msg: Message): Boolean {
        ProxyBulk.safeInvoke(msg.obj)
        return true
    }

    companion object {
        @Volatile
        private var sInstance: IBluetoothSearchHelper? = null

        @JvmStatic
        fun getInstance(): IBluetoothSearchHelper {
            if (sInstance == null) {
                synchronized(BluetoothSearchHelper::class.java) {
                    if (sInstance == null) {
                        val helper = BluetoothSearchHelper()
                        sInstance = ProxyUtils.getProxy<IBluetoothSearchHelper>(
                            helper, IBluetoothSearchHelper::class.java, helper)
                    }
                }
            }
            return sInstance!!
        }
    }
}
