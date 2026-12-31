package vn.io.tannhatcms.smartkey

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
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
    private var scanPermOffered = false
    private var pwdErrorDialog: PwdErrorDialog? = null

    private var notifPermRequested = false
    private var bluetoothEnablePending = false
    private var bluetoothEnableOffered = false

    private val bluetoothEnableLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            bluetoothEnablePending = false
            // The actual adapter state, not the dialog result, is authoritative.
            refreshBluetoothState()
        }

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            notifPermRequested = false
            // Chỉ xin quyền BLE sau khi hộp thoại thông báo đã đóng: hai request
            // chồng nhau sẽ bị Android cancel và dễ hiểu nhầm thành "từ chối vĩnh viễn".
            ensureScanPermissions()
            promptBluetoothIfOff()
        }

    private val scanPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            scanPermRequested = false
            if (result.isEmpty()) return@registerForActivityResult
            val helper = BlePermissionHelper(this)
            AppService.startIfPermitted(this)
            if (helper.hasRequiredPermissions) {
                helper.onScanPermissionResult(true)
                refreshBluetoothState()
                promptBluetoothIfOff()
            } else if (helper.onScanPermissionResult(false)) {
                showPermissionSettingsDialog()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scanPermRequested = savedInstanceState?.getBoolean("scanPermRequested") == true
        scanPermOffered = savedInstanceState?.getBoolean("scanPermOffered") == true
        notifPermRequested = savedInstanceState?.getBoolean("notifPermRequested") == true
        bluetoothEnablePending = savedInstanceState?.getBoolean("bluetoothEnablePending") == true
        bluetoothEnableOffered = savedInstanceState?.getBoolean("bluetoothEnableOffered") == true
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33 &&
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

    override fun onResume() {
        super.onResume()
        AppService.startIfPermitted(this)
        blePermissionHelper = BlePermissionHelper(this)
        ensureScanPermissions()
        refreshBluetoothState()
        promptBluetoothIfOff()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("scanPermRequested", scanPermRequested)
        outState.putBoolean("scanPermOffered", scanPermOffered)
        outState.putBoolean("notifPermRequested", notifPermRequested)
        outState.putBoolean("bluetoothEnablePending", bluetoothEnablePending)
        outState.putBoolean("bluetoothEnableOffered", bluetoothEnableOffered)
        super.onSaveInstanceState(outState)
    }

    /**
     * Xin quyền bằng hộp thoại hệ thống (Activity Result). Chỉ hiện hướng dẫn
     * mở Cài đặt khi người dùng chọn "Không hỏi lại".
     */
    private fun ensureScanPermissions(userInitiated: Boolean = false) {
        blePermissionHelper = BlePermissionHelper(this)
        if (notifPermRequested) return
        if (blePermissionHelper.hasRequiredPermissions) {
            scanPermRequested = false
            scanPermOffered = false
            blePermissionHelper.onScanPermissionResult(true)
            return
        }
        if (blePermissionHelper.isScanPermissionPermanentlyDenied) {
            if (userInitiated) showPermissionSettingsDialog()
            return
        }
        if (scanPermRequested || (scanPermOffered && !userInitiated)) return
        scanPermOffered = true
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

    private fun bluetoothState(): Int? {
        if (!BlePermissionHelper(this).isConnectPermission) return null
        return try {
            getSystemService(BluetoothManager::class.java)?.adapter?.state
        } catch (_: SecurityException) {
            // Permission can be revoked while resuming.
            null
        }
    }

    private fun refreshBluetoothState() {
        if (bluetoothState() == BluetoothAdapter.STATE_ON) bluetoothEnableOffered = false
        if (!notifPermRequested && !scanPermRequested && !bluetoothEnablePending &&
            AppSetting.getInstance().bindMac.isNotBlank() && !AppSetting.getInstance().hasUsableCredential
        ) {
            onErrorMessage()
        }
        try {
            // Session lifecycle checks handle revoked permissions as well as enabled Bluetooth.
            MyApplication.getInstance().checkBluetooth()
        } catch (_: SecurityException) {
            AppLog.w("MainActivity", "Bluetooth permission unavailable")
        }
    }

    /**
     * Android 13+ blocks direct adapter.enable() for ordinary applications.
     * Ask through the system UI, once per off period unless explicitly retried.
     */
    private fun promptBluetoothIfOff(userInitiated: Boolean = false) {
        if (!BluetoothEnablePromptPolicy.shouldRequest(
                state = bluetoothState(),
                blocked = notifPermRequested || scanPermRequested || bluetoothEnablePending,
                offered = bluetoothEnableOffered,
                userInitiated = userInitiated
            )
        ) return
        bluetoothEnableOffered = true
        bluetoothEnablePending = true
        try {
            bluetoothEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (e: Exception) {
            bluetoothEnablePending = false
            AppLog.w("MainActivity", "Unable to open Bluetooth consent UI")
        }
    }

    fun requestPermission() {
        ensureScanPermissions(userInitiated = true)
        promptBluetoothIfOff(userInitiated = true)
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
