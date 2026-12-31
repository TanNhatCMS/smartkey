package vn.io.tannhatcms.smartkey

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.service.controls.actions.CommandAction
import android.service.controls.actions.ControlAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.MyApplication
import java.util.concurrent.atomic.AtomicInteger

/** No BLE writes or real device connection are needed for these tests. */
@RunWith(AndroidJUnit4::class)
class QuickActionAuthorizationTest {

    private val target = "fixture-bike-a"
    private val other = "fixture-bike-b"

    private fun request(
        cmd: Int = MyApplication.CMD_LOCK,
        biometric: Boolean = false
    ) = QuickActionAuthorization(cmd, target, biometric)

    @Test
    fun commandRequiresExplicitConfirmationAndIsOneShot() {
        val unconfirmed = request()
        assertFalse(unconfirmed.consume(target, true, true, false, true))
        val confirmed = request()
        confirmed.confirm()
        assertTrue(confirmed.consume(target, true, true, false, true))
        assertFalse(confirmed.consume(target, true, true, false, true))
    }

    @Test
    fun cancelNeverPermitsLaterExecution() {
        val action = request()
        action.confirm()
        action.cancel()
        action.authenticate()
        assertFalse(action.consume(target, true, true, false, true))
    }

    @Test
    fun rechecksChangedTargetLockStateAndConnection() {
        for ((mac, unlocked, connected) in listOf(
            Triple(other, true, true),
            Triple(target, false, true),
            Triple(target, true, false)
        )) {
            val action = request()
            action.confirm()
            assertFalse(action.consume(mac, unlocked, connected, false, true))
        }
    }

    @Test
    fun sameDeviceReconnectInvalidatesConfirmation() {
        val action = request()
        action.confirm()
        assertFalse(action.consume(target, true, true, false, false))
        assertFalse(action.consume(target, true, true, false, true))
    }

    @Test
    fun biometricPolicyAppliesToEngineAndPowerAndIsRechecked() {
        for (cmd in listOf(MyApplication.CMD_ENGINE, MyApplication.CMD_POWER, MyApplication.CMD_POWER_OFF)) {
            val noAuth = request(cmd, biometric = true)
            noAuth.confirm()
            assertFalse(noAuth.consume(target, true, true, false, true))

            val newlyEnabled = request(cmd, biometric = false)
            newlyEnabled.confirm()
            assertFalse(newlyEnabled.consume(target, true, true, true, true))

            val authenticated = request(cmd, biometric = true)
            authenticated.confirm()
            authenticated.authenticate()
            assertTrue(authenticated.consume(target, true, true, true, true))
        }
    }

    @Test
    fun legitimateShortcutAndDeepLinkResolveTheSameAction() {
        val cmd = MyApplication.CMD_FIND
        val shortcut = Intent(QuickActionActivity.ACTION_QUICK_ACTION).putExtra("cmd", cmd)
        val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse("smartkey://action/find"))
        val voice = Intent(Intent.ACTION_VIEW).putExtra("feature", "Tìm xe")
        assertEquals(cmd, QuickActionActivity.resolveCommand(shortcut))
        assertEquals(cmd, QuickActionActivity.resolveCommand(deepLink))
        assertEquals(cmd, QuickActionActivity.resolveCommand(voice))
        assertEquals(-1, QuickActionActivity.resolveCommand(Intent()))
        assertEquals(-1, QuickActionActivity.resolveCommand(Intent(Intent.ACTION_VIEW)))
    }

    @Test
    @SdkSuppress(minSdkVersion = 31)
    fun widgetUsesImmutableActivityPendingIntent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pending = WidgetActionActivity.pendingIntent(context, MyApplication.CMD_FIND, 9000)
        try {
            assertTrue(pending.isImmutable)
            assertTrue(pending.isActivity)
        } finally {
            pending.cancel()
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun widgetUsesPrivateComponentWhilePublicActionRemainsExported() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val publicComponent = ComponentName(context, QuickActionActivity::class.java)
        val widgetComponent = ComponentName(context, WidgetActionActivity::class.java)
        val intent = WidgetActionActivity.widgetIntent(context, MyApplication.CMD_FIND)
        assertEquals(widgetComponent, intent.component)
        assertFalse(context.packageManager.getActivityInfo(widgetComponent, 0).exported)
        assertTrue(context.packageManager.getActivityInfo(publicComponent, 0).exported)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            assertTrue(QuickActionActivity().requiresPopupConfirmation)
            assertFalse(WidgetActionActivity().requiresPopupConfirmation)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 31)
    fun systemActionsUseImmutablePrivateActivityPendingIntent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pending = SystemQuickActionActivity.pendingIntent(context, MyApplication.CMD_FIND, 9001)
        try {
            assertTrue(pending.isImmutable)
            assertTrue(pending.isActivity)
        } finally {
            pending.cancel()
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun directActionComponentsHaveSeparateTransientTasks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val widgetIntent = WidgetActionActivity.widgetIntent(context, MyApplication.CMD_FIND)
        val systemIntent = SystemQuickActionActivity.systemIntent(context, MyApplication.CMD_FIND)
        assertEquals(ComponentName(context, WidgetActionActivity::class.java), widgetIntent.component)
        assertEquals(ComponentName(context, SystemQuickActionActivity::class.java), systemIntent.component)
        for (intent in listOf(widgetIntent, systemIntent)) {
            val info = context.packageManager.getActivityInfo(intent.component!!, 0)
            assertFalse(info.exported)
            assertTrue(info.taskAffinity.isNullOrEmpty())
            assertTrue(info.flags and android.content.pm.ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS != 0)
            assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
            assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
            assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            assertFalse(SystemQuickActionActivity().requiresPopupConfirmation)
            assertFalse(WidgetActionActivity().requiresPopupConfirmation)
            assertTrue(QuickActionActivity().requiresPopupConfirmation)
        }
    }

    @Test
    fun widgetGestureStillRequiresUnlockedCurrentSessionAndConfiguredBiometrics() {
        val locked = request()
        locked.confirm()
        assertFalse(locked.consume(target, false, true, false, true))
        val stale = request()
        stale.confirm()
        assertFalse(stale.consume(target, true, true, false, false))
        for (cmd in listOf(MyApplication.CMD_ENGINE, MyApplication.CMD_POWER, MyApplication.CMD_POWER_OFF)) {
            val noAuth = request(cmd, biometric = true)
            noAuth.confirm()
            assertFalse(noAuth.consume(target, true, true, true, true))
            val authenticated = request(cmd, biometric = true)
            authenticated.confirm()
            authenticated.authenticate()
            assertTrue(authenticated.consume(target, true, true, true, true))
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 30)
    fun controlsCannotReportSuccessOrDispatchFromLegacyCallback() {
        val service = SmartKeyControlsService()
        val result = AtomicInteger(-1)
        service.performControlAction("ctrl_lock", CommandAction("ctrl_lock")) { result.set(it) }
        assertEquals(ControlAction.RESPONSE_FAIL, result.get())
    }
}
