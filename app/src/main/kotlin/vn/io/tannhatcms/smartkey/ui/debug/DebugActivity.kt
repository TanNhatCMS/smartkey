package vn.io.tannhatcms.smartkey.ui.debug

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.greenrobot.eventbus.EventBus
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.BleLogStore
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import java.util.Locale

/**
 * Debug screen: raw frame sender + a vehicle simulator that fakes device
 * state/events so the UI can be tested without a real bike.
 */
class DebugActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_debug)
        initView()
    }

    fun initView() {
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        val editText = findViewById<EditText>(R.id.editText)
        findViewById<View>(R.id.send).setOnClickListener {
            val value = editText.text.toString().toInt()
            val value2 = byteArrayOf(-91, 1, value.toByte(), value.toByte())
            MyApplication.getInstance().sendDataToBle(value2)
        }
        findViewById<View>(R.id.sim_open_log).setOnClickListener {
            startActivity(Intent(this, BleLogActivity::class.java))
        }
        findViewById<View>(R.id.sim_fake_scan).setOnClickListener {
            // startScan() clears the device map when the pairing screen opens,
            // so inject AFTER a delay (open Ghép đôi within ~5s).
            Toast.makeText(this, R.string.sim_fake_scan, Toast.LENGTH_LONG).show()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                AppLog.i("Debug", "injecting fake scan devices")
                val app = MyApplication.getInstance()
                val adapter = getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
                    ?: return@postDelayed
                for (mac in arrayOf("FF:23:34:56:7C:55", "FF:AA:BB:CC:DD:EE")) {
                    if (!app.bleDeviceHashMap.containsKey(mac)) {
                        val dev = adapter.getRemoteDevice(mac)
                        app.bleDeviceHashMap[mac] =
                            com.inuker.bluetooth.library.search.SearchResult(dev, -55, null)
                    }
                }
                org.greenrobot.eventbus.EventBus.getDefault()
                    .post(MessageEvent(EventType.BT_UPDATE_SCAN, null))
            }, 5000L)
        }
        bindSim(R.id.sim_connect, "Kết nối") { app ->
            val sw = app.lenzeSwitch
            sw.bleConnected = true
            sw.deviceMac = "FF:23:34:56:7C:55"
            sw.isLocked = true
            EventType.BT_CONNECTED
        }
        bindSim(R.id.sim_disconnect, "Ngắt kết nối") { app ->
            app.lenzeSwitch.bleConnected = false
            EventType.BT_DISCONNECTED
        }
        bindSim(R.id.sim_lock, "Khóa xe") { app ->
            app.lenzeSwitch.isLocked = true
            EventType.BT_LOCK_CHANGE
        }
        bindSim(R.id.sim_unlock, "Mở khóa") { app ->
            app.lenzeSwitch.isLocked = false
            EventType.BT_LOCK_CHANGE
        }
        bindSim(R.id.sim_acc_on, "ACC bật") { app ->
            app.lenzeSwitch.isAccIsOn = true
            EventType.BT_LOCK_CHANGE
        }
        bindSim(R.id.sim_acc_off, "ACC tắt") { app ->
            app.lenzeSwitch.isAccIsOn = false
            EventType.BT_LOCK_CHANGE
        }
        bindSim(R.id.sim_engine_on, "Nổ máy") { app ->
            app.lenzeSwitch.isCarWoring = true
            EventType.BT_LOCK_CHANGE
        }
        bindSim(R.id.sim_engine_off, "Tắt máy") { app ->
            app.lenzeSwitch.isCarWoring = false
            app.lenzeSwitch.isAccIsOn = false
            EventType.BT_LOCK_CHANGE
        }
        bindSim(R.id.sim_battery, "Pin") { app ->
            val level = (10..100).random()
            app.batteryLevel = level
            app.hasBattery = true
            app.batteryV = String.format(Locale.US, "%.1f", 9.5 + level * 0.036)
            EventType.BT_BATTERY_GET
        }
        bindSim(R.id.sim_pwd_error, "Sai mật khẩu") { _ -> EventType.BT_PWD_ERROR }
        bindSim(R.id.sim_pwd_default, "MK mặc định") { _ -> EventType.BT_PWD_DEFAULT }
    }

    private fun bindSim(viewId: Int, label: String, action: (MyApplication) -> EventType) {
        findViewById<View>(viewId).setOnClickListener {
            if (!MyApplication.isCreated) {
                return@setOnClickListener
            }
            val app = MyApplication.getInstance()
            val event = action(app)
            BleLogStore.add("SIM", byteArrayOf(0), "Giả lập: $label")
            EventBus.getDefault().post(MessageEvent(event, null))
            Toast.makeText(
                this, getString(R.string.sim_toast, label), Toast.LENGTH_SHORT
            ).show()
        }
    }
}
