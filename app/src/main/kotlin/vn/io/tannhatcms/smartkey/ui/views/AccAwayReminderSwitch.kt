package vn.io.tannhatcms.smartkey.ui.views

import android.content.Context
import android.util.AttributeSet
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import org.greenrobot.eventbus.EventBus
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MessageEvent

/** Settings-only view: persist the passive alert preference and refresh service state. */
class AccAwayReminderSwitch(context: Context, attrs: AttributeSet?) : SwitchMaterial(context, attrs) {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setOnCheckedChangeListener(null)
        isChecked = AppSetting.getInstance().isAccAwayReminderOn
        setOnCheckedChangeListener { _, enabled ->
            AppSetting.getInstance().setBooleanPref("isAccAwayReminderOn", enabled)
            EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            if (enabled && !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                Toast.makeText(context, R.string.acc_away_permission_hint, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDetachedFromWindow() {
        setOnCheckedChangeListener(null)
        super.onDetachedFromWindow()
    }
}
