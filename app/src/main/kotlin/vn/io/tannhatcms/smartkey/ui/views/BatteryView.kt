package vn.io.tannhatcms.smartkey.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import vn.io.tannhatcms.smartkey.R

class BatteryView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private var height: Int = 0
    private var mColor: Int = 0
    private var mPower: Int = 100
    private var orientation: Int = 0
    private var width: Int = 0

    init {
        if (attrs != null) {
            val typedArray = context.obtainStyledAttributes(attrs, R.styleable.Battery)
            mColor = typedArray.getColor(R.styleable.Battery_batteryColor, -1)
            orientation = typedArray.getInt(R.styleable.Battery_batteryOrientation, 0)
            mPower = typedArray.getInt(R.styleable.Battery_batteryPower, 100)
            this.width = measuredWidth
            this.height = measuredHeight
            typedArray.recycle()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        width = measuredWidth
        height = measuredHeight
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (orientation == 0) {
            drawHorizontalBattery(canvas)
        } else {
            drawVerticalBattery(canvas)
        }
    }

    private fun drawHorizontalBattery(canvas: Canvas) {
        val paint = Paint()
        paint.color = mColor
        paint.style = Paint.Style.STROKE
        val strokeWidth = width / 20.0f
        val strokeWidth2 = strokeWidth / 2.0f
        paint.strokeWidth = strokeWidth
        val r1 = RectF(strokeWidth2, strokeWidth2, width - strokeWidth - strokeWidth2, height - strokeWidth2)
        paint.color = -0x1
        canvas.drawRect(r1, paint)
        paint.strokeWidth = 0.0f
        paint.style = Paint.Style.FILL
        val offset = (width - 2.0f * strokeWidth) * mPower / 100.0f
        val r2 = RectF(strokeWidth, strokeWidth, offset, height - strokeWidth)
        paint.color = when {
            mPower < 30 -> -0x10000          // red
            mPower < 50 -> -16776961         // blue
            else -> Color.parseColor("#40d17a")  // green
        }
        canvas.drawRect(r2, paint)
        val r3 = RectF(width - strokeWidth, height * 0.25f, width.toFloat(), height * 0.75f)
        paint.color = -0x1
        canvas.drawRect(r3, paint)
    }

    private fun drawVerticalBattery(canvas: Canvas) {
        val paint = Paint()
        paint.color = mColor
        paint.style = Paint.Style.STROKE
        val strokeWidth = height / 20.0f
        val strokeWidth2 = strokeWidth / 2.0f
        paint.strokeWidth = strokeWidth
        val headHeight = (0.5f + strokeWidth).toInt()
        val rect = RectF(strokeWidth2, headHeight + strokeWidth2, width - strokeWidth2, height - strokeWidth2)
        canvas.drawRect(rect, paint)
        paint.strokeWidth = 0.0f
        val topOffset = (height - headHeight - strokeWidth) * (100 - mPower) / 100.0f
        val rect2 = RectF(strokeWidth, headHeight + strokeWidth + topOffset, width - strokeWidth, height - strokeWidth)
        paint.style = Paint.Style.FILL
        canvas.drawRect(rect2, paint)
        val headRect = RectF(width / 4.0f, 0.0f, width * 0.75f, headHeight.toFloat())
        canvas.drawRect(headRect, paint)
    }

    fun setPower(power: Int) {
        mPower = if (power < 0) 100 else power
        invalidate()
    }

    fun setColor(color: Int) {
        mColor = color
        invalidate()
    }

    fun getPower(): Int = mPower
}
