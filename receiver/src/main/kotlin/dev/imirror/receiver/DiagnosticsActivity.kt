// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        setContentView(root)
        fun button(text: Int, click: () -> Unit) {
            root.addView(Button(this).apply { setText(text); setOnClickListener { click() } },
                LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        button(R.string.diagnostics_refresh) { refresh() }
        button(R.string.diagnostics_export) {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "text/plain"
                putExtra(Intent.EXTRA_TITLE, "tv-airplay-free-${System.currentTimeMillis()}.txt")
            }, 101)
        }
        button(R.string.diagnostics_audio_test) {
            if (selfTest != null) return@button
            if (StreamStats.audioActive || StreamStats.videoWidth > 0) {
                output.setText(R.string.diagnostics_disconnect_first)
                return@button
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
        button(R.string.diagnostics_license) {
            lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) {
                    assets.open("OPEN_SOURCE_NOTICES.txt").bufferedReader().use { it.readText() }
                }
                AlertDialog.Builder(this@DiagnosticsActivity).setTitle(R.string.diagnostics_license)
                    .setMessage(text).setPositiveButton(android.R.string.ok, null).show()
            }
        }
        button(R.string.diagnostics_back) { finish() }
        val scroll = ScrollView(this)
        output = TextView(this).apply { textSize = 16f; setTextIsSelectable(true) }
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
