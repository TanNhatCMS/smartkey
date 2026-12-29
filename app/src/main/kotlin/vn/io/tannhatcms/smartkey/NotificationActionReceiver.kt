package vn.io.tannhatcms.smartkey

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.widget.CarWidgetProvider

/** Handles action buttons on the BLE foreground notification. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cmd = when (intent.action) {
            CarWidgetProvider.ACTION_LOCK -> MyApplication.CMD_LOCK
            CarWidgetProvider.ACTION_UNLOCK -> MyApplication.CMD_UNLOCK
            CarWidgetProvider.ACTION_FIND -> MyApplication.CMD_FIND
            CarWidgetProvider.ACTION_MUTE -> MyApplication.CMD_MUTE
            CarWidgetProvider.ACTION_START -> MyApplication.CMD_ENGINE
            CarWidgetProvider.ACTION_POWER -> MyApplication.CMD_POWER
            else -> intent.getIntExtra("cmd", -1)
        }
        if (cmd < 0 || !MyApplication.isCreated) {
            return
        }
        if (!MyApplication.isConnected()) {
            Toast.makeText(context, R.string.device_no_connect, Toast.LENGTH_SHORT).show()
            return
        }
        MyApplication.getInstance().sendQuickCommand(cmd)
        Toast.makeText(context, R.string.quick_action_sent, Toast.LENGTH_SHORT).show()
        CarWidgetProvider.updateAll(context)
    }
}
