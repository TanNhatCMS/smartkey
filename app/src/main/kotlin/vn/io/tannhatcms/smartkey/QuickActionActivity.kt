package vn.io.tannhatcms.smartkey

import android.app.AlertDialog
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import java.text.Normalizer
import java.util.Locale

/**
 * User-visible confirmation for shortcuts, notifications, Device Controls,
 * deep links and voice actions. External requests never grant authorization.
 * The non-exported widget component represents an app-created user gesture.
 */
open class QuickActionActivity : FragmentActivity() {

    // This is a component policy, never a value supplied in an Intent extra.
    internal open val requiresPopupConfirmation: Boolean = true
    private var pendingWidgetCommand: Int? = null

    private var authorization: QuickActionAuthorization? = null
    private var connectionToken: BleSession.Token? = null
    private var confirmation: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        // A recreated Activity must not repeat, or inherit authorization for,
        // a previously displayed request.
        if (savedInstanceState != null) {
            finish()
            return
        }

        val cmd = resolveCommand(intent)
        if (!MyApplication.isQuickCommand(cmd) || !MyApplication.isCreated) {
            AppLog.w("QuickAction", "ignored invalid request")
            finish()
            return
        }

        val setting = AppSetting.getInstance()
        val app = MyApplication.getInstance()
        val token = app.activeConnectionToken()
        if (!isDeviceUnlocked() || setting.bindMac.isBlank() || token == null || !app.canDispatchQuickCommand(cmd)) {
            unavailable()
            return
        }

        val request = QuickActionAuthorization(cmd, setting.bindMac, setting.isBiometricOn)
        authorization = request
        connectionToken = token

        if (!requiresPopupConfirmation) {
            // Only the private widget component reaches this branch. Wait
            // until the Activity is resumed before using the one-shot request.
            pendingWidgetCommand = cmd
            return
        }

        confirmation = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(commandLabel(cmd))
            .setMessage(getString(R.string.quick_action_confirm_device, setting.bindDeviceName))
            .setNegativeButton(R.string.button_cancle) { _, _ -> cancelAndFinish() }
            .setPositiveButton(R.string.button_confirm) { _, _ ->
                continueAfterUserGesture(cmd, request)
            }
            .setOnCancelListener { cancelAndFinish() }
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

    override fun onPostResume() {
        super.onPostResume()
        val cmd = pendingWidgetCommand ?: return
        pendingWidgetCommand = null
        val request = authorization ?: return
        continueAfterUserGesture(cmd, request)
    }

    private fun continueAfterUserGesture(cmd: Int, request: QuickActionAuthorization) {
        if (isFinishing || isDestroyed || authorization !== request ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !MyApplication.isCreated || !isDeviceUnlocked() || !isBoundDeviceConnected() ||
            connectionToken?.let { MyApplication.getInstance().isCurrentConnection(it) } != true ||
            !MyApplication.getInstance().canDispatchQuickCommand(cmd)
        ) {
            unavailable()
            return
        }
        request.confirm()
        if (request.requiresBiometric(AppSetting.getInstance().isBiometricOn)) {
            promptBiometric(cmd, request)
        } else {
            executeConfirmedCommand(cmd, request)
        }
    }

    private fun isDeviceUnlocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.let {
            !it.isDeviceLocked && !it.isKeyguardLocked
        } == true

    private fun isBoundDeviceConnected(): Boolean = try {
        MyApplication.isCreated && MyApplication.isConnected() && MyApplication.getInstance().hasDeviceState
    } catch (e: RuntimeException) {
        false
    }

    private fun unavailable() {
        Toast.makeText(this, R.string.quick_action_unavailable, Toast.LENGTH_SHORT).show()
        cancelAndFinish()
    }

    private fun cancelAndFinish() {
        authorization?.cancel()
        finish()
    }

    override fun onStop() {
        super.onStop()
        // Confirmation is not transferable to a background/relaunched screen.
        pendingWidgetCommand = null
        authorization?.cancel()
        finish()
    }

    override fun onDestroy() {
        authorization?.cancel()
        confirmation?.dismiss()
        confirmation = null
        super.onDestroy()
    }

    private fun executeConfirmedCommand(cmd: Int, request: QuickActionAuthorization) {
        if (isFinishing || isDestroyed || authorization !== request ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !MyApplication.isCreated
        ) {
            cancelAndFinish()
            return
        }
        val setting = AppSetting.getInstance()
        val sameSession = connectionToken?.let { MyApplication.getInstance().isCurrentConnection(it) } == true
        if (!request.consume(setting.bindMac, isDeviceUnlocked(), isBoundDeviceConnected(), setting.isBiometricOn, sameSession)) {
            unavailable()
            return
        }
        try {
            if (!MyApplication.getInstance().sendQuickCommand(cmd)) {
                unavailable()
                return
            }
        } catch (e: RuntimeException) {
            unavailable()
            return
        }
        // The BLE API returns before device acknowledgement. Never claim that
        // the vehicle performed the requested action here.
        Toast.makeText(this, R.string.quick_action_requested, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun promptBiometric(cmd: Int, request: QuickActionAuthorization) {
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(commandLabel(cmd)))
            .setSubtitle(getString(R.string.biometric_subtitle))
            .setNegativeButtonText(getString(R.string.button_cancle))
            .build()
        try {
            BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        request.authenticate()
                        executeConfirmedCommand(cmd, request)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (!isFinishing) {
                            Toast.makeText(this@QuickActionActivity, errString, Toast.LENGTH_SHORT).show()
                        }
                        cancelAndFinish()
                    }
                }
            ).authenticate(info)
        } catch (e: RuntimeException) {
            AppLog.w("QuickAction", "authentication could not start")
            unavailable()
        }
    }

    companion object {
        internal const val ACTION_QUICK_ACTION = "vn.io.tannhatcms.smartkey.QUICK_ACTION"

        internal fun pendingIntent(context: Context, cmd: Int, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, QuickActionActivity::class.java)
                    .setAction(ACTION_QUICK_ACTION)
                    .putExtra("cmd", cmd)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun commandLabel(cmd: Int): Int = when (cmd) {
            MyApplication.CMD_LOCK -> R.string.shortcut_lock
            MyApplication.CMD_UNLOCK -> R.string.shortcut_unlock
            MyApplication.CMD_FIND -> R.string.shortcut_find
            MyApplication.CMD_MUTE -> R.string.widget_mute
            MyApplication.CMD_POWER -> R.string.shortcut_power
            MyApplication.CMD_POWER_OFF -> R.string.shortcut_power_off
            MyApplication.CMD_ENGINE -> R.string.shortcut_engine
            else -> R.string.app_name
        }

        @Suppress("DEPRECATION")
        internal fun resolveCommand(intent: Intent?): Int {
            if (intent == null ||
                (intent.action != ACTION_QUICK_ACTION && intent.action != Intent.ACTION_VIEW)
            ) return -1

            return try {
                val candidates = mutableListOf<Int>()
                if (intent.hasExtra("cmd")) {
                    val raw = intent.extras?.get("cmd")
                    val cmd = when (raw) {
                        is Int -> raw
                        is String -> raw.toIntOrNull()
                        else -> null
                    } ?: return -1
                    if (!MyApplication.isQuickCommand(cmd)) return -1
                    candidates.add(cmd)
                }
                intent.data?.let { uri ->
                    if (uri.scheme != "smartkey" || uri.host != "action" ||
                        uri.pathSegments.size != 1
                    ) return -1
                    candidates.add(matchKeyword(uri.pathSegments.single()) ?: return -1)
                }
                if (intent.hasExtra("feature")) {
                    val feature = intent.getStringExtra("feature") ?: return -1
                    candidates.add(matchKeyword(feature) ?: return -1)
                }
                candidates.distinct().singleOrNull() ?: -1
            } catch (e: RuntimeException) {
                -1
            }
        }

        private fun matchKeyword(raw: String): Int? {
            val norm = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .lowercase(Locale.ROOT)
                .trim()
            // Match complete names rather than interpreting arbitrary sentences.
            return when (norm) {
                "mo khoa", "mokhoa", "mo khoa xe", "unlock", "unlock bike" -> MyApplication.CMD_UNLOCK
                "khoa", "khoa xe", "lock", "lock bike" -> MyApplication.CMD_LOCK
                "tim", "tim xe", "find", "find bike", "find car" -> MyApplication.CMD_FIND
                "tat tieng", "tattieng", "mute", "silent" -> MyApplication.CMD_MUTE
                "mo nguon", "monguon", "bat khoa", "power", "power on", "acc" -> MyApplication.CMD_POWER
                "no may", "nomay", "khoi dong", "de may", "start", "engine", "start engine",
                "engine start" -> MyApplication.CMD_ENGINE
                else -> null
            }
        }
    }
}
