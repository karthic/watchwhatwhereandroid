package com.watchwhatwhere.app

import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream

/**
 * Device helpers for the smoke tests: screenshots, and switching the emulator's network off and
 * on (shell commands through UiAutomation, which runs them as the adb shell user).
 */
object SmokeDevice {
    private const val TAG = "SmokeTest"

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    /**
     * Saves the screen to <app external files>/screenshots/[name].png, i.e.
     * /sdcard/Android/data/com.watchwhatwhere.app.debug/files/screenshots (CI pulls that folder).
     * Never fails the test: a missing screenshot is only logged.
     */
    fun screenshot(name: String) {
        try {
            instrumentation.waitForIdleSync()
            val bitmap = instrumentation.uiAutomation.takeScreenshot()
            if (bitmap == null) {
                Log.w(TAG, "No screenshot for $name")
                return
            }
            val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "screenshots")
            dir.mkdirs()
            FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            Log.i(TAG, "Screenshot $name")
        } catch (e: Exception) {
            Log.w(TAG, "Screenshot $name failed", e)
        }
    }

    /** Runs [command] as the shell user and returns what it printed. */
    fun shell(command: String): String {
        val pfd = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }.trim()
    }

    /** Wi-Fi and mobile data off (or back on). */
    fun setNetwork(enabled: Boolean) {
        val state = if (enabled) "enable" else "disable"
        Log.i(TAG, "svc wifi $state: ${shell("svc wifi $state")}")
        Log.i(TAG, "svc data $state: ${shell("svc data $state")}")
    }

    /** Airplane mode: the stronger way to cut the network if Wi-Fi/data off isn't enough. */
    fun setAirplaneMode(enabled: Boolean) {
        val state = if (enabled) "enable" else "disable"
        Log.i(TAG, "airplane-mode $state: ${shell("cmd connectivity airplane-mode $state")}")
    }

    /** True when Android has a validated internet connection (what the app calls online). */
    fun isOnline(): Boolean {
        val cm = instrumentation.targetContext.getSystemService(ConnectivityManager::class.java)
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Waits (real time, off the main thread) until [isOnline] equals [online]; false on timeout. */
    fun waitForOnline(online: Boolean, timeoutMs: Long): Boolean {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (isOnline() == online) return true
            SystemClock.sleep(500)
        }
        return isOnline() == online
    }
}
