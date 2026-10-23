// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.ui

import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import dev.imirror.receiver.R
import dev.imirror.receiver.airplay.StreamStats
import dev.imirror.receiver.settings.AppSettings

/** In-window controls: no floating-window permission, codec restart or media copies. */
class StreamControls(context: Context) : FrameLayout(context) {
    var onChange: (AppSettings.() -> AppSettings) -> Unit = {}
    var onVolume: (Int, Boolean) -> Unit = { _, _ -> }
    var onDisconnect: () -> Unit = {}
    var onClosed: () -> Unit = {}
    private var settings = AppSettings.DEFAULT
    private var tracking = false
    private var dialog: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())
    private val dismissTask = Runnable { if (dialog == null && !tracking) hide() }
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(16)) }
    private val live = label(14)
    private val volumeLabel = label(16)
    private val volume = SeekBar(context).apply { max = 100; contentDescription = context.getString(R.string.controls_volume, 100) }
    private val resolution = button(R.string.setting_resolution) {
        openDialog(PresentationDialogs.resolution(context, settings.effectiveResolution) { selected ->
            onChange { copy(mirrorResolution = selected, forceHighResolution = false) }
        })
    }
    private val aspect = button(R.string.controls_aspect_title) {
        openDialog(PresentationDialogs.aspect(context, settings.effectiveAspect) { selected -> onChange { copy(aspectMode = selected) } })
    }
    private val mute = button(R.string.controls_mute) { onChange { copy(receiverMuted = !receiverMuted) } }
    private val debug = button(R.string.controls_debug_off) { onChange { copy(showDebugOverlay = !showDebugOverlay) } }

    init {
        visibility = GONE
        isClickable = true
        setBackgroundColor(0x55000000)
        setOnClickListener { hide() }
        val scroll = ScrollView(context).apply {
            setBackgroundResource(R.drawable.room_sheet)
            isFillViewport = true
            isClickable = true
            addView(column)
        }
        addView(scroll, LayoutParams(dp(392), LayoutParams.MATCH_PARENT, Gravity.END).apply {
            topMargin = dp(20); bottomMargin = dp(20); rightMargin = dp(20)
        })
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(label(22).apply { setText(R.string.controls_title) }, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button(R.string.controls_collapse) { hide() }, LinearLayout.LayoutParams(dp(80), dp(48)))
        column.addView(heading)
        column.addView(live, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16); topMargin = dp(4) })
        row(resolution); row(aspect)
        column.addView(volumeLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val volumeRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        volumeRow.addView(button(R.string.controls_less) { adjustVolume(-5) }.apply { text = "−" }, LinearLayout.LayoutParams(dp(48), dp(48)))
        volumeRow.addView(volume, LinearLayout.LayoutParams(0, dp(48), 1f))
        volumeRow.addView(button(R.string.controls_more) { adjustVolume(5) }.apply { text = "+" }, LinearLayout.LayoutParams(dp(48), dp(48)))
        column.addView(volumeRow)
        val toggles = LinearLayout(context)
        toggles.addView(mute, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(8) })
        toggles.addView(debug, LinearLayout.LayoutParams(0, dp(48), 1.2f))
        column.addView(toggles, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(8) })
        row(button(R.string.controls_end) { hide(); onDisconnect() }.apply { contentDescription = context.getString(R.string.controls_exit_note) })
        column.addView(label(13).apply { setText(R.string.controls_footer) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                settings = settings.copy(receiverVolume = value)
                volumeLabel.text = context.getString(R.string.controls_volume, value)
                volume.contentDescription = volumeLabel.text
                onVolume(value, !tracking); touchTimeout()
            }
            override fun onStartTrackingTouch(bar: SeekBar) { tracking = true; handler.removeCallbacks(dismissTask) }
            override fun onStopTrackingTouch(bar: SeekBar) { tracking = false; onVolume(bar.progress, true); touchTimeout() }
        })
        bind(settings)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun label(size: Int) = TextView(context).apply {
        textSize = size.toFloat(); setTextColor(context.getColor(if (size >= 16) R.color.text_primary else R.color.text_secondary))
    }
    private fun button(textRes: Int, action: () -> Unit) = Button(context, null, 0, R.style.RoomButton).apply {
        id = View.generateViewId(); setText(textRes); contentDescription = context.getString(textRes)
        setOnClickListener { touchTimeout(); action() }
    }
    private fun row(view: View) { column.addView(view, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(8) }) }
    private fun adjustVolume(delta: Int) {
        val value = (volume.progress + delta).coerceIn(0, 100)
        settings = settings.copy(receiverVolume = value)
        bind(settings); onVolume(value, true)
    }
    private fun openDialog(next: AlertDialog) {
        handler.removeCallbacks(dismissTask); dialog = next
        next.setOnDismissListener { dialog = null; touchTimeout() }
        next.show()
    }
    fun bind(value: AppSettings) {
        settings = value
        resolution.text = context.getString(R.string.controls_resolution, value.effectiveResolution)
        resolution.contentDescription = resolution.text
        aspect.text = context.getString(R.string.controls_aspect, context.getString(PresentationDialogs.aspectLabel(value.effectiveAspect)))
        aspect.contentDescription = aspect.text
        if (!tracking) volume.progress = value.receiverVolume.coerceIn(0, 100)
        volumeLabel.text = context.getString(R.string.controls_volume, volume.progress)
        mute.setText(if (value.receiverMuted) R.string.controls_unmute else R.string.controls_mute)
        mute.isSelected = value.receiverMuted
        debug.setText(if (value.showDebugOverlay) R.string.controls_debug_on else R.string.controls_debug_off)
        debug.isSelected = value.showDebugOverlay
        mute.contentDescription = mute.text; debug.contentDescription = debug.text
    }
    fun show() {
        visibility = VISIBLE; bringToFront()
        live.text = context.getString(R.string.controls_live, StreamStats.videoRes.ifEmpty { "—" }, StreamStats.videoFps)
        resolution.requestFocus(); touchTimeout()
    }
    fun hide() {
        handler.removeCallbacks(dismissTask)
        if (visibility == GONE) return
        visibility = GONE; clearFocus(); onClosed()
    }
    private fun touchTimeout() {
        handler.removeCallbacks(dismissTask)
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        if (isShown && dialog == null && !accessibility.isTouchExplorationEnabled) handler.postDelayed(dismissTask, 15_000)
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        val target = minOf(dp(392), (w-dp(40)).coerceAtLeast(1))
        val sheet = getChildAt(0)
        if (sheet.layoutParams.width != target) sheet.layoutParams = sheet.layoutParams.apply { width = target }
    }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean { touchTimeout(); return super.dispatchKeyEvent(event) }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean { touchTimeout(); return super.dispatchTouchEvent(event) }
    override fun focusSearch(focused: View?, direction: Int): View? {
        val target = super.focusSearch(focused, direction)
        var parent: android.view.ViewParent? = target?.parent
        while (parent != null) { if (parent === column) return target; parent = parent.parent }
        return focused ?: resolution
    }
    override fun onDetachedFromWindow() { handler.removeCallbacks(dismissTask); dialog?.dismiss(); super.onDetachedFromWindow() }
}
