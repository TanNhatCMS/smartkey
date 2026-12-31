package vn.io.tannhatcms.smartkey

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.controls.Control
import android.service.controls.ControlsProviderService
import android.service.controls.DeviceTypes
import android.service.controls.actions.ControlAction
import android.service.controls.templates.ControlTemplate
import androidx.annotation.RequiresApi
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.ble.AccPowerPolicy
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import vn.io.tannhatcms.smartkey.log.AppLog
import java.util.concurrent.Flow
import java.util.function.Consumer

/**
 * Exposes Smart Key actions in Android 11+ Device Controls (Quick Settings ->
 * "Điều khiển thiết bị"), toggled via [setEnabled] from Settings.
 */
@RequiresApi(Build.VERSION_CODES.R)
class SmartKeyControlsService : ControlsProviderService() {

    override fun createPublisherForAllAvailable(): Flow.Publisher<Control> {
        val items = ALL_IDS.map { buildStatelessControl(it) }
        return Flow.Publisher { subscriber ->
            subscriber.onSubscribe(object : Flow.Subscription {
                private var cancelled = false
                override fun request(n: Long) {
                    if (cancelled || n <= 0) return
                    cancelled = true
                    for (c in items) subscriber.onNext(c)
                    subscriber.onComplete()
                }
                override fun cancel() {
                    cancelled = true
                }
            })
        }
    }

    override fun createPublisherFor(controlIds: MutableList<String>): Flow.Publisher<Control> {
        val ids = controlIds.filter { it in ALL_IDS }
        return Flow.Publisher { subscriber ->
            val listener = object {
                @Subscribe(threadMode = ThreadMode.MAIN)
                fun onMessageEvent(event: MessageEvent) {
                    val t = event.eventType
                    if (t == EventType.BT_CONNECTED || t == EventType.BT_DISCONNECTED ||
                        t == EventType.BT_LOCK_CHANGE || t == EventType.BT_UI_CHANGED
                    ) {
                        for (id in ids) subscriber.onNext(buildStatefulControl(id))
                    }
                }
            }
            subscriber.onSubscribe(object : Flow.Subscription {
                private var subscribed = false
                private var cancelled = false
                override fun request(n: Long) {
                    if (cancelled || n <= 0) return
                    if (!subscribed) {
                        subscribed = true
                        EventBus.getDefault().register(listener)
                        if (MyApplication.isCreated &&
                            !MyApplication.isConnected() &&
                            AppSetting.getInstance().bindMac.isNotEmpty()
                        ) {
                            MyApplication.getInstance().checkBluetooth()
                        }
                        for (id in ids) subscriber.onNext(buildStatefulControl(id))
                    }
                }
                override fun cancel() {
                    if (!cancelled) {
                        cancelled = true
                        if (subscribed) {
                            EventBus.getDefault().unregister(listener)
                        }
                    }
                }
            })
        }
    }

    override fun performControlAction(
        controlId: String,
        action: ControlAction,
        consumer: Consumer<Int>
    ) {
        // Controls use the app-owned private action activity (NoTemplate).
        // Older cached templates/direct callbacks cannot authorize a command,
        // and RESPONSE_OK must not be emitted before device confirmation.
        consumer.accept(
            if (controlId in ALL_IDS) ControlAction.RESPONSE_FAIL else ControlAction.RESPONSE_UNKNOWN
        )
    }

    private fun openAppIntent(id: String): PendingIntent =
        PendingIntent.getActivity(
            this, id.hashCode(),
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun appPendingIntent(id: String): PendingIntent {
        val app = if (MyApplication.isCreated) MyApplication.getInstance() else null
        if (!MyApplication.isConnected() || app == null || !app.hasDeviceState) {
            return openAppIntent(id)
        }
        val cmd = when (id) {
            ID_LOCK -> if (app.lenzeSwitch.isLocked) MyApplication.CMD_UNLOCK else MyApplication.CMD_LOCK
            ID_POWER -> app.powerCommandForDisplay() ?: return openAppIntent(id)
            ID_FIND -> MyApplication.CMD_FIND
            ID_ENGINE -> MyApplication.CMD_ENGINE
            else -> error("Unknown control ID")
        }
        // Separate identities for Lock and Unlock, so updating a control does
        // not change its already-issued PendingIntent into the opposite action.
        return SystemQuickActionActivity.pendingIntent(this, cmd, 2000 + cmd)
    }

    private fun titleFor(id: String): String = when (id) {
        ID_LOCK -> getString(R.string.ctrl_lock_title)
        ID_POWER -> getString(AccPowerPolicy.labelRes(
            if (MyApplication.isCreated) MyApplication.getInstance().powerCommandForDisplay() else null
        ))
        ID_FIND -> getString(R.string.shortcut_find)
        ID_ENGINE -> getString(R.string.shortcut_engine)
        else -> getString(R.string.app_name)
    }

    private fun deviceTypeFor(id: String): Int = when (id) {
        ID_LOCK -> DeviceTypes.TYPE_LOCK
        ID_POWER -> DeviceTypes.TYPE_SWITCH
        ID_FIND -> DeviceTypes.TYPE_LIGHT
        ID_ENGINE -> DeviceTypes.TYPE_GENERIC_START_STOP
        else -> DeviceTypes.TYPE_UNKNOWN
    }

    private fun buildStatelessControl(id: String): Control {
        val builder = Control.StatelessBuilder(id, appPendingIntent(id))
            .setTitle(titleFor(id))
            .setSubtitle(AppSetting.getInstance().bindDeviceName)
            .setStructure(getString(R.string.app_name))
            .setDeviceType(deviceTypeFor(id))
        return builder.build()
    }

    private fun buildStatefulControl(id: String): Control {
        val hasBoundBike = AppSetting.getInstance().bindMac.isNotEmpty()
        val app = if (MyApplication.isCreated) MyApplication.getInstance() else null
        val connected = MyApplication.isConnected() && app?.hasDeviceState == true
        val isLocked = app?.lenzeSwitch?.isLocked ?: true
        val statusText = when {
            !hasBoundBike -> getString(R.string.notif_unbound)
            !connected -> getString(R.string.notif_waiting, AppSetting.getInstance().bindDeviceName)
            id == ID_LOCK && isLocked -> getString(R.string.sim_lock)
            id == ID_LOCK -> getString(R.string.sim_unlock)
            id == ID_POWER -> getString(when (app?.confirmedAccState()) {
                ConfirmedSwitchState.ON -> R.string.state_acc_on
                ConfirmedSwitchState.OFF -> R.string.state_acc_off
                else -> R.string.state_acc_unknown
            })
            else -> AppSetting.getInstance().bindDeviceName
        }
        val builder = Control.StatefulBuilder(id, appPendingIntent(id))
            .setTitle(titleFor(id))
            .setSubtitle(AppSetting.getInstance().bindDeviceName)
            .setStructure(getString(R.string.app_name))
            .setDeviceType(deviceTypeFor(id))
            .setStatus(if (hasBoundBike) Control.STATUS_OK else Control.STATUS_DISABLED)
            .setStatusText(statusText)
            .setControlTemplate(ControlTemplate.getNoTemplateObject())
        if (Build.VERSION.SDK_INT >= 33) {
            builder.setAuthRequired(true)
        }
        return builder.build()
    }

    companion object {
        private const val ID_LOCK = "ctrl_lock"
        private const val ID_POWER = "ctrl_power"
        private const val ID_FIND = "ctrl_find"
        private const val ID_ENGINE = "ctrl_engine"
        private val ALL_IDS = listOf(ID_LOCK, ID_POWER, ID_FIND, ID_ENGINE)

        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        fun isEnabled(context: Context): Boolean {
            if (!isSupported()) return false
            val state = context.packageManager.getComponentEnabledSetting(
                ComponentName(context, SmartKeyControlsService::class.java)
            )
            return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }

        fun setEnabled(context: Context, enabled: Boolean) {
            if (!isSupported()) return
            val newState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, SmartKeyControlsService::class.java),
                newState,
                PackageManager.DONT_KILL_APP
            )
            AppSetting.getInstance().setBooleanPref("isDeviceControlsOn", enabled)
            AppLog.i("DeviceControls", "service enabled=$enabled")
        }
    }
}
