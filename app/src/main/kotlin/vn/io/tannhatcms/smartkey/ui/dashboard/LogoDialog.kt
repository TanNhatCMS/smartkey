package vn.io.tannhatcms.smartkey.ui.dashboard

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.AppSetting

class LogoDialog internal constructor(context: Context) : Dialog(context) {

    interface OnValueChanged {
        fun onValueChanged(z: Boolean, i: Int, i2: Int)
    }

    class Builder(context: Context) {
        private val cancleButton: Button
        private val confirmButton: Button
        private val editText: EditText
        private val mDialog = LogoDialog(context)
        private val mLayout: View

        init {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            mLayout = inflater.inflate(R.layout.logo_dialog, null, false)
            mDialog.addContentView(mLayout, ViewGroup.LayoutParams(-1, -2))
            mDialog.window?.let { dialogWindow ->
                val lp = dialogWindow.attributes
                lp.width = -1
                lp.height = -2
                lp.y = 0
                dialogWindow.attributes = lp
            }
            cancleButton = mLayout.findViewById(R.id.button_cancel)
            confirmButton = mLayout.findViewById(R.id.button_confirm)
            editText = mLayout.findViewById(R.id.editText)
            editText.setText(AppSetting.getInstance().logoString)
        }

        fun setTitle(text: String?): Builder = this

        fun setOnValueChanged(change: OnValueChanged?): Builder = this

        fun create(): LogoDialog {
            cancleButton.setOnClickListener { mDialog.dismiss() }
            confirmButton.setOnClickListener {
                AppSetting.getInstance().setLogoString(editText.text.toString())
                mDialog.dismiss()
            }
            return mDialog
        }
    }
}
