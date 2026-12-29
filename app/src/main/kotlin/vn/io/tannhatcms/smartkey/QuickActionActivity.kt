package vn.io.tannhatcms.smartkey

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.MyApplication

/**
 * Invisible trampoline for app shortcuts / notification actions:
 * reads the "cmd" extra and sends one quick BLE command, then finishes.
 */
class QuickActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cmd = intent?.getIntExtra("cmd", -1) ?: -1
        if (cmd < 0 || !MyApplication.isCreated) {
            finish()
            return
        }
        if (!MyApplication.isConnected()) {
            Toast.makeText(this, R.string.device_no_connect, Toast.LENGTH_SHORT).show()
        } else {
            MyApplication.getInstance().sendQuickCommand(cmd)
            Toast.makeText(this, R.string.quick_action_sent, Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
