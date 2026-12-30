package vn.io.tannhatcms.smartkey

import android.app.Dialog
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ui.dashboard.SliderDialog

/**
 * Shows the auto-lock slider dialog without a BLE connection and verifies
 * both sliders and the action buttons render. Plain Dialog windows don't
 * reliably take window focus, so these checks walk the decorView directly
 * instead of going through Espresso's root picker. A short pause at the
 * end leaves the dialog on screen for host-side screencaps.
 */
@RunWith(AndroidJUnit4::class)
class SliderDialogTest {

    @get:Rule
    val uiRule = UiTestRule()

    private fun showAndCheck() {
        val instr = InstrumentationRegistry.getInstrumentation()
        var dialog: Dialog? = null
        var decor: View? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { act ->
                    val dlg = SliderDialog.Builder(act)
                        .setTitle(act.getString(R.string.autolock_1))
                        .create()
                    dlg.show()
                    dialog = dlg
                    decor = dlg.window!!.decorView
                }
                Thread.sleep(1500) // let the dialog window run its first traversal
                instr.runOnMainSync {
                    assertTrue("dialog not showing", dialog!!.isShowing)
                    assertTrue("picker1 not shown", decor!!.findViewById<View>(R.id.picker1).isShown)
                    assertTrue("picker2 not shown", decor!!.findViewById<View>(R.id.picker2).isShown)
                    assertTrue("value1 not shown", decor!!.findViewById<View>(R.id.value1).isShown)
                    assertTrue("value2 not shown", decor!!.findViewById<View>(R.id.value2).isShown)
                    assertTrue("confirm not shown", decor!!.findViewById<View>(R.id.button_confirm).isShown)
                    assertTrue("cancel not shown", decor!!.findViewById<View>(R.id.button_cancel).isShown)
                }
                Thread.sleep(4000) // screencap window
            } finally {
                instr.runOnMainSync { dialog?.dismiss() }
                instr.waitForIdleSync()
            }
        }
    }

    @Test
    fun sliderDialog_renders_dark() {
        val instr = InstrumentationRegistry.getInstrumentation()
        instr.runOnMainSync { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES) }
        instr.waitForIdleSync()
        showAndCheck()
    }

    @Test
    fun sliderDialog_renders_light() {
        val instr = InstrumentationRegistry.getInstrumentation()
        instr.runOnMainSync { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO) }
        instr.waitForIdleSync()
        showAndCheck()
    }
}
