package vn.io.tannhatcms.smartkey

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * App-created notification and Device Controls taps already are an explicit user gesture.
 * No external intent may enter this non-exported component; the immutable
 * PendingIntent fixes the command and component. Shared session, unlocked
 * device and optional biometric checks remain mandatory.
 */
class SystemQuickActionActivity : QuickActionActivity() {
    internal override val requiresPopupConfirmation: Boolean = false

    companion object {
        internal fun systemIntent(context: Context, cmd: Int): Intent =
            Intent(context, SystemQuickActionActivity::class.java)
                .setAction(QuickActionActivity.ACTION_QUICK_ACTION)
                .putExtra("cmd", cmd)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        internal fun pendingIntent(context: Context, cmd: Int, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                systemIntent(context, cmd),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    }
}
