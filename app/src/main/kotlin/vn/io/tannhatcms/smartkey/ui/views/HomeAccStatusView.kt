package vn.io.tannhatcms.smartkey.ui.views

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState

/** Display only device-confirmed ACC; an unavailable connection is not OFF. */
class HomeAccStatusView(context: Context, attrs: AttributeSet?) : AppCompatTextView(context, attrs) {
    fun render(state: ConfirmedSwitchState) {
        val (label, background) = when (state) {
            ConfirmedSwitchState.ON -> R.string.state_acc_on to R.drawable.bg_home_acc_on
            ConfirmedSwitchState.OFF -> R.string.state_acc_off to R.drawable.bg_home_acc_off
            ConfirmedSwitchState.UNKNOWN -> R.string.state_acc_unknown to R.drawable.bg_home_acc_unknown
        }
        setText(label)
        setBackgroundResource(background)
    }
}
