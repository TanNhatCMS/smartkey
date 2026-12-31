package vn.io.tannhatcms.smartkey

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.navigation.Navigation
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.NavigationUI
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.databinding.ActivityMainBinding
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import vn.io.tannhatcms.smartkey.ui.dashboard.PwdErrorDialog
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var blePermissionHelper: BlePermissionHelper
    private var scanPermRequested = false
    private var pwdErrorDialog: PwdErrorDialog? = null

    private var notifPermRequested = false

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            notifPermRequested = false
            // Chỉ xin quyền BLE sau khi hộp thoại thông báo đã đóng: hai request
            // chồng nhau sẽ bị Android cancel và dễ hiểu nhầm thành "từ chối vĩnh viễn".
            ensureScanPermissions()
        }

    private val scanPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            scanPermRequested = false
            if (result.isEmpty()) return@registerForActivityResult
            val helper = BlePermissionHelper(this)
            AppService.startIfPermitted(this)
            if (result.values.all { it } && helper.hasScanPermissions) {
                helper.onScanPermissionResult(true)
                MyApplication.getInstance().checkBluetooth()
                promptBluetoothIfOff()
            } else if (helper.onScanPermissionResult(false)) {
                showPermissionSettingsDialog()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermRequested = true
            notifPermLauncher.launch(arrayOf("android.permission.POST_NOTIFICATIONS"))
        }
        promptIgnoreBatteryOptimization()
        AppBarConfiguration.Builder(R.id.navigation_home, R.id.navigation_dashboard).build()
        val navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main)
        NavigationUI.setupWithNavController(binding.navView, navController)
        window.setFlags(128, 128)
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
        blePermissionHelper = BlePermissionHelper(this)
        ensureScanPermissions()
        promptBluetoothIfOff()
        MyApplication.getInstance().checkBluetooth()
    }

    override fun onResume() {
        super.onResume()
        AppService.startIfPermitted(this)
        MyApplication.getInstance().checkBluetooth()
        blePermissionHelper = BlePermissionHelper(this)
        ensureScanPermissions()
        promptBluetoothIfOff()
    }

    /**
     * Xin quyền bằng hộp thoại hệ thống (Activity Result). Chỉ hiện hướng dẫn
     * mở Cài đặt khi người dùng chọn "Không hỏi lại".
     */
    private fun ensureScanPermissions() {
        blePermissionHelper = BlePermissionHelper(this)
        if (notifPermRequested) return
        if (blePermissionHelper.hasScanPermissions) {
            scanPermRequested = false
            return
        }
        if (blePermissionHelper.isScanPermissionPermanentlyDenied || scanPermRequested) return
        scanPermRequested = true
        scanPermLauncher.launch(blePermissionHelper.scanPermissions)
    }

    private fun showPermissionSettingsDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.perm_denied_title)
            .setMessage(R.string.perm_denied_msg)
            .setPositiveButton(R.string.perm_denied_open) { _, _ ->
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            .setNegativeButton(R.string.button_cancle, null)
            .show()
    }

    /**
     * BluetoothAdapter.getState()/enable() need BLUETOOTH_CONNECT on Android
     * 12+, so skip until that runtime permission is granted instead of letting
     * the library throw SecurityException on a fresh install.
     */
    private fun promptBluetoothIfOff() {
        if (!BlePermissionHelper(this).isBlPermission) {
            return
        }
        if (MyApplication.getInstance().bluetoothClient!!.isBluetoothOpened()) {
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tip_bt_1)
            .setMessage(R.string.tip_bt_2)
            .setPositiveButton(R.string.button_confirm, null)
            .show()
        try {
            MyApplication.getInstance().bluetoothClient!!.openBluetooth()
        } catch (e: Exception) {
            AppLog.e("MainActivity", "openBluetooth failed", e)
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
        if (isFinishing || isDestroyed) return
        if (pwdErrorDialog?.isShowing == true) return
        pwdErrorDialog = PwdErrorDialog.Builder(this).create().also { it.show() }
    }

    /**
     * Vô hiệu hoá fontScale của hệ thống (app tự scale chữ). Dùng
     * applyOverrideConfiguration (không deprecated) thay cho Resources.updateConfiguration;
     * phải gọi trước super.attachBaseContext().
     */
    override fun attachBaseContext(newBase: Context) {
        val configuration = Configuration(newBase.resources.configuration)
        if (configuration.fontScale != 1.0f) {
            configuration.fontScale = 1.0f
            applyOverrideConfiguration(configuration)
        }
        super.attachBaseContext(newBase)
    }
}
