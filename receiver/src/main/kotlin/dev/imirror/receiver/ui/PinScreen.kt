package dev.imirror.receiver.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.imirror.receiver.R

/**
 * PinScreen — full-screen overlay that shows the AirPlay pairing PIN during SRP pair-setup (PIN
 * access control). The user reads the code here and types it on the Mac/iPhone to authorize pairing.
 */
class PinScreen @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val pinView: TextView

    init {
        setBackgroundResource(R.drawable.room_background)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.room_hero)
            setPadding(dp(56), dp(44), dp(56), dp(44))
        }
        val label = TextView(context).apply {
            text = context.getString(R.string.pairing_pin_title)
            setTextColor(color(R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
        }
        pinView = TextView(context).apply {
            setTextColor(color(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 68f)
            gravity = Gravity.CENTER
            letterSpacing = 0.25f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setBackgroundResource(R.drawable.room_card)
            setPadding(dp(36), dp(16), dp(36), dp(16))
        }
        val hint = TextView(context).apply {
            text = context.getString(R.string.pairing_pin_hint)
            setTextColor(color(R.color.text_tertiary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        }
        card.addView(label)
        card.addView(pinView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(20)
        })
        card.addView(hint)
        addView(card, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
    }

    fun setPin(pin: String) { pinView.text = pin }

    private fun color(res: Int): Int = try { context.getColor(res) } catch (_: Exception) { Color.WHITE }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
