package vn.io.tannhatcms.smartkey

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isNotChecked
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.MyApplication

/** Settings test for the fresh, unbound CI emulator. No vehicle commands. */
@RunWith(AndroidJUnit4::class)
class BatterySettingsUiTest {
    @get:Rule
    val uiRule = UiTestRule()

    @Test
    fun batteryMonitoringPreferencePersistsAcrossNavigationAndRelaunch() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val prefs = instrumentation.targetContext.getSharedPreferences("save", 0)
        val key = "isBatteryCheckOn"
        val hadPreference = prefs.contains(key)
        val previousPreference = prefs.getBoolean(key, true)
        val setting = AppSetting.getInstance()
        val previousRuntimeValue = setting.isBatteryCheckOn

        // This fixture must not toggle the live setting on a bound device.
        instrumentation.runOnMainSync {
            assertTrue("Battery UI test requires an unbound emulator", setting.bindMac.isBlank())
            assertNull(MyApplication.getInstance().activeConnectionToken())
        }
        try {
            instrumentation.runOnMainSync { setting.setBooleanPref(key, true) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                onView(withId(R.id.navigation_dashboard)).perform(click())
                onView(withId(R.id.row_battery_check)).perform(scrollTo()).check(matches(isDisplayed()))
                onView(withId(R.id.checkbox_battery_check)).check(matches(isChecked())).perform(click())
                onView(withId(R.id.checkbox_battery_check)).check(matches(isNotChecked()))
                assertFalse(prefs.getBoolean(key, true))

                onView(withId(R.id.navigation_home)).perform(click())
                onView(withId(R.id.navigation_dashboard)).perform(click())
                onView(withId(R.id.checkbox_battery_check)).perform(scrollTo()).check(matches(isNotChecked()))

                scenario.recreate()
                onView(withId(R.id.navigation_dashboard)).perform(click())
                onView(withId(R.id.checkbox_battery_check)).perform(scrollTo()).check(matches(isNotChecked()))
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                onView(withId(R.id.navigation_dashboard)).perform(click())
                onView(withId(R.id.checkbox_battery_check)).perform(scrollTo()).check(matches(isNotChecked()))
                onView(withId(R.id.checkbox_battery_check)).perform(click()).check(matches(isChecked()))
                assertTrue(prefs.getBoolean(key, false))
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                onView(withId(R.id.navigation_dashboard)).perform(click())
                onView(withId(R.id.checkbox_battery_check)).perform(scrollTo()).check(matches(isChecked()))
            }
        } finally {
            instrumentation.runOnMainSync {
                // Restore both in-memory and persisted state, including an absent key.
                setting.setBooleanPref(key, previousRuntimeValue)
                val editor = prefs.edit()
                if (hadPreference) editor.putBoolean(key, previousPreference)
                else editor.remove(key)
                editor.commit()
            }
        }
    }
}
