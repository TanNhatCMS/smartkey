package vn.io.tannhatcms.smartkey

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ui.dashboard.SliderDialog

/**
 * Regression: dragging unlock distance to the max (8) used to crash with
 * IllegalStateException (valueFrom 9 == valueTo 9 on slider2).
 */
@RunWith(AndroidJUnit4::class)
class SliderMaxTest {

    @Test
    fun slider1Max_doesNotThrow_lockPinnedTo9() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val instr = InstrumentationRegistry.getInstrumentation()
        scenario.onActivity { act ->
            val builder = SliderDialog.Builder(act)
            val dlg = builder.create()
            dlg.show()
            // walk slider1 across its whole range including the crashing max 8
            for (v in 0..8) {
                builder.slider1.value = v.toFloat()
            }
            assertEquals(8f, builder.slider1.value)
            assertTrue("slider2 must be pinned to 9", builder.slider2.value == 9f)
            assertTrue(builder.slider2.valueFrom < builder.slider2.valueTo)
            dlg.dismiss()
        }
        instr.waitForIdleSync()
    }

    @Test
    fun slider1Mid_lockStaysAboveUnlock() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { act ->
            val builder = SliderDialog.Builder(act)
            val dlg = builder.create()
            dlg.show()
            builder.slider1.value = 5f
            assertEquals(5f, builder.slider1.value)
            assertEquals(6f, builder.slider2.valueFrom)
            assertTrue(builder.slider2.value >= builder.slider2.valueFrom)
            dlg.dismiss()
        }
    }
}
