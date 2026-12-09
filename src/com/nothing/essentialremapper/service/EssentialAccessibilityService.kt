package com.nothing.essentialremapper.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.nothing.essentialremapper.action.ActionExecutor
import com.nothing.essentialremapper.gesture.EssentialGestureDetector
import com.nothing.essentialremapper.model.ConfigStore

/**
 * Intercepts hardware Essential Key events when screen is interactive (works without Root).
 * Also supports live key calibration (Auto-Detect Key).
 */
class EssentialAccessibilityService : AccessibilityService() {

    private lateinit var config: ConfigStore
    private lateinit var executor: ActionExecutor
    private val detectors = mutableMapOf<String, EssentialGestureDetector>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        config = ConfigStore(this)
        executor = ActionExecutor(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val listener = calibrationListener
        if (listener != null && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            // Allow calibrating any physical button (Volume, Camera, Side/Essential, Headset, etc.);
            // only ignore Back so the user can still close the calibration sheet.
            if (event.keyCode != KeyEvent.KEYCODE_BACK) {
                calibrationListener = null
                listener(event.keyCode, event.scanCode)
                return true
            }
        }

        val profile = matchButtonProfile(event) ?: return super.onKeyEvent(event)
        val detector = detectors.getOrPut(profile.id) {
            EssentialGestureDetector(config, profile.id) { gesture ->
                executor.execute(gesture, profile.id, profile.keyCode)
            }
        }

        Log.d("EssentialRemapper", "KeyEvent btn=${profile.id} action=${event.action} key=${event.keyCode} scan=${event.scanCode} repeat=${event.repeatCount}")
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) detector.onKeyDown()
            KeyEvent.ACTION_UP -> detector.onKeyUp()
        }
        return true
    }

    private fun matchButtonProfile(event: KeyEvent): com.nothing.essentialremapper.model.ButtonProfile? {
        return config.getButtonProfiles().firstOrNull { p ->
            (p.scanCode > 0 && event.scanCode == p.scanCode) ||
                (p.keyCode > 0 && event.keyCode == p.keyCode)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != packageName && pkg != "com.android.systemui") {
                currentForegroundPackage = pkg
            }
        }
    }

    override fun onInterrupt() {
        detectors.values.forEach { it.reset() }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        detectors.values.forEach { it.reset() }
        detectors.clear()
        executor.shutdown()
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile
        var instance: EssentialAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        var calibrationListener: ((keyCode: Int, scanCode: Int) -> Unit)? = null
    }
}
