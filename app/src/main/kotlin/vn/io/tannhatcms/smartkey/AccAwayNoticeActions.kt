package vn.io.tannhatcms.smartkey

import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import java.util.UUID

/** In-memory, one-shot notice capability; stale notifications never authorize another session. */
internal object AccAwayNoticeActions {
    private data class Notice(val id: String, val session: BleSession.Token, val issuedAt: Long)
    private var current: Notice? = null
    private const val TTL_MS = 120_000L

    @Synchronized fun issue(session: BleSession.Token, now: Long): String =
        UUID.randomUUID().toString().also { current = Notice(it, session, now) }

    @Synchronized fun invalidate() {
        current = null
    }

    @Synchronized fun consume(id: String?, session: BleSession.Token, now: Long): Boolean {
        val notice = current ?: return false
        if (id != notice.id || session != notice.session ||
            now < notice.issuedAt || now - notice.issuedAt > TTL_MS) return false
        current = null
        return true
    }

    /** Readiness checks supplement the existing ACC power guard, never infer OFF from unknown. */
    fun mayRequestOff(acc: ConfirmedSwitchState, engine: ConfirmedSwitchState): Boolean =
        acc == ConfirmedSwitchState.ON && engine != ConfirmedSwitchState.ON

    fun mayRequestLock(acc: ConfirmedSwitchState, engine: ConfirmedSwitchState): Boolean =
        acc == ConfirmedSwitchState.OFF && engine != ConfirmedSwitchState.ON
}
