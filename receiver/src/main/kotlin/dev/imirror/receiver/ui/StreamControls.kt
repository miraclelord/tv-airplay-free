// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.ui

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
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

    private val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(14))
    }
    private val live = TextView(context).apply {
        textSize = 12f
        setTextColor(context.getColor(R.color.text_secondary))
    }
    private val volumeLabel = label(14, R.color.text_secondary)
    private val volume = SeekBar(context).apply {
        max = 100
        contentDescription = context.getString(R.string.controls_volume, 100)
        val accent = ColorStateList.valueOf(context.getColor(R.color.accent_blue))
        progressTintList = accent
        thumbTintList = accent
        progressBackgroundTintList = ColorStateList.valueOf(context.getColor(R.color.divider))
    }
    private val resolution = button(R.string.setting_resolution) {
        openDialog(PresentationDialogs.resolution(context, settings.effectiveResolution) { selected ->
            onChange { copy(mirrorResolution = selected, forceHighResolution = false) }
        })
    }
    private val aspect = button(R.string.controls_aspect_title) {
        openDialog(PresentationDialogs.aspect(context, settings.effectiveAspect) { selected ->
            onChange { copy(aspectMode = selected) }
        })
    }
    private val mute = button(R.string.controls_mute) { onChange { copy(receiverMuted = !receiverMuted) } }
    private val debug = button(R.string.controls_debug_off) { onChange { copy(showDebugOverlay = !showDebugOverlay) } }

    init {
        visibility = GONE
        isClickable = true
        setBackgroundColor(0x66000000)
        setOnClickListener { hide() }

        val scroll = ScrollView(context).apply {
            setBackgroundResource(R.drawable.room_sheet)
            isFillViewport = true
            isClickable = true
            addView(column)
        }
        addView(scroll, LayoutParams(dp(396), LayoutParams.MATCH_PARENT, Gravity.END).apply {
            topMargin = dp(20); bottomMargin = dp(20); rightMargin = dp(20)
        })

        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(label(20, R.color.text_primary, bold = true).apply {
            setText(R.string.controls_title)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button(R.string.controls_collapse) { hide() }, LinearLayout.LayoutParams(dp(80), dp(42)))
        column.addView(heading)

        val liveBadge = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.room_badge)
            setPadding(dp(10), dp(4), dp(12), dp(4))
        }
        val dot = View(context).apply {
            setBackgroundResource(R.drawable.status_dot)
            background.setTint(context.getColor(R.color.status_running))
        }
        liveBadge.addView(dot, LinearLayout.LayoutParams(dp(7), dp(7)).apply { rightMargin = dp(7) })
        liveBadge.addView(live)
        column.addView(liveBadge, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(6); bottomMargin = dp(10)
        })

        column.addView(sectionLabel(R.string.controls_section_video))
        row(resolution)
        row(aspect)

        column.addView(sectionLabel(R.string.controls_section_audio).apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(4)
        })
        column.addView(volumeLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2); bottomMargin = dp(2) })
        val volumeRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        volumeRow.addView(button(R.string.controls_less) { adjustVolume(-5) }.apply { text = "−" }, LinearLayout.LayoutParams(dp(44), dp(44)))
        volumeRow.addView(volume, LinearLayout.LayoutParams(0, dp(44), 1f))
        volumeRow.addView(button(R.string.controls_more) { adjustVolume(5) }.apply { text = "+" }, LinearLayout.LayoutParams(dp(44), dp(44)))
        column.addView(volumeRow)

        val toggles = LinearLayout(context)
        toggles.addView(mute, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(8) })
        toggles.addView(debug, LinearLayout.LayoutParams(0, dp(44), 1.2f))
        column.addView(toggles, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(10) })

        val endButton = Button(context, null, 0, R.style.RoomButtonDestructive).apply {
            id = View.generateViewId()
            setText(R.string.controls_end)
            contentDescription = context.getString(R.string.controls_exit_note)
            setOnClickListener { touchTimeout(); hide(); onDisconnect() }
        }
        row(endButton)

        column.addView(label(12, R.color.text_tertiary).apply {
            setText(R.string.controls_footer)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })

        volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                settings = settings.copy(receiverVolume = value)
                volumeLabel.text = context.getString(R.string.controls_volume, value)
                volume.contentDescription = volumeLabel.text
                onVolume(value, !tracking)
                touchTimeout()
            }
            override fun onStartTrackingTouch(bar: SeekBar) { tracking = true; handler.removeCallbacks(dismissTask) }
            override fun onStopTrackingTouch(bar: SeekBar) { tracking = false; onVolume(bar.progress, true); touchTimeout() }
        })
        bind(settings)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun label(size: Int, colorRes: Int, bold: Boolean = false) = TextView(context).apply {
        textSize = size.toFloat()
        setTextColor(context.getColor(colorRes))
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private fun sectionLabel(textRes: Int) = TextView(context).apply {
        setText(textRes)
        textSize = 12f
        setTextColor(context.getColor(R.color.accent_blue))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2); bottomMargin = dp(5) }
    }
    private fun button(textRes: Int, action: () -> Unit) = Button(context, null, 0, R.style.RoomButton).apply {
        id = View.generateViewId()
        setText(textRes)
        contentDescription = context.getString(textRes)
        setOnClickListener { touchTimeout(); action() }
    }
    private fun row(view: View) {
        column.addView(view, LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(6) })
    }
    private fun adjustVolume(delta: Int) {
        val value = (volume.progress + delta).coerceIn(0, 100)
        settings = settings.copy(receiverVolume = value)
        bind(settings)
        onVolume(value, true)
    }
    private fun openDialog(next: AlertDialog) {
        handler.removeCallbacks(dismissTask)
        dialog = next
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
        mute.contentDescription = mute.text
        debug.contentDescription = debug.text
    }
    fun show() {
        visibility = VISIBLE
        bringToFront()
        live.text = context.getString(R.string.controls_live, StreamStats.videoRes.ifEmpty { "—" }, StreamStats.videoFps)
        resolution.requestFocus()
        touchTimeout()
    }
    fun hide() {
        handler.removeCallbacks(dismissTask)
        if (visibility == GONE) return
        visibility = GONE
        clearFocus()
        onClosed()
    }
    private fun touchTimeout() {
        handler.removeCallbacks(dismissTask)
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        if (isShown && dialog == null && !accessibility.isTouchExplorationEnabled) {
            handler.postDelayed(dismissTask, 15_000)
        }
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val target = minOf(dp(396), (w - dp(40)).coerceAtLeast(1))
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
