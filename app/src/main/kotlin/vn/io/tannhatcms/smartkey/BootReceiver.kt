package vn.io.tannhatcms.smartkey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import vn.io.tannhatcms.smartkey.log.AppLog

/** After boot / app update: restarts the BLE service so the app reconnects to the bound device. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val boot = action == Intent.ACTION_BOOT_COMPLETED ||
                "android.intent.action.QUICKBOOT_POWERON" == action ||
                Intent.ACTION_MY_PACKAGE_REPLACED == action
        if (!boot) {
            return
        }
        if (AppSetting.getInstance().bindMac.isEmpty()) {
            return // nothing bound yet
        }
        try {
            ContextCompat.startForegroundService(context, Intent(context, AppService::class.java))
            AppLog.i("BootReceiver", "started AppService for auto reconnect ($action)")
        } catch (e: Exception) {
            // FGS start can be blocked by system policy; the persistent process
            // and manual app open still reconnect.
            AppLog.w("BootReceiver", "could not start service: $e")
        }
    }
}
