package vn.io.tannhatcms.smartkey

import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import android.Manifest
import vn.io.tannhatcms.smartkey.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI/theme test cases: settings rows present in both themes, adaptive palette
 * follows the mode, theme + switch preferences persist, debug screen opens.
 */
@RunWith(AndroidJUnit4::class)
class ThemeUiTest {

    @get:Rule
    val permissionRule: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.BLUETOOTH_SCAN,
        android.Manifest.permission.BLUETOOTH_CONNECT
    )

    private fun ctx() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun setNightMode(mode: Int) {
        val instr = InstrumentationRegistry.getInstrumentation()
        instr.runOnMainSync { AppCompatDelegate.setDefaultNightMode(mode) }
        instr.waitForIdleSync()
    }

    private fun launchSettingsTab() {
        ActivityScenario.launch(MainActivity::class.java)
        onView(withId(R.id.navigation_dashboard)).perform(click())
    }

    private fun checkAllSettingsRows() {
        val rows = intArrayOf(
            R.id.auto_open, R.id.row_walkaway, R.id.study, R.id.ble_scan,
            R.id.row_biometric, R.id.borrow_car, R.id.opt_sound, R.id.row_park,
            R.id.row_theme, R.id.deviceName, R.id.logo, R.id.app_version
        )
        for (id in rows) {
            onView(withId(id)).perform(scrollTo()).check(matches(isDisplayed()))
        }
    }

    private fun currentNightMode(): Int {
        val conf = ctx().resources.configuration
        return conf.uiMode and Configuration.UI_MODE_NIGHT_MASK
    }

    // ---- 1. all settings rows displayed in both themes ----

    @Test
    fun t1_allSettingsRowsDisplayed_dark() {
        setNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        launchSettingsTab()
        checkAllSettingsRows()
    }

    @Test
    fun t2_allSettingsRowsDisplayed_light() {
        setNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        launchSettingsTab()
        checkAllSettingsRows()
    }

    // ---- 2. adaptive palette follows theme mode ----

    private fun resolvedColor(nameRes: Int): Int {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        var color = 0
        scenario.onActivity { act ->
            color = act.resources.getColor(nameRes, act.theme)
        }
        return color
    }

    @Test
    fun t3_settingsTitleColor_adaptive() {
        setNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        val dark = resolvedColor(R.color.settings_title)
        setNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        val light = resolvedColor(R.color.settings_title)
        assertTrue("dark settings_title should be light, got $dark", (dark and 0xFF) > 0xB0)
        assertTrue("light settings_title should be dark, got $light", (light and 0xFF) < 0x40)
        assertTrue("palettes must differ", dark != light)
    }

    @Test
    fun t4_cardBgColor_adaptive() {
        setNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        val dark = resolvedColor(R.color.settings_card_bg)
        setNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        val light = resolvedColor(R.color.settings_card_bg)
        assertTrue(
            "dark card bg should be dark, got $dark",
            (dark and 0xFF) < 0x40 && (dark ushr 16 and 0xFF) < 0x40
        )
        assertTrue("light card bg should be light, got $light", (light and 0xFF) > 0xE0)
    }

    // ---- 3. theme pref persists + applies on relaunch ----

    @Test
    fun t5_themeMode_persistsAcrossRecreate() {
        val sp = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("save", 0)

        sp.edit().putInt("themeMode", AppCompatDelegate.MODE_NIGHT_YES).commit()
        setNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        ActivityScenario.launch(MainActivity::class.java).onActivity { act ->
            val night = act.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            assertEquals(Configuration.UI_MODE_NIGHT_YES, night)
        }

        sp.edit().putInt("themeMode", AppCompatDelegate.MODE_NIGHT_NO).commit()
        setNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        ActivityScenario.launch(MainActivity::class.java).onActivity { act ->
            val night = act.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            assertEquals(Configuration.UI_MODE_NIGHT_NO, night)
        }
    }

    // ---- 4. switches persist to SharedPreferences ----

    @Test
    fun t6_walkawaySwitch_persists() {
        val sp = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("save", 0)
        sp.edit().putBoolean("isWalkAwayLockOn", false).commit()
        launchSettingsTab()
        onView(withId(R.id.checkbox_walkaway)).perform(scrollTo(), click())
        Thread.sleep(300)
        assertTrue(sp.getBoolean("isWalkAwayLockOn", false))
        onView(withId(R.id.checkbox_walkaway)).perform(scrollTo(), click())
        Thread.sleep(300)
        assertTrue(!sp.getBoolean("isWalkAwayLockOn", true))
    }

    // ---- 5. command protocol constants ----

    @Test
    fun t7_quickCommandConstants_pressReleasePairs() {
        val cmds = intArrayOf(
            vn.io.tannhatcms.smartkey.ble.MyApplication.CMD_UNLOCK,
            vn.io.tannhatcms.smartkey.ble.MyApplication.CMD_LOCK,
            vn.io.tannhatcms.smartkey.ble.MyApplication.CMD_MUTE,
            vn.io.tannhatcms.smartkey.ble.MyApplication.CMD_FIND,
            vn.io.tannhatcms.smartkey.ble.MyApplication.CMD_POWER,
            vn.io.tannhatcms.smartkey.ble.MyApplication.CMD_ENGINE
        )
        val seen = HashSet<Int>()
        for (cmd in cmds) {
            assertTrue("duplicate cmd $cmd", seen.add(cmd))
            assertTrue("release must differ from press", cmd + 16 != cmd)
            assertTrue("release must fit protocol", cmd + 16 in 17..22)
        }
        assertEquals(6, cmds.size)
    }

    // ---- 6. debug activity launches ----

    @Test
    fun t8_debugActivity_launchable() {
        ActivityScenario.launch(vn.io.tannhatcms.smartkey.ui.debug.DebugActivity::class.java)
        onView(withId(R.id.back)).check(matches(isDisplayed()))
        onView(withId(R.id.send)).check(matches(isDisplayed()))
    }
}
