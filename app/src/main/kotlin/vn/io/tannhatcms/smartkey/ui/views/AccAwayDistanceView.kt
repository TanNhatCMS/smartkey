package vn.io.tannhatcms.smartkey.ui.views

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatTextView
import org.greenrobot.eventbus.EventBus
import vn.io.tannhatcms.smartkey.AccAwayCalibration
import vn.io.tannhatcms.smartkey.AccAwayCalibrationPoints
import vn.io.tannhatcms.smartkey.AccAwayCalibrationTarget
import vn.io.tannhatcms.smartkey.AccAwayDistance
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication

/** Presets and read-only two-point calibration with a live signal gauge. */
open class AccAwayDistanceView(context: Context, attrs: AttributeSet?) : AppCompatTextView(context, attrs) {
    internal open val target = AccAwayCalibrationTarget.REMINDER
    private val titleRes get() = if (target == AccAwayCalibrationTarget.AUTO_LOCK)
        R.string.auto_lock_distance_title else R.string.acc_away_distance_title
    private val handler = Handler(Looper.getMainLooper())
    private var calibrationDialog: AlertDialog? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshText()
        setOnClickListener {
            val choices = AccAwayDistance.values()
            val labels = arrayOf(context.getString(R.string.acc_away_calibrate)) +
                choices.map { context.getString(it.labelRes) }.toTypedArray()
            val selected = if (AppSetting.getInstance().calibrationForProfile(target) != null) 0
                else AppSetting.getInstance().distanceFor(target).ordinal + 1
            AlertDialog.Builder(context)
                .setTitle(titleRes)
                .setSingleChoiceItems(labels, selected) { dialog, index ->
                    dialog.dismiss()
                    if (index == 0) startCalibration()
                    else {
                        AppSetting.getInstance().setAccAwayDistance(choices[index - 1], target)
                        refreshText()
                        notifyService()
                    }
                }
                .setNegativeButton(R.string.button_cancle, null)
                .show()
        }
    }

    private fun notifyService() = EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))

    private fun refreshText() {
        val setting = AppSetting.getInstance()
        val calibration = setting.calibrationForProfile(target)
        text = if (calibration == null) context.getString(if (target == AccAwayCalibrationTarget.AUTO_LOCK)
            R.string.auto_lock_distance_value else R.string.acc_away_distance_value,
            context.getString(setting.distanceFor(target).labelRes))
        else context.getString(R.string.acc_away_calibrated_value, calibration.near, calibration.far)
    }

    private fun startCalibration() {
        val app = if (MyApplication.isCreated) MyApplication.getInstance() else null
        if (app == null) {
            Toast.makeText(context, R.string.acc_away_calibration_connect, Toast.LENGTH_LONG).show()
            return
        }
        val token = app.activeConnectionToken()
        if (token == null || !app.hasDeviceState) {
            Toast.makeText(context, R.string.acc_away_calibration_connect, Toast.LENGTH_LONG).show()
            return
        }

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding / 2, padding, 0)
        }
        val step = TextView(context).apply { setText(R.string.acc_away_calibration_near) }
        val signal = TextView(context).apply { textSize = 24f }
        val meter = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val reference = TextView(context)
        val stability = TextView(context)
        val confirm = Button(context).apply {
            setText(R.string.acc_away_calibration_capture_near)
            isEnabled = false
        }
        layout.addView(step)
        layout.addView(signal)
        layout.addView(meter)
        layout.addView(stability)
        layout.addView(reference)
        layout.addView(confirm)
        var near: Int? = null
        val startedAt = SystemClock.elapsedRealtime()
        AccAwayCalibration.begin(token)
        notifyService()

        val dialog = AlertDialog.Builder(context)
            .setTitle(titleRes)
            .setView(layout)
            .setNegativeButton(R.string.button_cancle, null)
            .create()
        calibrationDialog = dialog
        dialog.setOnDismissListener {
            calibrationDialog = null
            handler.removeCallbacksAndMessages(null)
            if (AccAwayCalibration.session == token) {
                AccAwayCalibration.end()
                notifyService()
            }
            refreshText()
        }
        confirm.setOnClickListener {
            if (!app.isCurrentConnection(token) || AccAwayCalibration.session != token) {
                dialog.dismiss()
                return@setOnClickListener
            }
            val sample = AccAwayCalibration.reading(token, SystemClock.elapsedRealtime()).stable
                ?: return@setOnClickListener
            if (near == null) {
                near = sample
                reference.text = context.getString(R.string.acc_away_calibration_near_value, sample)
                step.setText(R.string.acc_away_calibration_far)
                confirm.setText(R.string.acc_away_calibration_capture_far)
                confirm.isEnabled = false
                // Discard near samples before the user walks to the far point.
                AccAwayCalibration.resetSamples()
            } else {
                val points = AccAwayCalibrationPoints(near!!, sample)
                if (points.thresholds() == null) {
                    Toast.makeText(context, R.string.acc_away_calibration_gap, Toast.LENGTH_LONG).show()
                    AccAwayCalibration.resetSamples()
                    return@setOnClickListener
                }
                if (AppSetting.getInstance().saveCalibration(token.mac, points, target)) dialog.dismiss()
            }
        }
        dialog.show()
        handler.post(object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                if (!app.isCurrentConnection(token) || AccAwayCalibration.session != token ||
                    SystemClock.elapsedRealtime() - startedAt > 300_000L) {
                    Toast.makeText(context, R.string.acc_away_calibration_connect, Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                    return
                }
                val reading = AccAwayCalibration.reading(token, SystemClock.elapsedRealtime())
                signal.text = reading.value?.let { context.getString(R.string.acc_away_signal_value, it) }
                    ?: context.getString(R.string.widget_status_unknown)
                meter.progress = reading.value?.let { ((it + 110) * 100 / 70).coerceIn(0, 100) } ?: 0
                stability.text = if (reading.stable != null) context.getString(R.string.acc_away_calibration_stable)
                    else context.getString(R.string.acc_away_calibration_sampling, reading.count)
                confirm.isEnabled = reading.stable != null
                handler.postDelayed(this, 350L)
            }
        })
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != View.VISIBLE) calibrationDialog?.dismiss()
    }

    override fun onDetachedFromWindow() {
        calibrationDialog?.dismiss()
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
