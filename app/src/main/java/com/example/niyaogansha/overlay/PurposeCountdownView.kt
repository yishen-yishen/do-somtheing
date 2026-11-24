package com.example.niyaogansha.overlay

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.niyaogansha.session.formatTime

internal object OverlayPalette {
    val accent = Color.rgb(39, 107, 82)
    val surface = Color.rgb(241, 247, 241)
    val purpose = Color.rgb(25, 55, 42)
    val muted = Color.rgb(99, 119, 107)
    val track = Color.rgb(211, 226, 216)
}

/** Purpose first; the remaining fraction is drawn along the actual rounded perimeter. */
internal class PurposeCountdownView(context: Context, private val maximumWidth: Int) : FrameLayout(context) {
    constructor(context: Context) : this(context, (265f * context.resources.displayMetrics.density).toInt())

    private fun dp(value: Float) = value * resources.displayMetrics.density
    private val purposeView = TextView(context).apply {
        textSize = 21f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(OverlayPalette.purpose)
        maxLines = 3
        ellipsize = TextUtils.TruncateAt.END
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val timeView = TextView(context).apply {
        textSize = 12f
        fontFeatureSettings = "tnum"
        setTextColor(OverlayPalette.muted)
        setPadding(0, dp(4f).toInt(), 0, 0)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val border = Path()
    private val remainingPath = Path()
    private val measure = PathMeasure()
    private val arcBounds = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        strokeCap = Paint.Cap.ROUND
    }
    private var fraction = 1f

    init {
        background = GradientDrawable().apply { setColor(OverlayPalette.surface); cornerRadius = dp(18f) }
        elevation = dp(8f)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f).toInt(), dp(10f).toInt(), dp(14f).toInt(), dp(10f).toInt())
            addView(purposeView, LinearLayout.LayoutParams(-2, -2))
            addView(timeView, LinearLayout.LayoutParams(-2, -2))
        }
        addView(content, LayoutParams(-2, -2))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) maximumWidth
            else minOf(MeasureSpec.getSize(widthMeasureSpec), maximumWidth)
        // Wrap short text naturally; constrain long purposes so they wrap instead of
        // producing a screen-wide window. Height follows the resulting text layout.
        super.onMeasure(MeasureSpec.makeMeasureSpec(available.coerceAtLeast(1), MeasureSpec.AT_MOST), heightMeasureSpec)
    }

    fun bind(purpose: String, remainingMs: Long, totalMs: Long) {
        if (purposeView.text.toString() != purpose) purposeView.text = purpose
        val time = "剩余 ${formatTime(remainingMs)}"
        if (timeView.text.toString() != time) timeView.text = time
        contentDescription = "本次目的：$purpose。$time。点击查看详情"
        fraction = (remainingMs.toDouble() / totalMs.coerceAtLeast(1)).coerceIn(0.0, 1.0).toFloat()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inset = paint.strokeWidth / 2 + dp(1f)
        val left = inset
        val top = inset
        val right = w - inset
        val bottom = h - inset
        val radius = minOf(dp(18f) - inset, (right - left) / 2, (bottom - top) / 2).coerceAtLeast(0f)
        border.reset()
        if (right <= left || bottom <= top) { measure.setPath(border, false); return }
        // Start at top centre and proceed clockwise through all four corners.
        border.moveTo(w / 2f, top)
        border.lineTo(right - radius, top)
        arcBounds.set(right - 2 * radius, top, right, top + 2 * radius)
        border.arcTo(arcBounds, -90f, 90f)
        border.lineTo(right, bottom - radius)
        arcBounds.set(right - 2 * radius, bottom - 2 * radius, right, bottom)
        border.arcTo(arcBounds, 0f, 90f)
        border.lineTo(left + radius, bottom)
        arcBounds.set(left, bottom - 2 * radius, left + 2 * radius, bottom)
        border.arcTo(arcBounds, 90f, 90f)
        border.lineTo(left, top + radius)
        arcBounds.set(left, top, left + 2 * radius, top + 2 * radius)
        border.arcTo(arcBounds, 180f, 90f)
        border.lineTo(w / 2f, top)
        border.close()
        measure.setPath(border, false)
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        paint.color = OverlayPalette.track
        canvas.drawPath(border, paint)
        paint.color = OverlayPalette.accent
        when {
            fraction >= 1f -> canvas.drawPath(border, paint)
            fraction > 0f -> {
                remainingPath.reset()
                measure.getSegment(measure.length * (1f - fraction), measure.length, remainingPath, true)
                canvas.drawPath(remainingPath, paint)
            }
        }
    }

    override fun performClick(): Boolean = super.performClick()
}
