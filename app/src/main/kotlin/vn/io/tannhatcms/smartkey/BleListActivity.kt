package vn.io.tannhatcms.smartkey

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class BleListActivity : AppCompatActivity(), View.OnClickListener {

    lateinit var bindMacText: TextView
    lateinit var bleAdapter: BleAdapter
    private lateinit var blePermissionHelper: BlePermissionHelper
    private var scanPermRequested = false

    private val scanPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            scanPermRequested = false
            if (result.isEmpty()) return@registerForActivityResult
            val helper = BlePermissionHelper(this)
            if (result.values.all { it } && helper.hasScanPermissions) {
                MyApplication.getInstance().startScan(this)
            } else {
                helper.onScanPermissionResult(false)
                textView_BT_State.text = getString(R.string.perm_denied_msg)
            }
        }
    lateinit var recyclerView: RecyclerView
    lateinit var textView_BT_State: TextView
    val data: MutableList<String> = ArrayList()

    private val bleBondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "android.bluetooth.device.action.BOND_STATE_CHANGED") {
                val device = IntentCompat.getParcelableExtra(
                    intent, "android.bluetooth.device.extra.DEVICE", BluetoothDevice::class.java
                )
                val state = intent.getIntExtra("android.bluetooth.device.extra.BOND_STATE", 10)
                AppLog.i("BleList", "bond broadcast mac=${device?.address ?: ""} state=$state")
                if (state == 12 && device?.address == AppSetting.getInstance().bindMac) {
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ble_list)
        blePermissionHelper = BlePermissionHelper(this)
        EventBus.getDefault().register(this)
        initView()
        MyApplication.getInstance().checkBluetooth()
        val filter = IntentFilter()
        filter.addAction("android.bluetooth.device.action.BOND_STATE_CHANGED")
        registerReceiver(bleBondReceiver, filter)
    }

    private fun initView() {
        findViewById<View>(R.id.button_back).setOnClickListener { v -> onClick(v) }
        findViewById<View>(R.id.fresh).setOnClickListener { v -> onClick(v) }
        window.setFlags(128, 128)
        bleAdapter = BleAdapter(data)
        recyclerView = findViewById<View>(R.id.recycle) as RecyclerView
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = bleAdapter
        textView_BT_State = findViewById<View>(R.id.text_connect_state) as TextView
        bindMacText = findViewById<View>(R.id.bindInfo) as TextView
        if (AppSetting.getInstance().bindMac == "") {
            bindMacText.text = applicationContext.getString(R.string.app_unbind)
        } else {
            bindMacText.text = applicationContext.getString(R.string.app_bind) + AppSetting.getInstance().bindMac
        }
        renderSavedProfiles()
    }

    /** Saved paired bikes (multi-profile): tap to switch the active device. */
    private fun renderSavedProfiles() {
        val container = findViewById<LinearLayout>(R.id.saved_list) ?: return
        val title = findViewById<View>(R.id.saved_title) ?: return
        val profiles = AppSetting.getInstance().pairedProfiles
        title.visibility = if (profiles.isEmpty()) View.GONE else View.VISIBLE
        container.removeAllViews()
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        for (pr in profiles) {
            val active = pr.mac == AppSetting.getInstance().bindMac
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = getDrawable(R.drawable.bg_ble_item)
            row.setPadding(dp(14), dp(10), dp(14), dp(10))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(dp(12), dp(3), dp(12), dp(3))
            row.layoutParams = lp
            val icon = ImageView(this)
            icon.setImageResource(R.drawable.ic_set_bluetooth)
            icon.setColorFilter(Color.parseColor("#4DD0E1"))
            row.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)))
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            val nameView = TextView(this)
            nameView.text = pr.name.ifEmpty { getString(R.string.ble_no_name) }
            nameView.textSize = 15f
            nameView.setTextColor(getColor(R.color.settings_title))
            col.addView(nameView)
            val macView = TextView(this)
            macView.text = pr.mac
            macView.textSize = 12f
            macView.setTextColor(getColor(R.color.settings_subtitle))
            col.addView(macView)
            val colLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            colLp.leftMargin = dp(12)
            row.addView(col, colLp)
            val state = TextView(this)
            state.text = getString(if (active) R.string.ble_active else R.string.ble_switch)
            state.textSize = 11f
            state.setTextColor(getColor(if (active) R.color.settings_accent else R.color.settings_subtitle))
            row.addView(state, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            row.setOnClickListener {
                if (!active) {
                    AppSetting.getInstance().setBindMac(pr.mac)
                    if (pr.name.isNotEmpty()) {
                        AppSetting.getInstance().setBindDeviceName(pr.name)
                    }
                    MyApplication.getInstance().checkBluetooth()
                    renderSavedProfiles()
                    refreshBindInfo()
                }
            }
            container.addView(row)
        }
    }

    private fun refreshBindInfo() {
        bindMacText.text = if (AppSetting.getInstance().bindMac == "") {
            applicationContext.resources.getString(R.string.app_unbind)
        } else {
            applicationContext.resources.getString(R.string.app_bind) + AppSetting.getInstance().bindMac
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onMessageEvent(event: MessageEvent) {
        when (event.eventType) {
            EventType.BT_UI_CHANGED -> {
                refreshBindInfo()
                renderSavedProfiles()
            }
            EventType.BT_START_SCAN -> {
                textView_BT_State.text = getString(R.string.ble_scanning)
            }
            EventType.BT_END_SCAN -> {
                textView_BT_State.text =
                    if (data.isEmpty()) getString(R.string.ble_no_device) else ""
            }
            EventType.BT_UPDATE_SCAN -> runOnUiThread { refreshDevices() }
            EventType.BT_CONNECTING -> {
                val scanResult = MyApplication.getInstance().connectScanResult
                textView_BT_State.text = if (scanResult == null) {
                    getString(R.string.is_connecting)
                } else {
                    getString(R.string.is_connecting) + " " + scanResult.getName() + "  " + scanResult.getAddress()
                }
            }
            else -> {}
        }
    }

    private fun refreshDevices() {
        data.clear()
        for (key in MyApplication.getInstance().bleDeviceHashMap.keys) {
            data.add(key)
        }
        bleAdapter.notifyDataSetChanged()
        AppLog.d("BleList", "refreshDevices count=${data.size}")
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
        unregisterReceiver(bleBondReceiver)
    }

    override fun onResume() {
        super.onResume()
        if (blePermissionHelper.hasScanPermissions) {
            MyApplication.getInstance().startScan(this)
        } else if (!scanPermRequested && !blePermissionHelper.isScanPermissionPermanentlyDenied) {
            scanPermRequested = true
            textView_BT_State.text = getString(R.string.ble_scanning)
            scanPermLauncher.launch(blePermissionHelper.scanPermissions)
        } else {
            textView_BT_State.text = getString(R.string.perm_denied_msg)
        }
        renderSavedProfiles()
    }

    override fun onRestart() {
        super.onRestart()
        MyApplication.getInstance().checkBluetooth()
    }

    override fun onClick(v: View) {
        when (v.id) {
            R.id.button_back -> finish()
            R.id.fresh -> {
                if (blePermissionHelper.checkNOpenScan()) {
                    MyApplication.getInstance().startScan(this)
                }
                if (AppSetting.getInstance().bindMac == "") {
                    bindMacText.text = applicationContext.getString(R.string.app_unbind)
                } else {
                    bindMacText.text = applicationContext.getString(R.string.app_bind) + AppSetting.getInstance().bindMac
                }
            }
        }
    }
}
