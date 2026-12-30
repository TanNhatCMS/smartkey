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
import vn.io.tannhatcms.smartkey.log.AppLog

class PwdDialog internal constructor(context: Context) : Dialog(context) {

    interface OnValueChanged {
        fun onValueChanged(z: Boolean, i: Int, i2: Int)
    }

    class Builder(context: Context) {
        private val cancleButton: Button
        private val confirmButton: Button
        private val editText1: EditText
        private val editText2: EditText
        private val mDialog = PwdDialog(context)
        private val mLayout: View

        init {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            mLayout = inflater.inflate(R.layout.pwd_dialog, null, false)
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
            editText2 = mLayout.findViewById(R.id.editText2)
            PasswordToggleHelper.attach(editText1, mLayout.findViewById<ImageButton>(R.id.btn_toggle_pwd_1))
            PasswordToggleHelper.attach(editText2, mLayout.findViewById<ImageButton>(R.id.btn_toggle_pwd_2))
        }

        fun setTitle(text: String?): Builder = this

        fun setOnValueChanged(change: OnValueChanged?): Builder = this

        fun create(): PwdDialog {
            cancleButton.setOnClickListener { mDialog.dismiss() }
            confirmButton.setOnClickListener {
                if (MyApplication.getInstance().lenzeSwitch.bleConnected == true) {
                    val oldPwd = editText1.text.toString().trim()
                    val newPwd = editText2.text.toString().trim()
                    // Never log the password: AppLog persists to a shareable file.
                    AppLog.d("PwdDialog", "new password entered, length=${newPwd.length}")
                    if (oldPwd.length != 6 || !oldPwd.all { it.isDigit() } ||
                        newPwd.length != 6 || !newPwd.all { it.isDigit() }
                    ) {
                        Toast.makeText(
                            mLayout.context,
                            mLayout.context.resources.getString(R.string.pw_tips),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@setOnClickListener
                    }
                    MyApplication.getInstance().setPassword(
                        newPwd,
                        oldPwd,
                        AppSetting.getInstance().password
                    )
                } else {
                    Toast.makeText(
                        mLayout.context,
                        mLayout.context.resources.getString(R.string.device_no_connect),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                mDialog.dismiss()
            }
            return mDialog
        }
    }
}
