package vn.io.tannhatcms.smartkey

import android.app.Activity
import android.content.Context
import android.util.DisplayMetrics
import android.view.View
import android.view.ViewGroup
import android.widget.ListAdapter
import android.widget.ListView
import vn.io.tannhatcms.smartkey.R
import java.lang.reflect.Field

object ActivityUtil {
    private const val TAG = "ActivityUtil"

    @JvmStatic
    fun getScreenWidth(context: Context): Int {
        val dm = context.resources.displayMetrics
        return dm.widthPixels
    }

    @JvmStatic
    fun getScreenHeight(context: Context): Int {
        val dm = context.resources.displayMetrics
        return dm.heightPixels
    }

    @JvmStatic
    fun dip2px(context: Context, dpValue: Float): Int {
        val scale = context.resources.displayMetrics.density
        return (dpValue * scale + 0.5f).toInt()
    }

    @JvmStatic
    fun measureView(child: View) {
        var p = child.layoutParams
        if (p == null) {
            p = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val childWidthSpec = ViewGroup.getChildMeasureSpec(0, 0, p.width)
        val lpHeight = p.height
        val childHeightSpec: Int = if (lpHeight > 0) {
            View.MeasureSpec.makeMeasureSpec(lpHeight, View.MeasureSpec.EXACTLY)
        } else {
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        }
        child.measure(childWidthSpec, childHeightSpec)
    }

    @JvmStatic
    fun getListViewHeightBasedOnChildren(listView: ListView): Int {
        val listAdapter = listView.adapter ?: return 0
        val count = listAdapter.count
        var totalHeight = 0
        for (i in 0 until count) {
            val listItem = listAdapter.getView(i, null, listView)
            listItem.measure(0, 0)
            totalHeight += listItem.measuredHeight
        }
        val dividerHeight = listView.dividerHeight
        return totalHeight + dividerHeight * (count - 1)
    }

    @JvmStatic
    fun getViewId(view: View): String? = getResId(view.id)

    @JvmStatic
    fun getResId(id: Int): String? {
        return try {
            val fs: Array<Field> = R.id::class.java.fields
            for (f in fs) {
                if (f.getInt(null) == id) {
                    return f.name
                }
            }
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    @JvmStatic
    fun getDrawableId(id: Int): String? {
        return try {
            val fs: Array<Field> = R.drawable::class.java.fields
            for (f in fs) {
                if (f.getInt(null) == id) {
                    return f.name
                }
            }
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    @JvmStatic
    fun isActivityAlive(activity: Activity?): Boolean {
        return !(activity == null || activity.isFinishing || activity.isDestroyed)
    }

    @JvmStatic
    fun getSystemId(name: String): Int {
        return try {
            val clazz = Class.forName("com.android.internal.R\$id")
            val field = clazz.getField(name)
            field.isAccessible = true
            field.getInt(null)
        } catch (e: Exception) {
            e.printStackTrace()
            0
        }
    }
}
