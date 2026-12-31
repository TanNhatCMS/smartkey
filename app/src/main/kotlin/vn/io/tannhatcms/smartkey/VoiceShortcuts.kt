package vn.io.tannhatcms.smartkey

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog

/**
 * Publishes voice-enabled shortcuts for Google Assistant / Gemini App Actions
 * (`actions.intent.OPEN_APP_FEATURE`) alongside `smartkey://action/<name>` deep links.
 * Launcher actions live in shortcuts.xml; voice IDs never compete for launcher slots.
 */
object VoiceShortcuts {

    private data class Spec(
        val id: String,
        val labelRes: Int,
        val iconRes: Int,
        val slug: String,
        val cmd: Int,
        val aliases: List<String>
    )

    private val specs = listOf(
        Spec(
            id = "voice_unlock",
            labelRes = R.string.shortcut_unlock,
            iconRes = R.drawable.iv_unlock_src,
            slug = "unlock",
            cmd = MyApplication.CMD_UNLOCK,
            aliases = listOf("Mở khóa", "Mở khóa xe", "Unlock", "Unlock bike")
        ),
        Spec(
            id = "voice_lock",
            labelRes = R.string.shortcut_lock,
            iconRes = R.drawable.iv_lock_src,
            slug = "lock",
            cmd = MyApplication.CMD_LOCK,
            aliases = listOf("Khóa xe", "Khóa", "Lock", "Lock bike")
        ),
        Spec(
            id = "voice_find",
            labelRes = R.string.shortcut_find,
            iconRes = R.drawable.iv_findcar_src,
            slug = "find",
            cmd = MyApplication.CMD_FIND,
            aliases = listOf("Tìm xe", "Find", "Find bike", "Find car")
        ),
        Spec(
            id = "voice_mute",
            labelRes = R.string.widget_mute,
            iconRes = R.drawable.iv_mute_src_press,
            slug = "mute",
            cmd = MyApplication.CMD_MUTE,
            aliases = listOf("Tắt tiếng", "Mute", "Silent")
        ),
        Spec(
            id = "voice_power",
            labelRes = R.string.shortcut_power,
            iconRes = R.drawable.ic_power,
            slug = "power",
            cmd = MyApplication.CMD_POWER,
            aliases = listOf("Mở nguồn", "Bật khóa", "Power", "ACC")
        ),
        Spec(
            id = "voice_engine",
            labelRes = R.string.shortcut_engine,
            iconRes = R.drawable.iv_start1,
            slug = "start",
            cmd = MyApplication.CMD_ENGINE,
            aliases = listOf("Nổ máy", "Khởi động", "Đề máy", "Start", "Start engine")
        )
    )

    internal fun buildVoiceShortcuts(context: Context): List<ShortcutInfoCompat> =
        specs.map { s ->
            val label = context.getString(s.labelRes)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("smartkey://action/${s.slug}"))
                .setClassName(context.packageName, QuickActionActivity::class.java.name)
                .putExtra("cmd", s.cmd)
            ShortcutInfoCompat.Builder(context, s.id)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithResource(context, s.iconRes))
                .setIntent(intent)
                .addCapabilityBinding(
                    "actions.intent.OPEN_APP_FEATURE",
                    "feature",
                    s.aliases
                )
                // The existing Google Shortcuts Integration Library receives
                // these without creating a second launcher entry.
                .setExcludedFromSurfaces(ShortcutInfoCompat.SURFACE_LAUNCHER)
                .build()
        }

    internal fun legacyLauncherIds(published: List<ShortcutInfoCompat>): List<String> {
        val voiceIds = specs.map { it.id }.toSet()
        return published.filter {
            it.id in voiceIds && !it.isExcludedFromSurfaces(ShortcutInfoCompat.SURFACE_LAUNCHER)
        }.map { it.id }
    }

    fun publish(context: Context) {
        try {
            // Upgrades may still have the old visible voice_* shortcuts.
            // Removing their dynamic registration does not disable a user's
            // existing pinned shortcuts. Leave unrelated IDs untouched.
            val legacyIds = legacyLauncherIds(ShortcutManagerCompat.getDynamicShortcuts(context))
            if (legacyIds.isNotEmpty()) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, legacyIds)
            }
        } catch (e: RuntimeException) {
            AppLog.w("VoiceShortcuts", "cleanup failed: ${e.javaClass.simpleName}")
        }
        try {
            for (shortcut in buildVoiceShortcuts(context)) {
                ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
            }
        } catch (e: RuntimeException) {
            AppLog.w("VoiceShortcuts", "publish failed: ${e.javaClass.simpleName}")
        }
    }
}
