package vn.io.tannhatcms.smartkey

import android.Manifest
import android.bluetooth.BluetoothManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Prepare fresh-install permissions before launching any UI fixture. These
 * tests exercise the app UI, not the permission or battery-opt onboarding.
 */
class UiTestRule : TestRule {

    private companion object {
        const val BLUETOOTH_TIMEOUT_MS = 10_000
    }

    private val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private val preferences = object : ExternalResource() {
        private var hadPromptFlag = false
        private var previousPromptFlag = false
        private fun prefs() = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("save", 0)

        override fun before() {
            val sp = prefs()
            hadPromptFlag = sp.contains("battOptAsked")
            previousPromptFlag = sp.getBoolean("battOptAsked", false)
            sp.edit().putBoolean("battOptAsked", true).commit()
            ensureBluetoothOn()
        }

        override fun after() {
            val editor = prefs().edit()
            if (hadPromptFlag) editor.putBoolean("battOptAsked", previousPromptFlag)
            else editor.remove("battOptAsked")
            editor.commit()
        }
    }

    /**
     * MainActivity hiện dialog "Vui lòng bật Bluetooth" khi BT tắt; dialog đó chiếm
     * window focus làm Espresso fail (RootViewWithoutFocus/NoMatchingView). Bật BT
     * qua shell và chờ tới khi adapter báo bật xong.
     */
    private fun ensureBluetoothOn() {
        try {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("cmd bluetooth_manager enable").close()
        } catch (ignored: Exception) {
        }
        val adapter = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(BluetoothManager::class.java)?.adapter ?: return
        var waited = 0
        while (!adapter.isEnabled && waited < BLUETOOTH_TIMEOUT_MS) {
            Thread.sleep(250)
            waited += 250
        }
    }

    private val delegate = RuleChain
        .outerRule(GrantPermissionRule.grant(*permissions.toTypedArray()))
        .around(preferences)

    override fun apply(base: Statement, description: Description): Statement =
        delegate.apply(base, description)
}
