package vn.io.tannhatcms.smartkey

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import java.text.Normalizer
import java.util.Locale

/**
 * Invisible trampoline for app shortcuts, notification actions, deep links
 * (`smartkey://action/<cmd>`) and Google Assistant / Gemini App Actions
 * (`actions.intent.OPEN_APP_FEATURE`).
 */
class QuickActionActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cmd = resolveCommand(intent)
        if (cmd < 0 || !MyApplication.isCreated) {
            AppLog.w("QuickAction", "ignored intent data=${intent?.data} feature=${intent?.getStringExtra("feature")}")
            finish()
            return
        }
        if (!MyApplication.isConnected()) {
            MyApplication.getInstance().checkBluetooth()
            Toast.makeText(this, R.string.device_no_connect, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (cmd == MyApplication.CMD_ENGINE && AppSetting.getInstance().isBiometricOn) {
            promptBiometricEngine()
            return
        }
        executeCommand(cmd)
        finish()
    }

    private fun executeCommand(cmd: Int) {
        AppLog.i("QuickAction", "execute cmd=$cmd")
        MyApplication.getInstance().sendQuickCommand(cmd)
        Toast.makeText(this, R.string.quick_action_sent, Toast.LENGTH_SHORT).show()
    }

    private fun promptBiometricEngine() {
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_title))
            .setSubtitle(getString(R.string.biometric_subtitle))
            .setNegativeButtonText(getString(R.string.button_cancle))
            .build()
        BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    executeCommand(MyApplication.CMD_ENGINE)
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    Toast.makeText(this@QuickActionActivity, errString, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        ).authenticate(info)
    }

    companion object {
        internal fun resolveCommand(intent: Intent?): Int {
            if (intent == null) return -1
            val intExtra = intent.getIntExtra("cmd", -1)
            if (intExtra in 1..6) return intExtra
            intent.getStringExtra("cmd")?.toIntOrNull()?.let {
                if (it in 1..6) return it
            }
            val slug = intent.data?.lastPathSegment
                ?: intent.data?.host?.takeUnless { it == "action" }
            if (!slug.isNullOrBlank()) {
                matchKeyword(slug)?.let { return it }
            }
            val feature = intent.getStringExtra("feature")
            if (!feature.isNullOrBlank()) {
                matchKeyword(feature)?.let { return it }
            }
            return -1
        }

        private fun matchKeyword(raw: String): Int? {
            val norm = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .lowercase(Locale.ROOT)
                .trim()
            return when {
                norm.contains("mo khoa") || norm.contains("mokhoa") || norm.contains("unlock") ->
                    MyApplication.CMD_UNLOCK
                norm.contains("khoa") || norm.contains("lock") ->
                    MyApplication.CMD_LOCK
                norm.contains("tim") || norm.contains("find") ->
                    MyApplication.CMD_FIND
                norm.contains("tat tieng") || norm.contains("tattieng") || norm.contains("mute") || norm.contains("silent") ->
                    MyApplication.CMD_MUTE
                norm.contains("mo nguon") || norm.contains("monguon") || norm.contains("power") || norm.contains("acc") ->
                    MyApplication.CMD_POWER
                norm.contains("no may") || norm.contains("nomay") || norm.contains("khoi dong") ||
                    norm.contains("de may") || norm.contains("start") || norm.contains("engine") ->
                    MyApplication.CMD_ENGINE
                else -> null
            }
        }
    }
}
