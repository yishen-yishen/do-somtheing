package com.mdashen.niyaogansha.overlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.mdashen.niyaogansha.app
import com.mdashen.niyaogansha.data.DurationPresets
import com.mdashen.niyaogansha.session.*
import com.mdashen.niyaogansha.system.*
import kotlin.math.abs

// Native Views here deliberately avoid orphan Compose lifecycle owners in WindowManager.
// All Activity pages use Compose Material 3. Only one overlay root exists at a time.
private class OverlayPanel(c: Context) : LinearLayout(c) {
    override fun performClick(): Boolean = super.performClick()
}

class OverlayManager(
    private val c: Context,
    private val start: (String, Int) -> Unit,
    private val end: (Boolean) -> Unit,
    private val extend: () -> Unit,
    private val fallback: (String) -> Unit,
    private val skipInput: (Int?) -> Unit,
    private val lockWithoutPurpose: (Int?) -> Unit,
    private val dismissReminder: () -> Unit
) {
    private val wm = c.getSystemService(WindowManager::class.java)
    private var inputPresetContainer: LinearLayout? = null
    private var inputMinutesField: EditText? = null
    private var inputPresets: List<Int> = emptyList()
    private var root: View? = null
    private var kind = ""
    private var countdownView: PurposeCountdownView? = null
    private var detailRemainingView: TextView? = null
    private var positionX = 0
    private var positionY = dp(40)
    private val prefs = c.getSharedPreferences("overlay_position", Context.MODE_PRIVATE)
    private var details = false
    private var timeoutDismissed = false
    fun resetDismissed() { timeoutDismissed = false }
    private fun dp(n: Int) = (n * c.resources.displayMetrics.density).toInt()
    init { positionX = prefs.getInt("x", 0); positionY = prefs.getInt("y", dp(40)) }
    fun hide() {
        root?.let { v ->
            c.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(v.windowToken, 0)
            runCatching { wm.removeViewImmediate(v) }.onFailure { c.app.logger.log("WINDOW_REMOVE_ERROR", it.toString()) }
        }
        inputPresetContainer = null; inputMinutesField = null; inputPresets = emptyList()
        root = null; kind = ""; countdownView = null; detailRemainingView = null
    }
    private fun panel(): OverlayPanel = OverlayPanel(c).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(16))
        background = GradientDrawable().apply { setColor(Color.rgb(241, 247, 241)); cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.rgb(191, 211, 196)) }
        elevation = dp(8).toFloat()
    }
    private fun text(parent: LinearLayout, value: String, size: Float = 17f): TextView = TextView(c).apply { text = value; textSize = size; setTextColor(Color.rgb(25, 55, 42)); setPadding(0, dp(6), 0, dp(6)); parent.addView(this) }
    private fun button(parent: LinearLayout, value: String, primary: Boolean = false, action: () -> Unit) {
        parent.addView(Button(c).apply {
            text = value
            if (primary) {
                backgroundTintList = ColorStateList.valueOf(OverlayPalette.accent)
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            }
            setOnClickListener { action() }
        })
    }
    private fun modalContainer(view: View, top: Int): FrameLayout = FrameLayout(c).apply {
        isClickable = true
        setOnClickListener { /* Consume taps on every blank part of the app area. */ }
        val scroll = ScrollView(c).apply { isFillViewport=false; addView(view) }
        addView(scroll, FrameLayout.LayoutParams(
            minOf(dp(340), wm.currentWindowMetrics.bounds.width() - dp(32)),
            FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin=top; bottomMargin=dp(16) })
    }
    private fun show(type: String, view: View): Boolean {
        if (kind == type) return true
        hide()
        if (!PermissionManager(c).overlay || !c.app.manager.options.value.overlay || !ScreenStateMonitor(c).unlocked) {
            if (type == "input") c.app.manager.failedPrompt("解锁后悬浮窗", "权限/悬浮窗开关/锁屏状态不允许")
            c.app.logger.log("OVERLAY_UNAVAILABLE", "$type：权限/开关/锁屏状态不允许"); fallback("请打开应用填写目的或查看当前会话"); return false
        }
        val bounds = wm.currentWindowMetrics.bounds
        val compactCountdown = type == "countdown"
        val floatingDetail = type == "detail"
        val modal = !compactCountdown && !floatingDetail
        if (compactCountdown) view.measure(
            View.MeasureSpec.makeMeasureSpec((bounds.width() - dp(24)).coerceAtLeast(1), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(bounds.height(), View.MeasureSpec.AT_MOST)
        )
        val horizontalLimit=if(compactCountdown) ((bounds.width()-view.measuredWidth)/2-dp(12)).coerceAtLeast(0) else 0
        val flags=if(modal) WindowManager.LayoutParams.FLAG_DIM_BEHIND
            else WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val lp = WindowManager.LayoutParams(
            if(modal) WindowManager.LayoutParams.MATCH_PARENT else if(floatingDetail) minOf(dp(340),bounds.width()-dp(32)) else WindowManager.LayoutParams.WRAP_CONTENT,
            if(modal) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = if(modal) 0 else positionX.coerceIn(-horizontalLimit,horizontalLimit)
            y = if(modal) 0 else if(floatingDetail) dp(80) else positionY.coerceIn(dp(28),(bounds.height()-dp(180)).coerceAtLeast(dp(28)))
            dimAmount = .22f; softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        val windowView = when {
            modal -> modalContainer(view,dp(if(type=="input") 56 else 80))
            floatingDetail -> ScrollView(c).apply {
                isFillViewport=false
                // Put the rounded surface on the scrolling viewport. A raised child inside
                // a tightly sized window clips its shadow into a rectangular corner patch.
                background=view.background
                view.background=null
                view.elevation=0f
                outlineProvider=ViewOutlineProvider.BACKGROUND
                clipToOutline=true
                overScrollMode=View.OVER_SCROLL_NEVER
                addView(view)
            }
            else -> view
        }
        return try { wm.addView(windowView, lp); root = windowView; kind = type; c.app.logger.log("OVERLAY_SHOWN", type); true }
        catch (e: Exception) { if(type=="input") c.app.manager.failedPrompt("解锁后悬浮窗",e.toString()) else c.app.manager.noteEvent("悬浮窗显示失败",e.toString()); c.app.logger.log("OVERLAY_ERROR", "$type $e"); fallback("悬浮窗失败，请打开应用操作"); false }
    }
    private fun fillPresetButtons(container: LinearLayout, custom: EditText, presets: List<Int>) {
        container.removeAllViews()
        // Keep four defaults on one row; five/six items wrap rather than squeeze the labels.
        presets.chunked(if (presets.size > 4) 3 else presets.size).forEach { group ->
            val row = LinearLayout(c)
            group.forEach { n ->
                row.addView(Button(c).apply {
                    text = DurationPresets.label(n)
                    isAllCaps = false
                    setSingleLine(true)
                    setPadding(dp(4), 0, dp(4), 0)
                    setOnClickListener { custom.setText(n.toString()) }
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
            container.addView(row)
        }
    }
    private fun refreshInputPresets() {
        val container = inputPresetContainer ?: return
        val field = inputMinutesField ?: return
        val presets = c.app.manager.options.value.quickMinutes
        if (presets != inputPresets) {
            fillPresetButtons(container, field, presets)
            inputPresets = presets
        }
    }
    fun input() {
        if (kind == "input") { refreshInputPresets(); return }
        val p = panel(); text(p, "你要干啥？", 25f)
        val purpose = EditText(c).apply { hint = "这次拿起手机，打算做什么？"; maxLines = 3; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE; filters = arrayOf(android.text.InputFilter.LengthFilter(200)) }; p.addView(purpose)
        val options = c.app.manager.options.value
        if (options.quickPurposes.isNotEmpty()) {
            val row = LinearLayout(c)
            options.orderedPurposeIndices.forEach { index ->
                val preset = options.quickPurposes[index]
                row.addView(Button(c).apply {
                    text = preset
                    isAllCaps = false
                    setSingleLine(true)
                    setOnClickListener {
                        purpose.setText(preset)
                        purpose.setSelection(purpose.length())
                        c.app.manager.selectQuickPurpose(index, preset)
                    }
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(4) })
            }
            p.addView(HorizontalScrollView(c).apply { addView(row) })
        }
        val custom = EditText(c).apply {
            hint = "1～180"; inputType = android.text.InputType.TYPE_CLASS_NUMBER
            contentDescription = "预计使用时长，单位分钟，范围1至180分钟"
            setText(DurationPresets.initialMinutes(c.app.manager.options.value.quickMinutes).toString()); filters = arrayOf(android.text.InputFilter.LengthFilter(3))
        }
        val presets = c.app.manager.options.value.quickMinutes
        val choices = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        fillPresetButtons(choices, custom, presets)
        p.addView(choices)
        val timeInput = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
        timeInput.addView(custom, LinearLayout.LayoutParams(0, -2, 1f))
        text(timeInput, "分钟", 16f).setPadding(dp(8), 0, dp(4), 0)
        p.addView(timeInput)
        button(p, "开始使用", primary = true) {
            val n = custom.text.toString().toIntOrNull()
            when { purpose.text.isBlank() -> purpose.error = "请填写本次目的"
                n == null || n !in 1..180 -> custom.error = "请输入 1～180 分钟"
                else -> { val value = purpose.text.toString(); hide(); start(value, n) } }
        }
        button(p, "本次不填写/关闭") { val selected=custom.text.toString().toIntOrNull(); hide(); skipInput(selected) }
        button(p, "不干啥/锁屏") { val selected=custom.text.toString().toIntOrNull(); hide(); lockWithoutPurpose(selected) }
        text(p, "自愿提醒，可随时关闭。不会替换系统锁屏。", 12f)
        if (show("input", p)) {
            c.app.manager.openPrompt("解锁后悬浮窗")
            inputPresetContainer = choices; inputMinutesField = custom; inputPresets = presets
            purpose.requestFocus()
        }
    }
    fun countdown(s: SessionState) {
        if (kind != "countdown") {
            val p = PurposeCountdownView(c, minOf(dp(265), wm.currentWindowMetrics.bounds.width() - dp(24))).apply { bind(s.purpose, s.remaining(SystemClock.elapsedRealtime()), s.totalMs) }
            if (!show("countdown", p)) return
            countdownView = p
            var downX = 0f; var downY = 0f; var baseX = 0; var baseY = 0; var moved = false
            p.setOnClickListener { details=true; detail(c.app.manager.state.value) }
            p.setOnTouchListener { v, e ->
                val lp = v.layoutParams as WindowManager.LayoutParams
                when(e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX=e.rawX; downY=e.rawY; baseX=lp.x; baseY=lp.y; moved=false; true }
                    MotionEvent.ACTION_MOVE -> {
                        if (abs(e.rawX-downX)+abs(e.rawY-downY)>dp(6)) moved=true
                        val b=wm.currentWindowMetrics.bounds
                        val limit=((b.width()-v.width)/2-dp(12)).coerceAtLeast(0)
                        lp.x=(baseX+(e.rawX-downX).toInt()).coerceIn(-limit,limit)
                        lp.y=(baseY+(e.rawY-downY).toInt()).coerceIn(dp(28),(b.height()-v.height-dp(28)).coerceAtLeast(dp(28)))
                        runCatching { wm.updateViewLayout(v,lp) }.onFailure { c.app.logger.log("WINDOW_MOVE_ERROR",it.toString()); hide() }; true
                    }
                    MotionEvent.ACTION_UP -> { positionX=lp.x; positionY=lp.y; prefs.edit().putInt("x",positionX).putInt("y",positionY).apply(); if(!moved) v.performClick(); true }
                    else -> true
                }
            }
        }
        countdownView?.bind(s.purpose, s.remaining(SystemClock.elapsedRealtime()), s.totalMs)
    }
    private fun detail(s: SessionState) {
        val p=panel(); text(p,s.purpose,22f)
        val remaining=text(p,"剩余 ${formatTime(s.remaining(SystemClock.elapsedRealtime()))}")
        button(p,"主动结束会话并锁屏") { details=false; end(true) }
        button(p,"返回倒计时") { details=false; hide(); countdown(c.app.manager.state.value) }
        if(show("detail",p)) detailRemainingView=remaining
    }
    fun render(s: SessionState) {
        when(s.phase) {
            Phase.RUNNING -> {
                timeoutDismissed=false
                if(kind=="detail") detailRemainingView?.text="剩余 ${formatTime(s.remaining(SystemClock.elapsedRealtime()))}"
                else countdown(s)
            }
            Phase.PAUSED -> hide()
            Phase.EXPIRED -> timeout(s)
            Phase.IDLE -> if(kind == "input") refreshInputPresets() else hide()
        }
    }
    fun timeout(s: SessionState) {
        if(kind == "timeout" || timeoutDismissed) return
        val p=panel(); text(p,"时间到了",26f); text(p,"你原本打算做的事情完成了吗？"); text(p,s.purpose)
        button(p,"结束使用并锁屏",primary=true) { end(true) }
        if(s.extensions<SessionState.MAX_EXTENSIONS) button(p,"再给我 5 分钟（${s.extensions}/${SessionState.MAX_EXTENSIONS}）") { hide(); extend() }
        button(p,"关闭提醒并结束") { timeoutDismissed=true; hide(); dismissReminder() }
        show("timeout",p)
    }
    fun configurationChanged() { hide() }
    fun hasWindow() = root != null
}
