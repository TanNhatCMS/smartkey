package vn.io.tannhatcms.smartkey.ui.dashboard

import android.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.app.Dialog
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.ImageView
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.databinding.FragmentDashboardBinding
import vn.io.tannhatcms.smartkey.AppService
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import vn.io.tannhatcms.smartkey.update.AppUpdater
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DashboardFragment : Fragment() {

    private val updatePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            activity?.let(AppUpdater::onInstallPermissionResult)
        }

    private val bikeImagePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            // Đọc/giải mã ảnh + ghi file là I/O nặng -> chạy nền, cập nhật UI trên main.
            Thread {
                val saved = saveBikeImage(uri)
                activity?.runOnUiThread {
                    if (saved) {
                        requireContext().getSharedPreferences("save", 0)
                            .edit().putString("bikeImage", "custom").apply()
                        refreshBikePreview()
                        setLauncherIcon(false)
                        syncBikeIconEverywhere()
                    } else {
                        Toast.makeText(context, R.string.bike_opt_gallery, Toast.LENGTH_SHORT).show()
                    }
                }
            }.start()
        }

    var auto_box: CompoundButton? = null
    private var binding: FragmentDashboardBinding? = null
    var shake_box: CompoundButton? = null
    var tv_version: TextView? = null
    var rootView: View? = null
    private var chedkedItem = 0
    var isStudyClick = false
    private var versionTapCount = 0
    private var lastVersionTap = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        binding = FragmentDashboardBinding.inflate(inflater, container, false)
        rootView = binding!!.root
        initView()
        return rootView
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    fun initView() {
        val root = rootView!!
        root.findViewById<View>(R.id.auto_open).setOnClickListener { setAutoOpen() }
        root.findViewById<View>(R.id.shake_open).setOnClickListener { setShakeOpen() }
        root.findViewById<View>(R.id.study).setOnClickListener {
            AppLog.i("Dashboard", "click: study key mode")
            isStudyClick = true
            MyApplication.getInstance().sendDataToBle(byteArrayOf(-91, 1, 7, 7))
        }
        root.findViewById<View>(R.id.borrow_car).setOnClickListener {
            PwdDialog.Builder(requireContext()).create().show()
        }
        root.findViewById<View>(R.id.borrow_car).setOnLongClickListener { showPairDialog(); true }
        root.findViewById<View>(R.id.row_sync_pwd).setOnClickListener {
            PwdErrorDialog.Builder(requireContext()).create().show()
        }
        root.findViewById<View>(R.id.logo).setOnClickListener { showLogo() }
        // 5 rapid taps -> open the debug simulator directly (no password, no bike needed)
        root.findViewById<View>(R.id.app_version).setOnClickListener {
            val now = System.currentTimeMillis()
            if (now - lastVersionTap > 3000L) {
                versionTapCount = 0
            }
            versionTapCount++
            lastVersionTap = now
            if (versionTapCount >= 5) {
                versionTapCount = 0
                startActivity(Intent(context, vn.io.tannhatcms.smartkey.ui.debug.DebugActivity::class.java))
            }
        }
        root.findViewById<View>(R.id.app_version).setOnLongClickListener {
            debugDialog()
            true
        }
        root.findViewById<View>(R.id.deviceName).setOnClickListener { showName() }
        root.findViewById<View>(R.id.ble_scan).setOnClickListener {
            startActivity(Intent(context, vn.io.tannhatcms.smartkey.BleListActivity::class.java))
        }
        val parkCheck = root.findViewById<View>(R.id.checkbox_park) as com.google.android.material.switchmaterial.SwitchMaterial
        parkCheck.isChecked = AppSetting.getInstance().isParkLocationOn
        parkCheck.setOnCheckedChangeListener { _, b ->
            AppSetting.getInstance().setBooleanPref("isParkLocationOn", b)
            if (b) {
                vn.io.tannhatcms.smartkey.AppService.captureParkLocationNow()
                Toast.makeText(context, R.string.park_captured_hint, Toast.LENGTH_SHORT).show()
            }
        }
        root.findViewById<View>(R.id.row_park).setOnClickListener { showParkDialog() }
        root.findViewById<View>(R.id.row_theme).setOnClickListener { showThemeDialog() }
        root.findViewById<View>(R.id.row_bike).setOnClickListener { showBikeImageDialog() }
        root.findViewById<View>(R.id.row_blelog).setOnClickListener {
            startActivity(Intent(context, vn.io.tannhatcms.smartkey.ui.debug.BleLogActivity::class.java))
        }
        root.findViewById<View>(R.id.row_applog).setOnClickListener {
            startActivity(Intent(context, vn.io.tannhatcms.smartkey.ui.debug.AppLogActivity::class.java))
        }
        root.findViewById<View>(R.id.row_update).setOnClickListener {
            activity?.let { host ->
                AppUpdater.checkAndPrompt(host) { intent -> updatePermissionLauncher.launch(intent) }
            }
        }
        auto_box = root.findViewById(R.id.checkbox_auto) as CompoundButton
        shake_box = root.findViewById(R.id.checkbox_shake) as CompoundButton
        tv_version = root.findViewById(R.id.tv_version) as TextView
        tv_version!!.text = getVersionName(context)
        auto_box!!.isChecked = MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose
        auto_box!!.setOnCheckedChangeListener { _, b ->
            if (!MyApplication.getInstance().lenzeSwitch.bleConnected!!) {
                Toast.makeText(context, requireContext().resources.getString(R.string.device_no_connect), Toast.LENGTH_SHORT)
                    .show()
                auto_box!!.isChecked = !b
            } else {
                if (b) {
                    shake_box!!.isChecked = false
                    if (!MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose) {
                        setAutoOpen()
                    }
                    MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose = true
                    return@setOnCheckedChangeListener
                }
                MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose = false
                AppLog.i("Dashboard", "auto lock cancelled")
                MyApplication.getInstance().sendDataToBle(byteArrayOf(-93, 1, 0, 0))
            }
        }
        val soundCheck = root.findViewById<View>(R.id.opt_sound_check_box) as CompoundButton
        soundCheck.isChecked = AppSetting.getInstance().isOpenSound
        soundCheck.setOnCheckedChangeListener { _, b ->
            AppSetting.getInstance().setOpenSound(b)
        }

        val bioCheck = root.findViewById<View>(R.id.checkbox_biometric) as CompoundButton
        bioCheck.isChecked = AppSetting.getInstance().isBiometricOn
        bioCheck.setOnCheckedChangeListener { _, b ->
            AppSetting.getInstance().setBooleanPref("isBiometricOn", b)
        }

        val walkCheck = root.findViewById<View>(R.id.checkbox_walkaway) as CompoundButton
        walkCheck.isChecked = AppSetting.getInstance().isWalkAwayLockOn
        walkCheck.setOnCheckedChangeListener { _, b ->
            AppSetting.getInstance().setBooleanPref("isWalkAwayLockOn", b)
            EventBus.getDefault().post(vn.io.tannhatcms.smartkey.ble.MessageEvent(vn.io.tannhatcms.smartkey.ble.EventType.BT_UI_CHANGED, null))
        }

        val batteryRow = root.findViewById<View>(R.id.row_battery_check)
        val batteryCheck = root.findViewById<View>(R.id.checkbox_battery_check) as CompoundButton
        batteryCheck.isChecked = AppSetting.getInstance().isBatteryCheckOn
        batteryCheck.setOnCheckedChangeListener { _, checked ->
            AppSetting.getInstance().setBooleanPref("isBatteryCheckOn", checked)
        }
        batteryRow.setOnClickListener { batteryCheck.toggle() }

        val controlsRow = root.findViewById<View>(R.id.row_device_controls)
        val controlsCheck = root.findViewById<View>(R.id.checkbox_device_controls) as CompoundButton
        if (!vn.io.tannhatcms.smartkey.SmartKeyControlsService.isSupported()) {
            controlsRow.visibility = View.GONE
        } else {
            controlsCheck.isChecked =
                vn.io.tannhatcms.smartkey.SmartKeyControlsService.isEnabled(requireContext())
            controlsCheck.setOnCheckedChangeListener { _, b ->
                vn.io.tannhatcms.smartkey.SmartKeyControlsService.setEnabled(requireContext(), b)
            }
            controlsRow.setOnClickListener { controlsCheck.toggle() }
        }

        refreshVehicleHeader()
        refreshSettingSummaries()
    }

    /** Swap the launcher icon to match the selected bike (Wave <-> default). */
    private fun setLauncherIcon(useWave: Boolean) {
        try {
            val pm = requireContext().packageManager
            fun comp(name: String) = ComponentName(requireContext().packageName, name)
            pm.setComponentEnabledSetting(
                comp("vn.io.tannhatcms.smartkey.LauncherDefault"),
                if (useWave) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                comp("vn.io.tannhatcms.smartkey.LauncherWave"),
                if (useWave) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (e: Exception) {
            AppLog.e("BikeImage", "launcher icon swap failed", e)
        }
    }

    /** Re-render notification + widget icons after a bike change. */
    private fun syncBikeIconEverywhere() {
        org.greenrobot.eventbus.EventBus.getDefault()
            .post(vn.io.tannhatcms.smartkey.ble.MessageEvent(
                vn.io.tannhatcms.smartkey.ble.EventType.BT_UI_CHANGED, null))
    }

    private fun currentBikeMode(): String =
        requireContext().getSharedPreferences("save", 0).getString("bikeImage", "default") ?: "default"

    private fun showBikeImageDialog() {
        val dlg = Dialog(requireContext())
        val layout = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_bike_image, null, false)
        dlg.addContentView(
            layout,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        dlg.window?.let { w ->
            val lp = w.attributes
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            w.attributes = lp
        }
        val sp = requireContext().getSharedPreferences("save", 0)
        val initialMode = currentBikeMode()
        val checks = intArrayOf(
            R.id.check_bike_default, R.id.check_bike_wave, R.id.check_bike_gallery
        )
        fun syncChecks() {
            val idx = when (currentBikeMode()) {
                "wave" -> 1
                "custom" -> 2
                else -> 0
            }
            for (i in checks.indices) {
                layout.findViewById<View>(checks[i]).visibility =
                    if (i == idx) View.VISIBLE else View.GONE
            }
        }
        syncChecks()
        fun applyBikeMode(mode: String) {
            sp.edit().putString("bikeImage", mode).apply()
            when (mode) {
                "wave" -> if (AppSetting.getInstance().logoString.isBlank()) {
                    AppSetting.getInstance().setLogoString("Wave Alpha")
                }
                else -> if (AppSetting.getInstance().logoString == "Wave Alpha") {
                    AppSetting.getInstance().setLogoString("")
                }
            }
            syncChecks()
            refreshBikePreview()
            setLauncherIcon(mode == "wave")
            syncBikeIconEverywhere()
        }
        layout.findViewById<View>(R.id.row_bike_default).setOnClickListener { applyBikeMode("default") }
        layout.findViewById<View>(R.id.row_bike_wave).setOnClickListener { applyBikeMode("wave") }
        layout.findViewById<View>(R.id.row_bike_gallery).setOnClickListener {
            dlg.dismiss()
            try {
                bikeImagePicker.launch(arrayOf("image/*"))
            } catch (e: Exception) {
                Toast.makeText(context, R.string.bike_opt_gallery, Toast.LENGTH_SHORT).show()
            }
        }
        layout.findViewById<View>(R.id.button_ok).setOnClickListener { dlg.dismiss() }
        layout.findViewById<View>(R.id.button_cancel).setOnClickListener {
            applyBikeMode(initialMode)
            dlg.dismiss()
        }
        dlg.show()
    }

    private fun refreshBikePreview() {
        val root = view ?: rootView ?: return
        root.findViewById<ImageView>(R.id.img_bike_preview)?.let { applyBikeImageTo(it) }
        root.findViewById<ImageView>(R.id.img_header_bike)?.let { applyBikeImageTo(it) }
    }

    private fun refreshVehicleHeader() {
        val root = view ?: rootView ?: return
        val s = AppSetting.getInstance()
        val app = MyApplication.getInstance()
        val connected = app.lenzeSwitch.bleConnected == true
        val mac = s.bindMac

        root.findViewById<TextView>(R.id.tv_header_name)?.text =
            s.bindDeviceName.ifBlank { getString(R.string.app_name) }
        root.findViewById<TextView>(R.id.tv_header_mac)?.text =
            mac.ifBlank { getString(R.string.device_no_connect) }

        root.findViewById<TextView>(R.id.tv_header_status)?.apply {
            text = getString(
                if (connected) R.string.settings_status_connected
                else R.string.settings_status_disconnected
            )
            setTextColor(
                requireContext().getColor(
                    if (connected) R.color.settings_status_on else R.color.settings_status_off
                )
            )
            setBackgroundResource(
                if (connected) R.drawable.bg_status_pill_on else R.drawable.bg_status_pill_off
            )
        }

        root.findViewById<TextView>(R.id.tv_header_battery)?.apply {
            val parts = listOfNotNull(
                app.batteryV.takeIf { it.isNotBlank() }?.let { "${it}V" },
                app.batteryLevel?.let { "${it}%" }
            )
            if (connected && parts.isNotEmpty()) {
                text = parts.joinToString(" • ")
                visibility = View.VISIBLE
            } else {
                text = ""
                visibility = View.GONE
            }
        }
    }

    private fun refreshSettingSummaries() {
        val root = view ?: rootView ?: return
        val sp = requireContext().getSharedPreferences("save", 0)
        val mode = sp.getInt("themeMode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        val modeLabel = when (mode) {
            AppCompatDelegate.MODE_NIGHT_YES -> getString(R.string.theme_dark)
            AppCompatDelegate.MODE_NIGHT_NO -> getString(R.string.theme_light)
            else -> getString(R.string.theme_system)
        }
        root.findViewById<TextView>(R.id.tv_theme_value)?.text = modeLabel

        val s = AppSetting.getInstance()
        root.findViewById<TextView>(R.id.tv_device_name_value)?.text =
            s.bindDeviceName.ifBlank { getString(R.string.name_change2) }
        root.findViewById<TextView>(R.id.tv_logo_value)?.text =
            s.logoString.ifBlank { getString(R.string.logo_change2) }
    }

    private fun applyBikeImageTo(target: ImageView) {
        when (currentBikeMode()) {
            "wave" -> target.setImageResource(R.drawable.iv_car_wave)
            "custom" -> {
                val f = requireContext().getFileStreamPath("bike_custom.jpg")
                if (f.exists()) {
                    target.setImageBitmap(BitmapFactory.decodeFile(f.absolutePath))
                } else {
                    target.setImageResource(R.drawable.iv_car1)
                }
            }
            else -> target.setImageResource(R.drawable.iv_car1)
        }
    }

    private fun saveBikeImage(uri: Uri): Boolean {
        return try {
            val bytes = requireContext().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return false
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1024 || bounds.outHeight / (sample * 2) >= 1024) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return false
            requireContext().openFileOutput("bike_custom.jpg", Context.MODE_PRIVATE).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            true
        } catch (e: Exception) {
                AppLog.e("BikeImage", "save failed", e)
            false
        }
    }

    private fun showThemeDialog() {
        val sp = requireContext().getSharedPreferences("save", 0)
        val saved = sp.getInt("themeMode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        val checked = when (saved) {
            AppCompatDelegate.MODE_NIGHT_YES -> 1
            AppCompatDelegate.MODE_NIGHT_NO -> 2
            else -> 0
        }
        val modes = arrayOf(
            getString(R.string.theme_system),
            getString(R.string.theme_dark),
            getString(R.string.theme_light)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.setting_theme)
            .setSingleChoiceItems(modes, checked) { dialog, which ->
                val mode = when (which) {
                    1 -> AppCompatDelegate.MODE_NIGHT_YES
                    2 -> AppCompatDelegate.MODE_NIGHT_NO
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
                sp.edit().putInt("themeMode", mode).commit()
                AppCompatDelegate.setDefaultNightMode(mode)
                dialog.dismiss()
                activity?.recreate()
            }
            .setNegativeButton(R.string.button_cancle, null)
            .show()
    }

    private fun updateParkTimeLabel() {
        val s = AppSetting.getInstance()
        val label = rootView!!.findViewById<View>(R.id.text_park_time) as TextView
        if (s.parkTime != 0L) {
            label.text = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(s.parkTime))
        }
    }

    private fun showParkDialog() {
        val s = AppSetting.getInstance()
        if (s.parkTime == 0L) {
            Toast.makeText(context, R.string.park_none, Toast.LENGTH_LONG).show()
            return
        }
        val dlg = Dialog(requireContext())
        val layout = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_park, null, false)
        dlg.addContentView(
            layout,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        dlg.window?.let { w ->
            val lp = w.attributes
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            w.attributes = lp
        }
        val timeText = layout.findViewById<TextView>(R.id.park_time_text)
        timeText.text = getString(
            R.string.park_info,
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(s.parkTime))
        )
        layout.findViewById<View>(R.id.button_open_map).setOnClickListener {
            val uri = Uri.parse("geo:" + s.parkLat + "," + s.parkLng + "?q=" + s.parkLat + "," + s.parkLng)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e: Exception) {
                Toast.makeText(context, R.string.park_no_map, Toast.LENGTH_SHORT).show()
            }
            dlg.dismiss()
        }
        layout.findViewById<View>(R.id.button_cancel).setOnClickListener { dlg.dismiss() }
        dlg.show()
    }

    fun setAutoOpen() {
        if (MyApplication.getInstance().lenzeSwitch.bleConnected != true) {
            Toast.makeText(context, requireContext().resources.getString(R.string.device_no_connect), Toast.LENGTH_SHORT)
                .show()
            auto_box!!.isChecked = MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose
        } else {
            val sliderDialog = SliderDialog.Builder(requireContext())
                .setOnValueChanged { isAuto, value1, value2 ->
                    if (!isAuto) {
                        auto_box!!.isChecked = false
                        MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose = false
                        AppLog.i("Dashboard", "auto lock cancelled")
                        MyApplication.getInstance().sendDataToBle(byteArrayOf(-93, 1, 0, 0))
                        return@setOnValueChanged
                    }
                    MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose = true
                    MyApplication.getInstance().lenzeSwitch.autoOpenDistance = value1
                    MyApplication.getInstance().lenzeSwitch.autoCloseDistance = value2
                    MyApplication.getInstance().sendDataToBle(byteArrayOf(-93, 1, 1, 1))
                    val value4 = byteArrayOf(-92, 2, value1.toByte(), value2.toByte(), (value1 + value2).toByte())
                    AppLog.i("Dashboard", "set auto distances open=$value1 close=$value2")
                    Thread {
                        try {
                            Thread.sleep(500L)
                            MyApplication.getInstance().sendDataToBle(value4)
                        } catch (e: InterruptedException) {
                            e.printStackTrace()
                        }
                    }.start()
                    auto_box!!.isChecked = true
                }
                .create()
            sliderDialog.show()
        }
    }

    fun setShakeOpen() {
        val builder = MaterialAlertDialogBuilder(requireContext())
        builder.setTitle(R.string.shake_sensitivity_title)
        val cities = arrayOf(
            getString(R.string.shake_light),
            getString(R.string.shake_medium),
            getString(R.string.shake_strong)
        )
        chedkedItem = AppSetting.getInstance().shakeLevel
        builder.setSingleChoiceItems(cities, chedkedItem) { dialog, which ->
            Toast.makeText(context, getString(R.string.shake_selected, cities[which]), Toast.LENGTH_SHORT).show()
            chedkedItem = which
            dialog.dismiss()
            AppSetting.getInstance().setShakeLevel(which, true)
            shake_box!!.isChecked = true
            AppLog.i("Dashboard", "shake sensitivity=$which")
            MyApplication.getInstance().lenzeSwitch.isAutoOpenAndClose = false
            MyApplication.getInstance().sendDataToBle(byteArrayOf(-93, 1, 0, 0))
        }
        builder.create().show()
    }

    fun showPairDialog() {
        val pairDialog = PairDialog.Builder(requireContext()).create()
        pairDialog.show()
    }

    fun showLogo() {
        val pwdDialog = LogoDialog.Builder(requireContext()).create()
        pwdDialog.show()
    }

    fun showName() {
        val pwdDialog = NameDialog.Builder(requireContext()).create()
        pwdDialog.show()
    }

    fun debugDialog() {
        val pwdDialog = PwdDialogDebug.Builder(requireContext()).create()
        pwdDialog.show()
    }


    override fun onStart() {
        super.onStart()
        EventBus.getDefault().register(this)
        MyApplication.getInstance().checkBluetooth()
    }

    override fun onResume() {
        super.onResume()
        refreshBikePreview()
        refreshVehicleHeader()
        refreshSettingSummaries()
        MyApplication.getInstance().checkBluetooth()
        isStudyClick = false
    }

    override fun onStop() {
        super.onStop()
        EventBus.getDefault().unregister(this)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onMessageEvent(event: MessageEvent) {
        when (event.eventType) {
            vn.io.tannhatcms.smartkey.ble.EventType.BT_CONNECTED,
            vn.io.tannhatcms.smartkey.ble.EventType.BT_DISCONNECTED,
            vn.io.tannhatcms.smartkey.ble.EventType.BT_UI_CHANGED,
            vn.io.tannhatcms.smartkey.ble.EventType.BT_BATTERY_GET -> {
                refreshVehicleHeader()
                refreshSettingSummaries()
            }
            vn.io.tannhatcms.smartkey.ble.EventType.BT_CHANGE_PWD_SUCCEED ->
                Toast.makeText(context, resources!!.getString(R.string.pw_modify_s_tips), Toast.LENGTH_SHORT).show()
            vn.io.tannhatcms.smartkey.ble.EventType.STUDY_SUCCEED ->
                if (isStudyClick) {
                    rootView!!.findViewById<View>(R.id.study).setBackgroundColor(-0xff01)
                }
            else -> {}
        }
    }

    companion object {
        @JvmStatic
        fun getVersionName(context: Context?): String? {
            return try {
                val ctx = context ?: return null
                val packageInfo = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
                packageInfo.versionName
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}
