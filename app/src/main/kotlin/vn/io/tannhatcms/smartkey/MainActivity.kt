package vn.io.tannhatcms.smartkey

import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.Navigation
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.NavigationUI
import com.bigkoo.alertview.AlertView
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.databinding.ActivityMainBinding
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.ui.dashboard.PwdErrorDialog
import com.yanzhenjie.permission.AndPermission
import com.yanzhenjie.permission.runtime.Permission
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class MainActivity : AppCompatActivity(), com.bigkoo.alertview.OnItemClickListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var blePermissionHelper: BlePermissionHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 101)
        }
        promptIgnoreBatteryOptimization()
        AppBarConfiguration.Builder(R.id.navigation_home, R.id.navigation_dashboard).build()
        val navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main)
        NavigationUI.setupWithNavController(binding.navView, navController)
        window.setFlags(128, 128)
        startService(Intent(this, AppService::class.java))
    }

    private fun promptIgnoreBatteryOptimization() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(packageName)) {
                return
            }
            val sp = getSharedPreferences("save", 0)
            if (sp.getBoolean("battOptAsked", false)) {
                return
            }
            sp.edit().putBoolean("battOptAsked", true).commit()
            AlertDialog.Builder(this)
                .setTitle(R.string.batt_opt_title)
                .setMessage(R.string.batt_opt_msg)
                .setPositiveButton(R.string.batt_opt_ok) { _, _ ->
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                .setNegativeButton(R.string.button_cancle, null)
                .show()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onRestart() {
        super.onRestart()
        if (AndPermission.hasPermissions(this, Permission.ACCESS_FINE_LOCATION)) {
            Log.e("权限", "同意定位")
        } else {
            AlertView(
                resources.getString(R.string.tip_loc_1),
                resources.getString(R.string.tip_loc_2),
                null,
                arrayOf(resources.getString(R.string.button_confirm)),
                null,
                this,
                AlertView.Style.Alert,
                this
            ).show()
        }
        if (!MyApplication.getInstance().bluetoothClient!!.isBluetoothOpened) {
            AlertView(
                resources.getString(R.string.tip_bt_1),
                resources.getString(R.string.tip_bt_2),
                null,
                arrayOf(resources.getString(R.string.button_confirm)),
                null,
                this,
                AlertView.Style.Alert,
                null
            ).show()
            MyApplication.getInstance().bluetoothClient!!.openBluetooth()
        }
        requestPermission()
        MyApplication.getInstance().checkBluetooth()
    }

    override fun onItemClick(o: Any?, position: Int) {
        Log.e("dianji", "" + o?.javaClass)
        requestPermission()
    }

    override fun onResume() {
        super.onResume()
        MyApplication.getInstance().checkBluetooth()
        blePermissionHelper = BlePermissionHelper(this)
        if (AndPermission.hasPermissions(this, Permission.ACCESS_FINE_LOCATION)) {
            Log.e("权限", "同意定位")
        } else {
            AlertView(
                resources.getString(R.string.tip_loc_1),
                resources.getString(R.string.tip_loc_2),
                null,
                arrayOf(resources.getString(R.string.button_confirm)),
                null,
                this,
                AlertView.Style.Alert,
                this
            ).show()
        }
        if (!MyApplication.getInstance().bluetoothClient!!.isBluetoothOpened) {
            AlertView(
                resources.getString(R.string.tip_bt_1),
                resources.getString(R.string.tip_bt_2),
                null,
                arrayOf(resources.getString(R.string.button_confirm)),
                null,
                this,
                AlertView.Style.Alert,
                null
            ).show()
            MyApplication.getInstance().bluetoothClient!!.openBluetooth()
        }
    }

    fun requestPermission() {
        blePermissionHelper = BlePermissionHelper(this)
        blePermissionHelper.checkNOpenGps()
        blePermissionHelper.checkNOpenBl()
    }

    override fun onStart() {
        super.onStart()
        EventBus.getDefault().register(this)
    }

    override fun onStop() {
        super.onStop()
        EventBus.getDefault().unregister(this)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onMessageEvent(event: MessageEvent) {
        when (event.eventType) {
            EventType.BT_PWD_ERROR -> onErrorMessage()
            else -> {}
        }
    }

    fun onErrorMessage() {
        val pwdDialog = PwdErrorDialog.Builder(this).create()
        pwdDialog.show()
    }

    override fun getResources(): Resources {
        val resources = super.getResources()
        if (resources != null && resources.configuration.fontScale != 1.0f) {
            val configuration = resources.configuration
            configuration.fontScale = 1.0f
            resources.updateConfiguration(configuration, resources.displayMetrics)
        }
        return resources
    }
}
