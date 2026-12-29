package vn.io.tannhatcms.smartkey.ui.dashboard

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.ble.MyApplication

class NameDialog internal constructor(context: Context) : Dialog(context) {

    interface OnValueChanged {
        fun onValueChanged(z: Boolean, i: Int, i2: Int)
    }

    class Builder(context: Context) {
        private val cancleButton: Button
        private val confirmButton: Button
        private val editText: EditText
        private val mDialog = NameDialog(context)
        private val mLayout: View

        init {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            mLayout = inflater.inflate(R.layout.name_dialog, null, false)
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
            editText.setText(AppSetting.getInstance().bindDeviceName)
        }

        fun setTitle(text: String?): Builder = this

        fun setOnValueChanged(change: OnValueChanged?): Builder = this

        fun create(): NameDialog {
            cancleButton.setOnClickListener { mDialog.dismiss() }
            confirmButton.setOnClickListener {
                val newName = editText.text.toString()
                if (MyApplication.getInstance().lenzeSwitch.bleConnected == true) {
                    if (newName.isNotEmpty()) {
                        MyApplication.getInstance().setDeviceNewName(newName)
                        AppSetting.getInstance().setBindDeviceName(newName)
                    } else {
                        Toast.makeText(
                            mLayout.context,
                            mLayout.context.resources.getString(R.string.name_invalid_tips),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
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
