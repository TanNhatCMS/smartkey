package vn.io.tannhatcms.smartkey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Legacy notification PendingIntents may survive an app update. Never operate
 * the device through the old receiver; current notifications open the
 * private quick-action activity directly (rather than an Android 12+ notification trampoline).
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Toast.makeText(context, R.string.quick_action_open_app, Toast.LENGTH_SHORT).show()
        vn.io.tannhatcms.smartkey.widget.CarWidgetProvider.updateAll(context)
    }
}
