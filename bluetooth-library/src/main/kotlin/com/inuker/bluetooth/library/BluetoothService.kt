package com.inuker.bluetooth.library

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.inuker.bluetooth.library.utils.BluetoothLog

/**
 * Created by dingjikenbo on 16/4/8.
 */
class BluetoothService : Service() {

    override fun onCreate() {
        super.onCreate()
        BluetoothLog.v("BluetoothService onCreate")
        mContext = applicationContext
        BluetoothContext.set(mContext)
    }

    override fun onBind(intent: Intent?): IBinder? {
        BluetoothLog.v("BluetoothService onBind")
        return BluetoothServiceImpl.getInstance()
    }

    companion object {
        private var mContext: Context? = null

        @JvmStatic
        fun getContext(): Context? {
            return mContext
        }
    }
}
