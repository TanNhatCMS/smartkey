package vn.io.tannhatcms.smartkey.ui.dashboard

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ui.debug.DebugActivity

class PwdDialogDebug internal constructor(context: Context) : Dialog(context) {

    interface OnValueChanged {
        fun onValueChanged(z: Boolean, i: Int, i2: Int)
    }

    class Builder(context: Context) {
        private val cancleButton: Button
        private val confirmButton: Button
        private val editText1: EditText
        private val mDialog = PwdDialogDebug(context)
        private val mLayout: View

        init {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            mLayout = inflater.inflate(R.layout.pwd_dialog_debug, null, false)
            mDialog.addContentView(mLayout, ViewGroup.LayoutParams(-2, -2))
            mDialog.window?.let { dialogWindow ->
                val lp = dialogWindow.attributes
                lp.width = -2
                lp.height = -2
                dialogWindow.attributes = lp
            }
            cancleButton = mLayout.findViewById(R.id.button_cancel)
            confirmButton = mLayout.findViewById(R.id.button_confirm)
            editText1 = mLayout.findViewById(R.id.editText1)
            PasswordToggleHelper.attach(editText1, mLayout.findViewById<ImageButton>(R.id.btn_toggle_pwd_1))
        }

        fun setTitle(text: String?): Builder = this

        fun setOnValueChanged(change: OnValueChanged?): Builder = this

        fun create(): PwdDialogDebug {
            cancleButton.setOnClickListener { mDialog.dismiss() }
            confirmButton.setOnClickListener {
                if (editText1.text.toString().contains("112233")) {
                    mLayout.context.startActivity(Intent(mLayout.context, DebugActivity::class.java))
                }
                mDialog.dismiss()
            }
            return mDialog
        }
    }
}
