package vn.io.tannhatcms.smartkey.widget

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import vn.io.tannhatcms.smartkey.BuildConfig

class AppVerTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatTextView(context, attrs, defStyleAttr) {
    init {
        text = BuildConfig.APP_VERSION_SHOW
    }
}
