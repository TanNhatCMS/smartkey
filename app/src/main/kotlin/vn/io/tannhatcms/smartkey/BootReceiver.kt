package vn.io.tannhatcms.smartkey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // Replace launcher-cached PendingIntents as soon as the new APK is installed.
            vn.io.tannhatcms.smartkey.widget.CarWidgetProvider.updateAll(context)
        }
        if (AppSetting.getInstance().bindMac.isEmpty()) {
            return // nothing bound yet
        }
        try {
            if (!AppService.startIfPermitted(context)) return
            AppLog.i("BootReceiver", "started AppService for auto reconnect ($action)")
        } catch (e: Exception) {
            // FGS start can be blocked by system policy; the persistent process
            // and manual app open still reconnect.
            AppLog.w("BootReceiver", "could not start service: $e")
        }
    }
}
