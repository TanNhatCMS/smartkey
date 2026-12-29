package vn.io.tannhatcms.smartkey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import vn.io.tannhatcms.smartkey.log.AppLog

class ScreenReceiver : BroadcastReceiver() {
    private var currentTime: Long = 0
    private var lastTime: Long = 0

    override fun onReceive(context: Context, intent: Intent) {
        AppLog.i("ScreenReceiver", "action=${intent.action}")
        if (intent.action == Intent.ACTION_SCREEN_OFF || intent.action == Intent.ACTION_SCREEN_ON) {
            currentTime = System.currentTimeMillis()
            val itrTime = currentTime - lastTime
            if (itrTime > 0 && itrTime < 2000) {
                AppLog.d("ScreenReceiver", "screen toggle within 2s")
            }
            lastTime = currentTime
        }
    }
}
