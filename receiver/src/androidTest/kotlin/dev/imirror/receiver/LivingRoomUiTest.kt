// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.imirror.receiver.airplay.StreamStats
import dev.imirror.receiver.settings.SettingsRepository
import dev.imirror.receiver.ui.StreamControls
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Real Android UI on the API29 emulator. Streaming UI is opened explicitly; no Mac or media claim. */
@RunWith(AndroidJUnit4::class)
class LivingRoomUiTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private val repo = SettingsRepository(context)
    private fun views(root: View): List<View> = listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { views(root.getChildAt(it)) } else emptyList()
    private fun waitFor(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 7000
        while (!condition()) { assertTrue("UI condition timed out", SystemClock.uptimeMillis() < deadline); SystemClock.sleep(50) }
        inst.waitForIdleSync()
    }
    private fun click(activity: MainActivity, text: Int) {
        inst.runOnMainSync { views(activity.window.decorView).filterIsInstance<Button>().first { it.isShown &&
            (it.text == context.getString(text) || it.contentDescription == context.getString(text)) }.performClick() }
        inst.waitForIdleSync()
    }
    private fun choose(text: Int) {
        waitFor { inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(context.getString(text))?.isNotEmpty() == true }
        val node = inst.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText(context.getString(text)).first()
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        inst.waitForIdleSync()
    }
    private fun capture(name: String) {
        inst.waitForIdleSync(); SystemClock.sleep(250)
        val folder = File(context.getExternalFilesDir(null), "ui-tests").apply { mkdirs() }
        val bitmap = inst.uiAutomation.takeScreenshot()
        try {
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        } finally { bitmap.recycle() }
    }
    @Test fun remoteTouchSettingsAndSurfaceStayConnected() {
        runBlocking { repo.resetToDefaults() }
        inst.setInTouchMode(false)
        val activity = inst.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            inst.waitForIdleSync(); SystemClock.sleep(1500)
            capture("home")
            inst.runOnMainSync { activity.findViewById<View>(R.id.nav_item_settings).performClick() }
            inst.waitForIdleSync(); capture("settings")
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            waitFor { activity.findViewById<View>(R.id.card_airplay)?.isShown == true }
            inst.runOnMainSync { activity.showStreamingScreen() }
            waitFor { activity.hasWindowFocus() && activity.getVideoSurface()?.isValid == true }
            capture("before-remote")
            val original = activity.getVideoSurface()
            // Android consumes a navigation key when leaving touch mode. A TV remote starts
            // in non-touch mode; gesture inputs are tested separately below.
            inst.setInTouchMode(false)
            waitFor { !activity.window.decorView.isInTouchMode && activity.currentFocus != null }
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            val controls = views(activity.window.decorView).filterIsInstance<StreamControls>().single()
            waitFor { controls.isShown }; capture("controls")
            repeat(10) {
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                inst.waitForIdleSync(); SystemClock.sleep(300)
                inst.runOnMainSync {
                    val focused = activity.currentFocus!!
                    assertTrue(views(controls).contains(focused))
                    val rect = Rect(); assertTrue(focused.getGlobalVisibleRect(rect)); assertTrue(rect.height() > 0)
                }
            }
            click(activity,R.string.controls_mute)
            waitFor { runBlocking { repo.settingsFlow.first().receiverMuted } }
            click(activity,R.string.controls_less); click(activity,R.string.controls_less)
            waitFor { runBlocking { repo.settingsFlow.first().receiverVolume == 90 } }
            click(activity,R.string.controls_unmute)
            waitFor { runBlocking { !repo.settingsFlow.first().receiverMuted } }
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_VOLUME_UP)
            waitFor { runBlocking { repo.settingsFlow.first().receiverVolume == 95 } }
            click(activity,R.string.controls_debug_off)
            waitFor { StreamStats.overlayEnabled }
            inst.runOnMainSync { views(controls).filterIsInstance<Button>().first { it.text == context.getString(R.string.controls_resolution,"1080p") }.performClick() }
            choose(R.string.controls_720)
            waitFor { runBlocking { repo.settingsFlow.first().effectiveResolution == "720p" } }
            inst.runOnMainSync { views(controls).filterIsInstance<Button>().first { it.text.toString().startsWith("画面比例") }.performClick() }
            choose(R.string.controls_classic)
            waitFor { runBlocking { repo.settingsFlow.first().effectiveAspect == "4:3" } }
            assertSame("Control changes must preserve the rendering Surface",original,activity.getVideoSurface())
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); waitFor { !controls.isShown }
            // A tap on the actual video view opens controls.
            val now = SystemClock.uptimeMillis()
            inst.sendPointerSync(MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,200f,300f,0))
            inst.sendPointerSync(MotionEvent.obtain(now,now+30,MotionEvent.ACTION_UP,200f,300f,0))
            waitFor { controls.isShown }; capture("controls-debug")
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); waitFor { !controls.isShown }
            val start = SystemClock.uptimeMillis()
            inst.sendPointerSync(MotionEvent.obtain(start,start,MotionEvent.ACTION_DOWN,200f,120f,0))
            repeat(8) { n -> inst.sendPointerSync(MotionEvent.obtain(start,start+30*(n+1),MotionEvent.ACTION_MOVE,200f,120f+40*(n+1),0)) }
            inst.sendPointerSync(MotionEvent.obtain(start,start+300,MotionEvent.ACTION_UP,200f,440f,0))
            waitFor { controls.isShown }
            assertSame(original,activity.getVideoSurface())
            SystemClock.sleep(15_200)
            assertFalse("Inactive controls auto-hide",controls.isShown)
            assertSame(original,activity.getVideoSurface())
        } finally { capture("last-state"); inst.runOnMainSync { activity.finish() } }
    }
}
