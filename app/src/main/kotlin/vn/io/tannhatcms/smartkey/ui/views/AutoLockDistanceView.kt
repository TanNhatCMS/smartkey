package vn.io.tannhatcms.smartkey.ui.views

import android.content.Context
import android.util.AttributeSet
import vn.io.tannhatcms.smartkey.AccAwayCalibrationTarget

/** Separate persisted calibration for the optional auto-lock, not the reminder. */
class AutoLockDistanceView(context: Context, attrs: AttributeSet?) : AccAwayDistanceView(context, attrs) {
    internal override val target = AccAwayCalibrationTarget.AUTO_LOCK
}
