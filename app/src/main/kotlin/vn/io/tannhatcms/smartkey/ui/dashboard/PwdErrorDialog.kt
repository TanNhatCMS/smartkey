package vn.io.tannhatcms.smartkey.ui.dashboard

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.ble.MyApplication

class PwdErrorDialog internal constructor(context: Context) : Dialog(context) {

    interface OnValueChanged {
        fun onValueChanged(z: Boolean, i: Int, i2: Int)
    }

    class Builder(context: Context) {
        private val cancleButton: Button
        private val confirmButton: Button
        private val editText1: EditText
        private val mDialog = PwdErrorDialog(context)
        private val mLayout: View

        init {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            mLayout = inflater.inflate(R.layout.pwd_error_dialog, null, false)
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
            editText1 = mLayout.findViewById(R.id.editText1)
            PasswordToggleHelper.attach(editText1, mLayout.findViewById<ImageButton>(R.id.btn_toggle_pwd_1))
        }

        fun setTitle(text: String?): Builder = this

        fun setOnValueChanged(change: OnValueChanged?): Builder = this

        fun create(): PwdErrorDialog {
            cancleButton.setOnClickListener { mDialog.dismiss() }
            confirmButton.setOnClickListener {
                val pwd = editText1.text.toString().trim()
                if (pwd.length != 6 || !pwd.all { it.isDigit() }) {
                    Toast.makeText(
                        mLayout.context,
                        mLayout.context.resources.getString(R.string.pw_tips),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                MyApplication.getInstance().syncLocalPassword(pwd)
                Toast.makeText(
                    mLayout.context,
                    mLayout.context.resources.getString(R.string.pwd_sync_done),
                    Toast.LENGTH_SHORT
                ).show()
                mDialog.dismiss()
            }
            return mDialog
        }
    }
}
