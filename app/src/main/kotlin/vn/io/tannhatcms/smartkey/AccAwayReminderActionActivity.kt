package vn.io.tannhatcms.smartkey

import android.app.AlertDialog
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import vn.io.tannhatcms.smartkey.ble.MyApplication

/**
 * Only a tap on the app-owned reminder may enter this private activity.
 * An explicit parked-bike acknowledgement is required if engine telemetry
 * cannot confirm OFF. Neither a signal trend nor a disconnect sends a command.
 */
class AccAwayReminderActionActivity : FragmentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var session: BleSession.Token? = null
    private var authorization: QuickActionAuthorization? = null
    private var lockAfter = false
    private var pendingTap = false
    private var acknowledgedParked = false
    private var startedAt = 0L
    private var confirmation: AlertDialog? = null
    private var progress: AlertDialog? = null
    private var lockDeadline = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState != null || !MyApplication.isCreated || intent.action != ACTION) {
            finish()
            return
        }
        val app = MyApplication.getInstance()
        val token = app.activeConnectionToken()
        if (token == null || !unlocked() || !AppSetting.getInstance().isAccAwayReminderOn ||
            !AccAwayNoticeActions.mayRequestOff(app.confirmedAccState(), app.confirmedEngineState()) ||
            !app.canDispatchQuickCommand(MyApplication.CMD_POWER_OFF) ||
            !AccAwayNoticeActions.consume(intent.getStringExtra(EXTRA_NOTICE), token, SystemClock.elapsedRealtime())
        ) {
            unavailable()
            return
        }
        session = token
        lockAfter = intent.getBooleanExtra(EXTRA_LOCK, false)
        startedAt = SystemClock.elapsedRealtime()
        authorization = QuickActionAuthorization(MyApplication.CMD_POWER_OFF, token.mac,
            AppSetting.getInstance().isBiometricOn)
        // The heads-up action is already a deliberate gesture if OFF is reported.
        // Unknown engine telemetry requires an explicit parked-bike acknowledgement.
        if (app.confirmedEngineState() == ConfirmedSwitchState.OFF) {
            pendingTap = true
        } else {
            confirmation = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(if (lockAfter) R.string.acc_away_action_off_lock else R.string.acc_away_action_off)
                .setMessage(R.string.acc_away_action_warning)
                .setNegativeButton(R.string.button_cancle) { _, _ -> finish() }
                .setPositiveButton(R.string.acc_away_action_stopped) { _, _ ->
                    acknowledgedParked = true
                    continueTap()
                }
                .setOnCancelListener { finish() }
                .create().also { dialog ->
                    dialog.show()
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                        filterTouchesWhenObscured = true
                        setOnTouchListener { _, event ->
                            event.flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED != 0
                        }
                    }
                }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        if (pendingTap) {
            pendingTap = false
            continueTap()
        }
    }

    private fun unlocked(): Boolean = getSystemService(KeyguardManager::class.java)?.let {
        !it.isDeviceLocked && !it.isKeyguardLocked
    } == true

    private fun sameVisibleSession(): Boolean {
        val token = session ?: return false
        if (isFinishing || isDestroyed || !unlocked() ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !MyApplication.isCreated || !AppSetting.getInstance().isAccAwayReminderOn) return false
        val app = MyApplication.getInstance()
        return app.isCurrentConnection(token) && app.hasDeviceState &&
            AppSetting.getInstance().bindMac == token.mac
    }

    private fun offReady(): Boolean {
        if (!sameVisibleSession() || SystemClock.elapsedRealtime() - startedAt > 60_000L) return false
        val app = MyApplication.getInstance()
        val engine = app.confirmedEngineState()
        return AccAwayNoticeActions.mayRequestOff(app.confirmedAccState(), engine) &&
            (engine == ConfirmedSwitchState.OFF || acknowledgedParked) &&
            app.canDispatchQuickCommand(MyApplication.CMD_POWER_OFF)
    }

    private fun continueTap() {
        val request = authorization ?: return unavailable()
        if (!offReady()) return unavailable()
        request.confirm()
        if (request.requiresBiometric(AppSetting.getInstance().isBiometricOn)) {
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(if (lockAfter) R.string.acc_away_action_off_lock else R.string.acc_away_action_off))
                .setSubtitle(getString(R.string.biometric_subtitle))
                .setNegativeButtonText(getString(R.string.button_cancle))
                .build()
            try {
                BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            request.authenticate()
                            submit(request)
                        }
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            request.cancel()
                            finish()
                        }
                    }).authenticate(info)
            } catch (_: RuntimeException) {
                unavailable()
            }
        } else submit(request)
    }

    private fun submit(request: QuickActionAuthorization) {
        if (authorization !== request || !offReady()) return unavailable()
        val settings = AppSetting.getInstance()
        if (!request.consume(settings.bindMac, unlocked(), true, settings.isBiometricOn, sameVisibleSession())) {
            return unavailable()
        }
        val submitted = try {
            MyApplication.getInstance().sendQuickCommand(MyApplication.CMD_POWER_OFF)
        } catch (_: RuntimeException) { false }
        if (!submitted) return unavailable()
        if (!lockAfter) {
            Toast.makeText(this, R.string.quick_action_requested, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        // Never schedule a background lock. Remain visibly in this fresh request
        // and wait for the device's current-session ACC OFF report.
        lockDeadline = SystemClock.elapsedRealtime() + 5_000L
        progress = AlertDialog.Builder(this)
            .setMessage(R.string.acc_away_action_wait)
            .setNegativeButton(R.string.button_cancle) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
        handler.post(checkOff)
    }

    private val checkOff = object : Runnable {
        override fun run() {
            if (!sameVisibleSession() || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                SystemClock.elapsedRealtime() >= lockDeadline) {
                Toast.makeText(this@AccAwayReminderActionActivity,
                    R.string.acc_away_action_lock_cancelled, Toast.LENGTH_SHORT).show()
                finish()
                return
            }
            val app = MyApplication.getInstance()
            val engine = app.confirmedEngineState()
            if (engine == ConfirmedSwitchState.ON ||
                (engine == ConfirmedSwitchState.UNKNOWN && !acknowledgedParked)) {
                Toast.makeText(this@AccAwayReminderActionActivity,
                    R.string.acc_away_action_lock_cancelled, Toast.LENGTH_SHORT).show()
                finish()
                return
            }
            if (AccAwayNoticeActions.mayRequestLock(app.confirmedAccState(), engine)) {
                val requested = try {
                    app.lenzeSwitch.isLocked || app.sendQuickCommand(MyApplication.CMD_LOCK)
                } catch (_: RuntimeException) { false }
                Toast.makeText(this@AccAwayReminderActionActivity,
                    if (requested) R.string.quick_action_requested else R.string.quick_action_unavailable,
                    Toast.LENGTH_SHORT).show()
                finish()
                return
            }
            handler.postDelayed(this, 200L)
        }
    }

    private fun unavailable() {
        authorization?.cancel()
        Toast.makeText(this, R.string.quick_action_unavailable, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        authorization?.cancel()
        finish()
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        authorization?.cancel()
        confirmation?.dismiss()
        progress?.dismiss()
        super.onDestroy()
    }

    companion object {
        private const val ACTION = "vn.io.tannhatcms.smartkey.ACC_AWAY_USER_ACTION"
        private const val EXTRA_NOTICE = "notice"
        private const val EXTRA_LOCK = "lockAfter"

        internal fun actionIntent(context: Context, notice: String, lockAfter: Boolean): Intent =
            Intent(context, AccAwayReminderActionActivity::class.java)
                .setAction(ACTION)
                .setData(android.net.Uri.parse("smartkey-notice://acc/$notice/$lockAfter"))
                .putExtra(EXTRA_NOTICE, notice)
                .putExtra(EXTRA_LOCK, lockAfter)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        internal fun pendingIntent(context: Context, notice: String, lockAfter: Boolean): PendingIntent =
            PendingIntent.getActivity(context, if (lockAfter) 4102 else 4101,
                actionIntent(context, notice, lockAfter),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
    }
}
