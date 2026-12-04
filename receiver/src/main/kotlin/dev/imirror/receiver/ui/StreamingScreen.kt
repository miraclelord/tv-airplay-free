// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.*
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import dev.imirror.receiver.R
import dev.imirror.receiver.airplay.StreamStats
import dev.imirror.receiver.util.Logger

class StreamingScreen @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) : FrameLayout(context, attrs, defStyleAttr) {
    var onShowControls: () -> Unit = {}
    private val surfaceView = SurfaceView(context)
    @Volatile private var surface: Surface? = null
    private var aspectMode = "fit"
    private var lastSize = -2 to -2
    private val handler = Handler(Looper.getMainLooper())
    private var touchGestures: GestureDetector? = null
    private val debugView = TextView(context).apply {
        setTextColor(context.getColor(R.color.status_running))
        setBackgroundResource(R.drawable.room_card)
        background?.alpha = 224
        textSize = 12f
        typeface = Typeface.MONOSPACE
        setPadding(dp(14), dp(10), dp(14), dp(10))
        visibility = GONE
    }
    private val hint = Button(context, null, 0, R.style.RoomButton).apply {
        setText(R.string.controls_hint); visibility = GONE; setOnClickListener { onShowControls() }
    }
    private val hideHint = Runnable { hint.visibility = GONE }
    private val tick = object : Runnable {
        override fun run() {
            if (!isShown) return
            applyViewport()
            if (StreamStats.overlayEnabled) {
                debugView.visibility = VISIBLE
                val summary = StreamStats.summary()
                if (debugView.text.toString() != summary) debugView.text = summary
            } else debugView.visibility = GONE
            handler.postDelayed(this, if (StreamStats.overlayEnabled) 500 else 1000)
        }
    }
    init {
        setBackgroundColor(Color.BLACK)
        addView(surfaceView, LayoutParams(-1, -1, Gravity.CENTER))
        addView(debugView, LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { topMargin = dp(24); leftMargin = dp(24) })
        addView(hint, LayoutParams(-2, dp(48), Gravity.BOTTOM or Gravity.END).apply { bottomMargin = dp(24); rightMargin = dp(24) })
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                surface = holder.surface
                StreamStats.videoSurfaceState = "created valid=${holder.surface.isValid}"
                Logger.i("StreamingScreen: ${StreamStats.videoSurfaceState}")
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                StreamStats.videoSurfaceState = "${width}x${height} valid=${holder.surface.isValid}"
                Logger.i("StreamingScreen: Surface ${StreamStats.videoSurfaceState}")
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                surface = null; StreamStats.videoSurfaceState = "destroyed"
                Logger.i("StreamingScreen: Surface destroyed")
            }
        })
        val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            private var opened = false
            override fun onDown(e: MotionEvent): Boolean { opened = false; return true }
            override fun onSingleTapUp(e: MotionEvent): Boolean { performClick(); return true }
            override fun onScroll(start: MotionEvent?, current: MotionEvent, dx: Float, dy: Float): Boolean {
                if (start != null && !opened && current.y - start.y > dp(48) && current.y - start.y > kotlin.math.abs(current.x - start.x)) {
                    opened = true; onShowControls()
                }
                return true
            }
        })
        isClickable = true
        isFocusableInTouchMode = true
        contentDescription = context.getString(R.string.controls_hint)
        touchGestures = gestures
    }
    override fun onTouchEvent(event: MotionEvent): Boolean = touchGestures?.onTouchEvent(event) ?: super.onTouchEvent(event)
    override fun performClick(): Boolean { super.performClick(); onShowControls(); return true }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    fun getSurface(): Surface? = surface?.takeIf { it.isValid }
    fun setAspectMode(mode: String) { if (aspectMode != mode) { aspectMode = mode; applyViewport() } }
    fun showControlsHint() { hint.visibility = VISIBLE; handler.removeCallbacks(hideHint); handler.postDelayed(hideHint, 5000) }
    fun refreshDiagnostics() { handler.removeCallbacks(tick); if (isShown) handler.post(tick) }
    private fun applyViewport() {
        val target = VideoViewport.size(StreamStats.videoWidth, StreamStats.videoHeight, width, height, aspectMode)
        if (target == lastSize) return
        lastSize = target
        surfaceView.layoutParams = (surfaceView.layoutParams as LayoutParams).apply { width = target.first; height = target.second; gravity = Gravity.CENTER }
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w,h,oldw,oldh); applyViewport() }
    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        handler.removeCallbacks(tick)
        if (visible) handler.post(tick)
    }
    override fun onDetachedFromWindow() { handler.removeCallbacks(tick); handler.removeCallbacks(hideHint); super.onDetachedFromWindow() }
}
