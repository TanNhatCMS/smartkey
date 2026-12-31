package vn.io.tannhatcms.smartkey.ui.home

import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.databinding.FragmentHomeBinding
import vn.io.tannhatcms.smartkey.ActivityUtil
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.BleListActivity
import vn.io.tannhatcms.smartkey.ble.LenzeSwitch
import vn.io.tannhatcms.smartkey.ble.AccPowerPolicy
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class HomeFragment : Fragment(), View.OnClickListener, View.OnTouchListener {

    private var lightDefaultLp: RelativeLayout.LayoutParams? = null

    private var autoCheckBox: ImageView? = null
    private var binding: FragmentHomeBinding? = null
    private var mediaPlayer: MediaPlayer? = null
    private var textViewPKE: TextView? = null
    var rootView: View? = null
    private var engineClickCount = 0
    private var displayedPowerCommand: Int? = null
    private val pressSessions = mutableMapOf<Int, vn.io.tannhatcms.smartkey.ble.BleSession.Token>()
    var shouldUpdateLokState = true
    var pressValue = 10
    var handlerTimer = Handler(Looper.getMainLooper())
    var longPressTime = 1000
    private val cacheSound = ArrayList<Int>()
    var ivLock = false
    var ivUnlock = false
    var ivFindCar = false
    var ivMute = false
    var ivStart = false
    var isMotoCar = false

    private val counterTask = Runnable { engineClickCount = 0 }
    private val handler = Handler(Looper.getMainLooper())
    private val runnable = Runnable {
        AppLog.d("Home", "send pressValue=$pressValue")
        val value = byteArrayOf(-91, 1, pressValue.toByte(), pressValue.toByte())
        MyApplication.getInstance().sendDataToBle(value)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        binding = FragmentHomeBinding.inflate(inflater, container, false)
        rootView = binding!!.root
        initView()
        return rootView
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pressSessions.clear()
        displayedPowerCommand = null
        handler.removeCallbacksAndMessages(null)
        handlerTimer.removeCallbacksAndMessages(null)
        binding = null
    }

    private fun startCarAnim() {
        (rootView!!.findViewById<View>(R.id.iv_car_bg) as ImageView).setImageResource(R.drawable.car_bg2)
    }

    private fun initView() {
        AppLog.d("Home", "initView")
        mediaPlayer = MediaPlayer()
        val root = rootView!!
        root.findViewById<View>(R.id.bleButton).setOnTouchListener(this)
        root.findViewById<View>(R.id.iv_lock).setOnTouchListener(this)
        root.findViewById<View>(R.id.iv_unlock).setOnTouchListener(this)
        root.findViewById<View>(R.id.iv_find_car).setOnTouchListener(this)
        root.findViewById<View>(R.id.iv_mute).setOnTouchListener(this)
        root.findViewById<View>(R.id.iv_start).setOnTouchListener(this)
        root.findViewById<View>(R.id.btn_power).setOnTouchListener(this)
        root.findViewById<View>(R.id.btn_refresh_vehicle_state).setOnClickListener {
            val app = MyApplication.getInstance()
            val message = when {
                app.activeConnectionToken() == null -> R.string.device_no_connect
                app.requestPowerStateRefresh() -> R.string.vehicle_status_refresh_requested
                else -> R.string.vehicle_status_refresh_wait
            }
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
        root.findViewById<View>(R.id.moto_car).setOnTouchListener(this)
        applyBikeImage(root.findViewById(R.id.moto_car) as ImageView)
        autoCheckBox = root.findViewById(R.id.auto_checkbox) as ImageView
        textViewPKE = root.findViewById(R.id.text_pke) as TextView
        updateUIByDeviceState()
        updateBatteryUI()
    }

    private var wavePlainBmp: android.graphics.Bitmap? = null
    private var waveLitBmp: android.graphics.Bitmap? = null

    private fun waveBitmap(lit: Boolean): android.graphics.Bitmap? {
        if (wavePlainBmp == null) {
            wavePlainBmp = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.iv_car_wave)
        }
        if (waveLitBmp == null) {
            val glow = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.iv_car_wave_glow)
            val base = wavePlainBmp!!
            val lit = android.graphics.Bitmap.createBitmap(base.width, base.height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(lit)
            canvas.drawBitmap(base, 0f, 0f, null)
            canvas.drawBitmap(glow, 0f, 0f, null)
            waveLitBmp = lit
        }
        return if (lit) waveLitBmp else wavePlainBmp
    }

    private fun applyBikeImage(target: ImageView) {
        val mode = requireContext().getSharedPreferences("save", 0)
            .getString("bikeImage", "default") ?: "default"
        when (mode) {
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
        applyBikeLight(mode)
    }

    /** Re-position the headlight-flash overlay (iv_light) for the selected bike art. */
    private fun applyBikeLight(mode: String) {
        val light = rootView?.findViewById<View>(R.id.iv_light) ?: return
        val ctx = context ?: return
        if (lightDefaultLp == null) {
            lightDefaultLp = RelativeLayout.LayoutParams(
                light.layoutParams as RelativeLayout.LayoutParams
            )
        }
        if (mode == "wave") {
            // The Wave glow is baked into the swapped bitmaps (see splashLight).
            light.visibility = View.GONE
        } else {
            light.layoutParams = RelativeLayout.LayoutParams(lightDefaultLp!!)
            light.setBackgroundResource(R.drawable.iv_car2)
            light.visibility = View.INVISIBLE
        }
    }

    override fun onClick(view: View) {
        view.id
    }

    private fun splashLight() {
        if (MyApplication.getInstance().lenzeSwitch.bleConnected != true) {
            return
        }
        if (AppSetting.getInstance().isBikeWave()) {
            // Wave: the lights are baked into the bike bitmap — swap bitmaps
            // for 250ms so the glow aligns 1:1 with the bike on any device.
            val moto = rootView!!.findViewById<View>(R.id.moto_car) as ImageView
            moto.setImageBitmap(waveBitmap(lit = true))
            handler.postDelayed({
                if (ActivityUtil.isActivityAlive(activity)) {
                    moto.setImageBitmap(waveBitmap(lit = false))
                }
            }, 250L)
            return
        }
        rootView!!.findViewById<View>(R.id.iv_light).visibility = View.VISIBLE
        handler.postDelayed({
            if (ActivityUtil.isActivityAlive(activity)) {
                rootView!!.findViewById<View>(R.id.iv_light).visibility = View.GONE
            }
        }, 200L)
    }

    private fun restoreCarBg() {
        if (MyApplication.getInstance().lenzeSwitch.isAccIsOn || MyApplication.getInstance().lenzeSwitch.isCarWoring) {
            startCarAnim()
        } else {
            (rootView!!.findViewById<View>(R.id.iv_car_bg) as ImageView).setImageResource(R.drawable.car_bg1)
        }
    }

    override fun onResume() {
        super.onResume()
        MyApplication.getInstance().checkBluetooth()
        rootView?.let { applyBikeImage(it.findViewById(R.id.moto_car) as ImageView) }
    }

    override fun onStart() {
        super.onStart()
        MyApplication.getInstance().checkBluetooth()
        EventBus.getDefault().register(this)
    }

    override fun onStop() {
        super.onStop()
        EventBus.getDefault().unregister(this)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onMessageEvent(event: MessageEvent) {
        when (event.eventType) {
            vn.io.tannhatcms.smartkey.ble.EventType.BT_UI_CHANGED -> updateUIByDeviceState()
            vn.io.tannhatcms.smartkey.ble.EventType.BT_DISCONNECTED -> updateUIByDeviceState()
            vn.io.tannhatcms.smartkey.ble.EventType.BT_LOCK_CHANGE -> onLockValueChanged()
            vn.io.tannhatcms.smartkey.ble.EventType.BT_BATTERY_GET -> updateBatteryUI()
            vn.io.tannhatcms.smartkey.ble.EventType.BT_PWD_DEFAULT -> showDefaultPwdDialog()
            else -> {}
        }
    }

    private var pwdDialogShowing = false

    private fun showDefaultPwdDialog() {
        if (pwdDialogShowing || activity == null || !isAdded) {
            return
        }
        pwdDialogShowing = true
        AlertDialog.Builder(requireActivity())
            .setTitle(R.string.pwd_default_title)
            .setMessage(R.string.pwd_default_msg)
            .setCancelable(false)
            .setPositiveButton(R.string.pwd_default_goto) { _, _ ->
                pwdDialogShowing = false
                androidx.navigation.Navigation.findNavController(
                    requireActivity(),
                    R.id.nav_host_fragment_activity_main
                ).navigate(R.id.navigation_dashboard)
            }
            .setNegativeButton(R.string.button_cancle) { _, _ -> pwdDialogShowing = false }
            .show()
    }

    private fun showBiometricEnginePrompt(token: vn.io.tannhatcms.smartkey.ble.BleSession.Token) {
        if (activity == null || !isAdded) {
            return
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_title))
            .setSubtitle(getString(R.string.biometric_subtitle))
            .setNegativeButtonText(getString(R.string.button_cancle))
            .build()
        BiometricPrompt(
            requireActivity(),
            ContextCompat.getMainExecutor(requireContext()),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val app = MyApplication.getInstance()
                    if (!isAdded || binding == null || !app.isCurrentConnection(token) || !app.hasDeviceState) return
                    app.sendQuickCommand(MyApplication.CMD_ENGINE)
                    if (context != null) {
                        Toast.makeText(context, R.string.quick_action_sent, Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (context != null) {
                        Toast.makeText(context, errString, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        ).authenticate(info)
    }

    fun updateBatteryUI() {
        val app = MyApplication.getInstance()
        AppLog.d("Home", "updateBatteryUI hasBattery=${app.hasBattery} v=${app.batteryV} level=${app.batteryLevel}")
        val root = rootView ?: return
        val batteryView = root.findViewById<vn.io.tannhatcms.smartkey.ui.views.BatteryView>(R.id.batteryView)
        val batteryText = root.findViewById<TextView>(R.id.batteryText2)
        val level = app.batteryLevel
        if (level != null) {
            batteryView.setPower(level)
            batteryView.visibility = View.VISIBLE
        } else {
            batteryView.visibility = View.GONE
        }
        val voltage = app.batteryV
        val label = voltage.takeIf { it.isNotBlank() }?.let { "${it}V" }
            ?: level?.let { "${it}%" }
        batteryText.visibility = if (label != null) View.VISIBLE else View.GONE
        batteryText.text = label.orEmpty()
    }

    fun updateUIByDeviceState() {
        AppLog.d("Home", "updateUIByDeviceState")
        val root = rootView ?: return
        val app = MyApplication.getInstance()
        val mySwitch: LenzeSwitch = app.lenzeSwitch
        updateBatteryUI()
        if (app.hasDeviceState && app.activeConnectionToken() != null) {
            (root.findViewById<View>(R.id.bleButton) as ImageView).setImageResource(R.drawable.ble_on_car8)
            if (mySwitch.isAutoOpenAndClose) {
                autoCheckBox?.setImageResource(R.drawable.car10_net_sel)
                textViewPKE?.visibility = View.VISIBLE
            } else {
                autoCheckBox?.setImageResource(R.drawable.car10_net_nor)
                textViewPKE?.visibility = View.INVISIBLE
            }
        } else {
            (root.findViewById<View>(R.id.bleButton) as ImageView).setImageResource(R.drawable.ble_off_car8)
            autoCheckBox?.setImageResource(R.drawable.car10_net_nor)
            textViewPKE?.visibility = View.INVISIBLE
        }
        (root.findViewById<View>(R.id.state2) as TextView).text =
            getString(if (mySwitch.isLocked) R.string.state_locked else R.string.state_unlocked)
        val acc = app.confirmedAccState()
        root.findViewById<vn.io.tannhatcms.smartkey.ui.views.HomeAccStatusView>(R.id.home_acc_badge).render(acc)
        (root.findViewById<View>(R.id.state3) as TextView).text = getString(
            when (acc) {
                ConfirmedSwitchState.ON -> R.string.state_acc_on
                ConfirmedSwitchState.OFF -> R.string.state_acc_off
                ConfirmedSwitchState.UNKNOWN -> R.string.state_acc_unknown
            }
        )
        displayedPowerCommand = app.powerCommandForDisplay()
        val powerLabel = getString(AccPowerPolicy.labelRes(displayedPowerCommand))
        root.findViewById<TextView>(R.id.home_power_label).text = powerLabel
        root.findViewById<View>(R.id.btn_power).apply {
            contentDescription = powerLabel
            alpha = if (displayedPowerCommand == null) 0.5f else 1f
        }
        (root.findViewById<View>(R.id.state6) as TextView).text =
            getString(when (app.confirmedEngineState()) {
                ConfirmedSwitchState.ON -> R.string.state_engine_running
                ConfirmedSwitchState.OFF -> R.string.state_engine_off
                ConfirmedSwitchState.UNKNOWN -> R.string.state_engine_unknown
            })
        (root.findViewById<View>(R.id.state7) as TextView).text =
            getString(if (mySwitch.isAutoOpenAndClose) R.string.state_auto_lock else R.string.state_manual_lock)
        // Bike-dependent header: Wave -> Honda logo image; else the text logo.
        val isWave = AppSetting.getInstance().isBikeWave()
        AppLog.d("Home", "titleLogo isWave=$isWave logo=${AppSetting.getInstance().logoString}")
        val titleLogo = root.findViewById<View>(R.id.iv_title_logo)
        titleLogo.visibility = if (isWave) View.VISIBLE else View.GONE
        val titleText = root.findViewById<View>(R.id.tv_title) as TextView
        titleText.visibility = View.VISIBLE
        titleText.text = AppSetting.getInstance().logoString
            .ifEmpty { root.context.getString(R.string.app_name) }
        if (!app.hasDeviceState || app.activeConnectionToken() == null) {
            for (id in intArrayOf(R.id.state2, R.id.state3, R.id.state6, R.id.state7)) {
                root.findViewById<View>(id).visibility = View.GONE
            }
            (root.findViewById<View>(R.id.iv_car_bg) as ImageView).setImageResource(R.drawable.car_bg1)
            (root.findViewById<View>(R.id.iv_lock) as ImageView).setImageResource(R.drawable.iv_lock_src)
            (root.findViewById<View>(R.id.iv_unlock) as ImageView).setImageResource(R.drawable.iv_unlock_src)
            return
        }
        if (!shouldUpdateLokState) {
            return
        }
        val lock = root.findViewById<View>(R.id.iv_lock) as ImageView
        val unlock = root.findViewById<View>(R.id.iv_unlock) as ImageView
        if (mySwitch.isLocked) {
            lock.setImageResource(R.drawable.iv_lock_src_red)
            unlock.setImageResource(R.drawable.iv_unlock_src)
        } else {
            lock.setImageResource(R.drawable.iv_lock_src)
            unlock.setImageResource(R.drawable.iv_unlock_src_red)
        }
    }

    fun onLockValueChanged() {
        val mySwitch: LenzeSwitch = MyApplication.getInstance().lenzeSwitch
        if (shouldUpdateLokState && MyApplication.getInstance().hasDeviceState && MyApplication.isConnected()) {
            val lock = rootView!!.findViewById<View>(R.id.iv_lock) as ImageView
            val unlock = rootView!!.findViewById<View>(R.id.iv_unlock) as ImageView
            if (mySwitch.isLocked) {
                splashLight()
                restoreCarBg()
                lock.setImageResource(R.drawable.iv_lock_src_red)
                unlock.setImageResource(R.drawable.iv_unlock_src)
            } else {
                splashLight()
                restoreCarBg()
                lock.setImageResource(R.drawable.iv_lock_src)
                unlock.setImageResource(R.drawable.iv_unlock_src_red)
            }
            if (mySwitch.isAccIsOn || mySwitch.isCarWoring) {
                startCarAnim()
            } else {
                restoreCarBg()
            }
        }
    }

    fun startPress(sendValue: Int) {
    }

    fun stopPress() {
        handlerTimer.removeCallbacks(runnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.release()
        mediaPlayer = null
    }

    private fun playSound(resId: Int, count: Int, repeatCount: Int) {
        if (!AppSetting.getInstance().isOpenSound) {
            return
        }
        if (count == 1) {
            try {
                if (!cacheSound.contains(resId)) {
                    stopPlaySound()
                    cacheSound.add(resId)
                } else if (count > 1 && !cacheSound.contains(resId)) {
                    return
                }
            } catch (e: Exception) {
                e.printStackTrace()
                return
            }
        } else if (count > 1) {
            return
        }
        try {
            val player = mediaPlayer ?: return
            val context = context ?: return
            player.reset()
            player.setDataSource(context, Uri.parse("android.resource://" + context.packageName + "/" + resId))
            player.setOnCompletionListener {
                if (!cacheSound.contains(resId)) {
                    return@setOnCompletionListener
                }
                val tmpCount = count + 1
                if (tmpCount <= repeatCount) {
                    playSound(resId, tmpCount, repeatCount)
                } else {
                    cacheSound.clear()
                }
            }
            player.prepare()
            player.start()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopPlaySound() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            player.stop()
            cacheSound.clear()
        }
    }

    private fun ivLockPress() {
        handler.postDelayed({ if (ivLock) AppLog.d("Home", "long press: iv_lock") }, longPressTime.toLong())
    }

    private fun ivUnlockPress() {
        handler.postDelayed({ if (ivUnlock) AppLog.d("Home", "long press: iv_unlock") }, longPressTime.toLong())
    }

    private fun ivFindCarPress() {
        handler.postDelayed({ if (ivFindCar) AppLog.d("Home", "long press: iv_find_car") }, longPressTime.toLong())
    }

    private fun ivMutePress() {
        handler.postDelayed({ if (ivMute) AppLog.d("Home", "long press: iv_mute") }, longPressTime.toLong())
    }

    private fun ivStartPress() {
        handler.postDelayed({ if (ivStart) AppLog.d("Home", "long press: iv_start") }, longPressTime.toLong())
    }

    private fun ivMotoCarPress() {
        handler.postDelayed({
            if (isMotoCar && MyApplication.getInstance().hasDeviceState && MyApplication.isConnected()) {
                AppLog.d("Home", "long press: moto_car")
                val root = rootView ?: return@postDelayed
                for (id in intArrayOf(R.id.state2, R.id.state3, R.id.state6, R.id.state7)) {
                    root.findViewById<View>(id).visibility = View.VISIBLE
                }
            }
        }, longPressTime.toLong())
    }

    private fun sendRelease(viewId: Int, values: ByteArray) {
        val token = pressSessions.remove(viewId) ?: return
        val app = MyApplication.getInstance()
        if (app.isCurrentConnection(token) && app.hasDeviceState) app.sendDataToBle(values)
    }

    override fun onTouch(view: View, motionEvent: MotionEvent): Boolean {
        if (motionEvent.action == MotionEvent.ACTION_DOWN) {
            AppLog.d("Home", "touch ACTION_DOWN")
            val control = view.id in intArrayOf(R.id.btn_power, R.id.iv_find_car, R.id.iv_lock, R.id.iv_mute, R.id.iv_start, R.id.iv_unlock)
            val app = MyApplication.getInstance()
            val token = app.activeConnectionToken()
            if (control) {
                pressSessions.remove(view.id)
                if (token == null || !app.hasDeviceState) {
                    Toast.makeText(context, R.string.device_no_connect, Toast.LENGTH_SHORT).show()
                    return true
                }
                if (view.id != R.id.btn_power && !(view.id == R.id.iv_start && AppSetting.getInstance().isBiometricOn)) {
                    pressSessions[view.id] = token
                }
            }
            when (view.id) {
                R.id.btn_power -> {
                    // Use the direction displayed; never interpret a stale
                    // "on" tap as "off" or the opposite.
                    val command = displayedPowerCommand
                    if (command != null && app.sendQuickCommand(command)) {
                        Toast.makeText(context, R.string.quick_action_requested, Toast.LENGTH_SHORT).show()
                    } else {
                        if (command == null) app.requestPowerStateRefresh()
                        Toast.makeText(context, R.string.power_state_unavailable, Toast.LENGTH_SHORT).show()
                        updateUIByDeviceState()
                    }
                }
                R.id.bleButton -> {
                    startActivity(Intent(context, BleListActivity::class.java))
                }
                R.id.iv_find_car -> {
                    (rootView!!.findViewById<View>(R.id.iv_find_car) as ImageView)
                        .setImageResource(R.drawable.iv_findcar_src_nor)
                    ivFindCar = true
                    AppLog.i("Home", "press: find car")
                    splashLight()
                    restoreCarBg()
                    MyApplication.getInstance().sendDataToBle(byteArrayOf(-91, 1, 4, 4))
                    ivFindCarPress()
                    startPress(4)
                }
                R.id.iv_lock -> {
                    shouldUpdateLokState = false
                    playSound(R.raw.bi_lock, 1, 1)
                    AppLog.i("Home", "press: lock")
                    ivLock = true
                    splashLight()
                    updateUIByDeviceState()
                    MyApplication.getInstance().sendDataToBle(byteArrayOf(-91, 1, 2, 2))
                    ivLockPress()
                    startPress(2)
                    (rootView!!.findViewById<View>(R.id.iv_lock) as ImageView)
                        .setImageResource(R.drawable.iv_lock_src_nor)
                    (rootView!!.findViewById<View>(R.id.iv_unlock) as ImageView)
                        .setImageResource(R.drawable.iv_unlock_src)
                }
                R.id.iv_mute -> {
                    ivMute = true
                    AppLog.i("Home", "press: mute")
                    splashLight()
                    restoreCarBg()
                    MyApplication.getInstance().sendDataToBle(byteArrayOf(-91, 1, 3, 3))
                    ivMutePress()
                    startPress(3)
                    (rootView!!.findViewById<View>(R.id.iv_mute) as ImageView)
                        .setImageResource(R.drawable.iv_mute_src_nor)
                }
                R.id.iv_start -> {
                    ivStart = true
                    (rootView!!.findViewById<View>(R.id.iv_start) as ImageView)
                        .setBackgroundResource(R.drawable.iv_start2)
                    AppLog.i("Home", "press: start")
                    splashLight()
                    restoreCarBg()
                    if (AppSetting.getInstance().isBiometricOn) {
                        token?.let { showBiometricEnginePrompt(it) }
                    } else {
                        MyApplication.getInstance().sendDataToBle(byteArrayOf(-91, 1, 6, 6))
                        ivStartPress()
                        startPress(6)
                    }
                }
                R.id.iv_unlock -> {
                    shouldUpdateLokState = false
                    ivUnlock = true
                    playSound(R.raw.bibi_unlock, 1, 1)
                    splashLight()
                    updateUIByDeviceState()
                    MyApplication.getInstance().sendDataToBle(byteArrayOf(-91, 1, 1, 1))
                    ivUnlockPress()
                    startPress(1)
                    (rootView!!.findViewById<View>(R.id.iv_lock) as ImageView)
                        .setImageResource(R.drawable.iv_lock_src)
                    (rootView!!.findViewById<View>(R.id.iv_unlock) as ImageView)
                        .setImageResource(R.drawable.iv_unlock_src_nor)
                }
                R.id.moto_car -> {
                    AppLog.d("Home", "touch: moto_car")
                    isMotoCar = true
                    ivMotoCarPress()
                }
            }
        } else if (motionEvent.action == MotionEvent.ACTION_UP || motionEvent.action == MotionEvent.ACTION_CANCEL) {
            AppLog.d("Home", "touch ACTION_UP")
            when (view.id) {
                R.id.iv_find_car -> {
                    (rootView!!.findViewById<View>(R.id.iv_find_car) as ImageView)
                        .setImageResource(R.drawable.iv_findcar_src)
                    sendRelease(view.id, byteArrayOf(-91, 1, 20, 20))
                    stopPress()
                    ivFindCar = false
                    AppLog.d("Home", "release: find car")
                }
                R.id.iv_lock -> {
                    ivLock = false
                    sendRelease(view.id, byteArrayOf(-91, 1, 18, 18))
                    AppLog.d("Home", "release: lock")
                    stopPress()
                    shouldUpdateLokState = true
                    val lockImg = rootView!!.findViewById<View>(R.id.iv_lock) as ImageView
                    if (MyApplication.getInstance().lenzeSwitch.isLocked &&
                        MyApplication.getInstance().hasDeviceState && MyApplication.isConnected()
                    ) {
                        lockImg.setImageResource(R.drawable.iv_lock_src_red)
                    } else {
                        lockImg.setImageResource(R.drawable.iv_lock_src)
                    }
                }
                R.id.iv_mute -> {
                    (rootView!!.findViewById<View>(R.id.iv_mute) as ImageView)
                        .setImageResource(R.drawable.iv_mute_src_press)
                    sendRelease(view.id, byteArrayOf(-91, 1, 19, 19))
                    stopPress()
                    ivMute = false
                    AppLog.d("Home", "release: mute")
                }
                R.id.iv_start -> {
                    (rootView!!.findViewById<View>(R.id.iv_start) as ImageView)
                        .setBackgroundResource(R.drawable.iv_start1)
                    sendRelease(view.id, byteArrayOf(-91, 1, 22, 22))
                    stopPress()
                    AppLog.d("Home", "release: start")
                    ivStart = false
                }
                R.id.iv_unlock -> {
                    sendRelease(view.id, byteArrayOf(-91, 1, 17, 17))
                    ivUnlock = false
                    stopPress()
                    AppLog.d("Home", "release: unlock")
                    shouldUpdateLokState = true
                    val unlockImg = rootView!!.findViewById<View>(R.id.iv_unlock) as ImageView
                    if (!MyApplication.getInstance().lenzeSwitch.isLocked &&
                        MyApplication.getInstance().hasDeviceState && MyApplication.isConnected()
                    ) {
                        unlockImg.setImageResource(R.drawable.iv_unlock_src_red)
                    } else {
                        unlockImg.setImageResource(R.drawable.iv_unlock_src)
                    }
                }
                R.id.moto_car -> {
                    stopPress()
                    AppLog.d("Home", "touch ACTION_UP")
                    isMotoCar = false
                }
            }
        }
        return true
    }
}
