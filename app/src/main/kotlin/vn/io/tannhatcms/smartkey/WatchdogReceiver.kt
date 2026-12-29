package vn.io.tannhatcms.smartkey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Periodic keep-alive: re-starts the BLE service if the process died.
 * On stock Android the sticky service already restarts itself; this covers
 * OEM ROMs that kill sticky services aggressively.
 */
class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (AppSetting.getInstance().bindMac.isEmpty()) {
            return
        }
        try {
            context.startForegroundService(Intent(context, AppService::class.java))
            Log.e("Watchdog", "service re-started")
        } catch (e: Exception) {
            // background FGS start can be blocked; sticky restart still applies
            Log.e("Watchdog", "restart skipped: $e")
        }
    }
}
