package vn.io.tannhatcms.smartkey.ui.dashboard

import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.EditText
import android.widget.ImageButton
import vn.io.tannhatcms.smartkey.R

/** Attaches an eye-icon show/hide toggle to a password [EditText]. */
object PasswordToggleHelper {
    fun attach(editText: EditText, toggleButton: ImageButton) {
        var visible = false
        toggleButton.setOnClickListener {
            visible = !visible
            val sel = editText.selectionEnd.coerceAtLeast(0)
            editText.transformationMethod = if (visible) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            toggleButton.setImageResource(if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye_open)
            editText.setSelection(sel.coerceAtMost(editText.text?.length ?: 0))
        }
    }
}
