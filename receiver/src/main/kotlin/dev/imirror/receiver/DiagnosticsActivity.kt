// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.imirror.receiver.airplay.AudioSelfTest
import dev.imirror.receiver.airplay.StreamStats
import dev.imirror.receiver.util.LocalDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DiagnosticsActivity : AppCompatActivity() {
    private lateinit var output: TextView
    private var selfTest: AudioSelfTest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.room_background)
            setPadding(dp(32), dp(22), dp(32), dp(24))
        }
        setContentView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            setText(R.string.room_diagnostics)
            setTextColor(getColor(R.color.text_primary))
            textSize = 22f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(Button(this, null, 0, R.style.RoomButton).apply {
            setText(R.string.diagnostics_back)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(-2, dp(48)))
        root.addView(header)

        val actionsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun actionButton(text: Int, click: () -> Unit) {
            actionsRow.addView(Button(this, null, 0, R.style.RoomButton).apply {
                setText(text)
                setOnClickListener { click() }
            }, LinearLayout.LayoutParams(-2, dp(48)).apply { rightMargin = dp(10) })
        }
        actionButton(R.string.diagnostics_refresh) { refresh() }
        actionButton(R.string.diagnostics_export) {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "text/plain"
                putExtra(Intent.EXTRA_TITLE, "tv-airplay-free-${System.currentTimeMillis()}.txt")
            }, 101)
        }
        actionButton(R.string.diagnostics_audio_test) {
            if (selfTest != null) return@actionButton
            if (StreamStats.audioActive || StreamStats.videoWidth > 0) {
                output.setText(R.string.diagnostics_disconnect_first)
                return@actionButton
            }
            output.setText(R.string.diagnostics_testing)
            val test = AudioSelfTest(applicationContext)
            selfTest = test
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) { test.run() }
                selfTest = null
                getSharedPreferences("self-test", MODE_PRIVATE).edit().putString("lastResult", result).apply()
                refresh()
            }
        }
        actionButton(R.string.diagnostics_license) {
            lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) {
                    assets.open("OPEN_SOURCE_NOTICES.txt").bufferedReader().use { it.readText() }
                }
                AlertDialog.Builder(this@DiagnosticsActivity).setTitle(R.string.diagnostics_license)
                    .setMessage(text).setPositiveButton(android.R.string.ok, null).show()
            }
        }
        val actionsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(actionsRow)
        }
        root.addView(actionsScroll, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(16)
            bottomMargin = dp(14)
        })

        val scroll = ScrollView(this).apply {
            setBackgroundResource(R.drawable.room_card)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        output = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setTextColor(getColor(R.color.text_primary))
            setTextIsSelectable(true)
        }
        scroll.addView(output)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        refresh()
    }

    private fun refresh() {
        lifecycleScope.launch {
            output.text = withContext(Dispatchers.IO) { LocalDiagnostics.snapshot(applicationContext) }
        }
    }

    @Deprecated("Uses the API 29 document picker contract")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != 101 || resultCode != RESULT_OK) return
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = contentResolver.openOutputStream(uri, "wt") ?: error("No output stream")
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(LocalDiagnostics.snapshot(applicationContext)) }
                }
            }
            output.text = if (result.isSuccess) getString(R.string.diagnostics_export_ok, uri.toString())
                else getString(R.string.diagnostics_export_failed, result.exceptionOrNull().toString())
        }
    }

    override fun onDestroy() { selfTest?.cancel(); super.onDestroy() }
}
