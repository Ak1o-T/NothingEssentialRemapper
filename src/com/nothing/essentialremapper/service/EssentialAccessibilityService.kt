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
    private lateinit var detector: EssentialGestureDetector

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        config = ConfigStore(this)
        executor = ActionExecutor(this)
        detector = EssentialGestureDetector(config) { gesture ->
            executor.execute(gesture)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val listener = calibrationListener
        if (listener != null && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            // Ignore standard volume/power/back/home keys during calibration unless explicitly pressed
            if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP &&
                event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN &&
                event.keyCode != KeyEvent.KEYCODE_POWER &&
                event.keyCode != KeyEvent.KEYCODE_BACK
            ) {
                config.keyCode = event.keyCode
                config.scanCode = event.scanCode
                calibrationListener = null
                listener(event.keyCode, event.scanCode)
                return true
            }
        }

        if (!isEssentialKey(event)) {
            return super.onKeyEvent(event)
        }

        Log.d("EssentialRemapper", "KeyEvent action=${event.action} key=${event.keyCode} scan=${event.scanCode} repeat=${event.repeatCount}")
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) detector.onKeyDown()
            KeyEvent.ACTION_UP -> detector.onKeyUp()
        }
        return true
    }

    private fun isEssentialKey(event: KeyEvent): Boolean {
        val savedKeyCode = config.keyCode
        val savedScanCode = config.scanCode
        if (savedScanCode > 0 && event.scanCode == savedScanCode) return true
        if (savedKeyCode > 0 && event.keyCode == savedKeyCode) return true
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used; key events are handled via onKeyEvent
    }

    override fun onInterrupt() {
        detector.reset()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        detector.reset()
        executor.shutdown()
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile
        var instance: EssentialAccessibilityService? = null
            private set

        @Volatile
        var calibrationListener: ((keyCode: Int, scanCode: Int) -> Unit)? = null
    }
}
