// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.util

import android.content.Context
import android.os.Build
import android.util.Log
import dev.imirror.receiver.BuildConfig
import dev.imirror.receiver.airplay.StreamStats
import java.io.File
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import timber.log.Timber

/** Local, bounded diagnostic log. No uploader, analytics, or captured media. */
object LocalDiagnostics {
    private lateinit var folder: File
    private val lock = Any()
    private val writer = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        ArrayBlockingQueue<Runnable>(256), ThreadPoolExecutor.DiscardPolicy())

    fun init(context: Context) {
        folder = File(context.filesDir, "diagnostics").also { it.mkdirs() }
        Timber.plant(object : Timber.Tree() {
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                if (priority < Log.INFO) return
                val line = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date()) +
                    " [$priority] ${tag.orEmpty()} ${message.take(3000)}\n"
                writer.execute {
                    synchronized(lock) {
                        runCatching {
                            val current = File(folder, "receiver.log")
                            if (current.length() > 512 * 1024) {
                                current.copyTo(File(folder, "receiver.previous.log"), overwrite = true)
                                current.writeText("", Charsets.UTF_8)
                            }
                            current.appendText(line, Charsets.UTF_8)
                        }
                    }
                }
            }
        })
    }

    fun snapshot(context: Context): String = buildString {
        appendLine("TV AirPlay Free ${BuildConfig.VERSION_NAME}")
        appendLine("Target: Q0102/Q6011, Android 10, armeabi-v7a; MacBook Pro M1 macOS 27.0.1 (user supplied)")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}; Android ${Build.VERSION.RELEASE}; API ${Build.VERSION.SDK_INT}")
        appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("Surface output/PCM counters are diagnostics, not visual/audio or Mac compatibility confirmation.")
        appendLine(StreamStats.summary())
        appendLine("\nLAST SESSION (counters only; no visual/audio confirmation):")
        appendLine(StreamStats.lastSession.ifEmpty { "NONE" })
        appendLine("\nNETWORK (local interface addresses):")
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()?.forEach { iface ->
                if (iface.isUp && !iface.isLoopback) appendLine("${iface.name}: ${iface.inetAddresses.toList().joinToString { it.hostAddress.orEmpty() }}")
            }
        }.onFailure { appendLine("Network query failed: $it") }
        appendLine("\nLOCAL SELF TEST:")
        appendLine(context.getSharedPreferences("self-test", Context.MODE_PRIVATE).getString("lastResult", "NOT_RUN"))
        appendLine("\nLOCAL LOG (no media is stored):")
        if (::folder.isInitialized) synchronized(lock) {
            listOf("receiver.previous.log", "receiver.log").forEach { name ->
                val file = File(folder, name)
                if (file.exists()) appendLine(file.readText(Charsets.UTF_8))
            }
        }
    }
}
