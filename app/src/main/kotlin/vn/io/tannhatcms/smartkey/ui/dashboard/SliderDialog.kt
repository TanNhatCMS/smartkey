package vn.io.tannhatcms.smartkey.ui.dashboard

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import com.google.android.material.slider.Slider
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.MyApplication

class SliderDialog internal constructor(context: Context) : Dialog(context) {

    fun interface OnValueChanged {
        fun onValueChanged(z: Boolean, i: Int, i2: Int)
    }

    class Builder(context: Context) {
        private val cancleButton: Button
        private val confirmButton: Button
        private val mDialog = SliderDialog(context)
        private val mLayout: View
        val slider1: Slider
        val slider2: Slider
        private var onValueChangedCallback: OnValueChanged? = null
        private val textView: TextView
        private val value1Text: TextView
        private val value2Text: TextView

        init {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            mLayout = inflater.inflate(R.layout.slider_dialog, null, false)
            mDialog.addContentView(mLayout, ViewGroup.LayoutParams(-2, -2))
            mDialog.window?.let { dialogWindow ->
                val lp = dialogWindow.attributes
                lp.width = -2
                lp.height = -2
                lp.y = 0
                dialogWindow.attributes = lp
            }
            cancleButton = mLayout.findViewById(R.id.button_cancel)
            confirmButton = mLayout.findViewById(R.id.button_confirm)
            textView = mLayout.findViewById(R.id.tip_text)
            value1Text = mLayout.findViewById(R.id.value1)
            value2Text = mLayout.findViewById(R.id.value2)

            slider1 = mLayout.findViewById(R.id.picker1)
            slider1.valueFrom = 0f
            slider1.valueTo = 8f
            slider1.stepSize = 1f
            slider1.value = MyApplication.getInstance().lenzeSwitch.autoOpenDistance
                .toFloat().coerceIn(0f, 8f)

            slider2 = mLayout.findViewById(R.id.picker2)
            slider2.valueFrom = 1f
            slider2.valueTo = 9f
            slider2.stepSize = 1f
            slider2.value = MyApplication.getInstance().lenzeSwitch.autoCloseDistance
                .toFloat().coerceIn(1f, 9f)

            value1Text.text = slider1.value.toInt().toString()
            value2Text.text = slider2.value.toInt().toString()

            // Lock distance must stay above unlock distance, mirroring the original pickers.
            slider1.addOnChangeListener { _, v1, _ ->
                value1Text.text = v1.toInt().toString()
                val minLock = v1 + 1f
                if (minLock < slider2.valueTo) {
                    slider2.valueFrom = minLock
                    if (slider2.value < minLock) slider2.value = minLock
                } else {
                    // unlock at max (8): lock can only be 9 — valueFrom must
                    // stay BELOW valueTo or Material Slider throws
                    slider2.valueFrom = slider2.valueTo - 1f
                    slider2.value = slider2.valueTo
                }
                value2Text.text = slider2.value.toInt().toString()
            }
            slider2.addOnChangeListener { _, v2, _ ->
                value2Text.text = v2.toInt().toString()
            }
        }

        fun setTitle(text: String?): Builder {
            textView.text = text
            return this
        }

        fun setOnValueChanged(change: OnValueChanged?): Builder {
            onValueChangedCallback = change
            return this
        }

        fun create(): SliderDialog {
            cancleButton.setOnClickListener {
                onValueChangedCallback?.onValueChanged(false, slider1.value.toInt(), slider2.value.toInt())
                mDialog.dismiss()
            }
            confirmButton.setOnClickListener {
                mDialog.dismiss()
                onValueChangedCallback?.onValueChanged(true, slider1.value.toInt(), slider2.value.toInt())
            }
            return mDialog
        }
    }
}
