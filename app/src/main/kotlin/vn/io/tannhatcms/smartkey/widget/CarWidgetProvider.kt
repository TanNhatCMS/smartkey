package vn.io.tannhatcms.smartkey.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import vn.io.tannhatcms.smartkey.WidgetActionActivity
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog

/** Home-screen widget: lock/ACC/engine/mode status + 5 command buttons. */
class CarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            updateWidget(context, manager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (Intent.ACTION_USER_PRESENT == intent.action) {
            return
        }
        if (intent.action == "android.appwidget.action.APPWIDGET_UPDATE" ||
            intent.action == ACTION_REFRESH
        ) {
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_LOCK = "vn.io.tannhatcms.smartkey.ACTION_LOCK"
        const val ACTION_UNLOCK = "vn.io.tannhatcms.smartkey.ACTION_UNLOCK"
        const val ACTION_FIND = "vn.io.tannhatcms.smartkey.ACTION_FIND"
        const val ACTION_MUTE = "vn.io.tannhatcms.smartkey.ACTION_MUTE"
        const val ACTION_START = "vn.io.tannhatcms.smartkey.ACTION_START"
        const val ACTION_POWER = "vn.io.tannhatcms.smartkey.ACTION_POWER"
        const val ACTION_REFRESH = "vn.io.tannhatcms.smartkey.WIDGET_REFRESH"

        /** Refresh every placed widget (safe to call from anywhere). */
        @JvmStatic
        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, CarWidgetProvider::class.java)
                )
                for (id in ids) {
                    updateWidget(context, manager, id)
                }
            } catch (e: Exception) {
                AppLog.e("CarWidget", "updateAll failed", e)
            }
        }

        @JvmStatic
        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_car_control)
            val app = if (MyApplication.isCreated) MyApplication.getInstance() else null
            // Never display disconnected data as a real device status.
            val sw = if (MyApplication.isConnected() && app?.hasDeviceState == true) app.lenzeSwitch else null
            val unknown = context.getString(R.string.widget_status_unknown)

            val ble = context.getString(
                if (sw?.bleConnected == true) R.string.widget_ble_short_connected
                else R.string.widget_ble_short
            )
            val lock = if (sw == null) unknown else context.getString(
                if (sw.isLocked) R.string.widget_status_lock_on
                else R.string.widget_status_lock_off
            )
            val acc = if (sw == null) unknown else context.getString(
                if (sw.isAccIsOn) R.string.widget_status_acc_on
                else R.string.widget_status_acc_off
            )
            val engine = if (sw == null) unknown else context.getString(
                if (sw.isCarWoring) R.string.widget_status_engine_on
                else R.string.widget_status_engine_off
            )
            val mode = if (sw == null) unknown else context.getString(
                if (sw.isAutoOpenAndClose) R.string.widget_status_mode_auto
                else R.string.widget_status_mode_manual
            )

            views.setTextViewText(R.id.widget_status, ble)
            views.setTextViewText(R.id.widget_state_lock, lock)
            views.setTextViewText(R.id.widget_state_acc, acc)
            views.setTextViewText(R.id.widget_state_engine, engine)
            views.setTextViewText(R.id.widget_state_mode, mode)

            views.setOnClickPendingIntent(R.id.widget_btn_lock, WidgetActionActivity.pendingIntent(context, MyApplication.CMD_LOCK, 10))
            views.setOnClickPendingIntent(R.id.widget_btn_unlock, WidgetActionActivity.pendingIntent(context, MyApplication.CMD_UNLOCK, 11))
            views.setOnClickPendingIntent(R.id.widget_btn_find, WidgetActionActivity.pendingIntent(context, MyApplication.CMD_FIND, 12))
            views.setOnClickPendingIntent(R.id.widget_btn_mute, WidgetActionActivity.pendingIntent(context, MyApplication.CMD_MUTE, 13))
            views.setOnClickPendingIntent(R.id.widget_btn_start, WidgetActionActivity.pendingIntent(context, MyApplication.CMD_ENGINE, 14))
            views.setOnClickPendingIntent(R.id.widget_btn_power, WidgetActionActivity.pendingIntent(context, MyApplication.CMD_POWER, 15))

            try {
                manager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                AppLog.e("CarWidget", "updateWidget failed", e)
            }
        }
    }
}
