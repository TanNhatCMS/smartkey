package vn.io.tannhatcms.smartkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import vn.io.tannhatcms.smartkey.ui.views.HomeAccStatusView

/** View presentation only: no connected hardware. */
@RunWith(AndroidJUnit4::class)
class HomeAccStatusTest {
    @Test fun homeLayoutExposesManualStatusRefreshAndAccBadge() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        instr.runOnMainSync {
            val view = android.view.LayoutInflater.from(ctx).inflate(R.layout.fragment_home, null, false)
            val refresh = view.findViewById<android.widget.TextView>(R.id.btn_refresh_vehicle_state)
            assertNotNull(refresh)
            assertEquals(ctx.getString(R.string.vehicle_status_refresh), refresh.text.toString())
            assertEquals(android.view.View.VISIBLE, refresh.visibility)
            assertNotNull(view.findViewById<HomeAccStatusView>(R.id.home_acc_badge))
        }
    }

    @Test fun rendersBothConfirmedStatesAndUnknownWithoutReusingPreviousLabel() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        instr.runOnMainSync {
            val view = HomeAccStatusView(ctx, null)
            for ((state, res) in listOf(
                ConfirmedSwitchState.ON to R.string.state_acc_on,
                ConfirmedSwitchState.OFF to R.string.state_acc_off,
                ConfirmedSwitchState.UNKNOWN to R.string.state_acc_unknown
            )) {
                view.render(state)
                assertEquals(ctx.getString(res), view.text.toString())
                assertNotNull(view.background)
            }
        }
    }
}
