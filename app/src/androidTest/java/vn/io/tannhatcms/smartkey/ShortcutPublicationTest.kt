package vn.io.tannhatcms.smartkey

import android.content.ComponentName
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import vn.io.tannhatcms.smartkey.ble.MyApplication

/** Launcher publication tests; do not launch any vehicle commands. */
@RunWith(AndroidJUnit4::class)
class ShortcutPublicationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun manifestDefinesUniqueActionsInUsefulLauncherOrder() {
        val androidNs = "http://schemas.android.com/apk/res/android"
        val ids = mutableListOf<String>()
        val commands = mutableListOf<Int>()
        val parser = context.resources.getXml(R.xml.shortcuts)
        try {
            var inShortcut = false
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "shortcut" -> {
                            inShortcut = true
                            ids.add(parser.getAttributeValue(androidNs, "shortcutId"))
                        }
                        "intent" -> if (inShortcut) {
                            assertEquals(QuickActionActivity.ACTION_QUICK_ACTION,
                                parser.getAttributeValue(androidNs, "action"))
                            assertEquals(QuickActionActivity::class.java.name,
                                parser.getAttributeValue(androidNs, "targetClass"))
                        }
                        "extra" -> if (inShortcut &&
                            parser.getAttributeValue(androidNs, "name") == "cmd") {
                            commands.add(parser.getAttributeValue(androidNs, "value").toInt())
                        }
                    }
                } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "shortcut") {
                    inShortcut = false
                }
                parser.next()
            }
        } finally {
            parser.close()
        }
        assertEquals(listOf("unlock", "lock", "find_car", "power", "engine_start", "mute"), ids)
        assertEquals(listOf(MyApplication.CMD_UNLOCK, MyApplication.CMD_LOCK,
            MyApplication.CMD_FIND, MyApplication.CMD_POWER, MyApplication.CMD_ENGINE,
            MyApplication.CMD_MUTE), commands)
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(commands.size, commands.toSet().size)
    }

    @Test
    fun allVoiceActionsKeepStableIdsAndPublicConfirmationRouteWithoutLauncherSlots() {
        val expected = mapOf(
            "voice_unlock" to MyApplication.CMD_UNLOCK,
            "voice_lock" to MyApplication.CMD_LOCK,
            "voice_find" to MyApplication.CMD_FIND,
            "voice_mute" to MyApplication.CMD_MUTE,
            "voice_power" to MyApplication.CMD_POWER,
            "voice_engine" to MyApplication.CMD_ENGINE
        )
        val shortcuts = VoiceShortcuts.buildVoiceShortcuts(context)
        assertEquals(expected.keys, shortcuts.map { it.id }.toSet())
        assertEquals(expected.size, shortcuts.size)
        for (shortcut in shortcuts) {
            assertTrue(shortcut.isExcludedFromSurfaces(ShortcutInfoCompat.SURFACE_LAUNCHER))
            assertEquals(ComponentName(context, QuickActionActivity::class.java), shortcut.intent.component)
            assertEquals(expected.getValue(shortcut.id), QuickActionActivity.resolveCommand(shortcut.intent))
        }
    }

    @Test
    fun migrationTargetsOnlyOldLauncherVisibleVoiceIds() {
        fun visibleShortcut(id: String) =
            ShortcutInfoCompat.Builder(context, id)
                .setShortLabel("Fixture")
                .setIntent(Intent(context, QuickActionActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()

        val excluded = VoiceShortcuts.buildVoiceShortcuts(context)
        val oldIds = excluded.map { it.id }
        val fixtures = oldIds.map { visibleShortcut(it) } + visibleShortcut("unrelated_dynamic")
        assertEquals(oldIds, VoiceShortcuts.legacyLauncherIds(fixtures))
        assertTrue(VoiceShortcuts.legacyLauncherIds(excluded).isEmpty())
    }

    @Test
    fun publishingDoesNotExposeDynamicDuplicatesToAndroidLauncher() {
        // This exercises the actual Android shortcut publication API on the
        // emulator, not just the XML. No shortcut is executed.
        VoiceShortcuts.publish(context)
        val published = ShortcutManagerCompat.getDynamicShortcuts(context)
        assertFalse(VoiceShortcuts.legacyLauncherIds(published).isNotEmpty())
    }
}
