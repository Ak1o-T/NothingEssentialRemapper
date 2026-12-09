package com.nothing.essentialremapper.gesture

import android.os.Handler
import android.os.Looper
import com.nothing.essentialremapper.model.ActionType
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.GestureType

/**
 * Classifies hardware key down/up edges into SINGLE, DOUBLE, TRIPLE, or LONG gestures
 * using configurable long-press and multi-click timing windows.
 * All state mutations are serialized on the main Looper.
 */
class EssentialGestureDetector(
    private val config: ConfigStore,
    private val buttonId: String = ConfigStore.DEFAULT_BUTTON_ID,
    private val onGesture: (GestureType) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var isKeyDown = false
    private var longPressTriggered = false
    private var clickCount = 0

    private val longPressRunnable = Runnable {
        if (isKeyDown) {
            longPressTriggered = true
            clickCount = 0
            handler.removeCallbacks(commitClicksRunnable)
            onGesture(GestureType.LONG)
        }
    }

    private val commitClicksRunnable = Runnable {
        val count = clickCount
        clickCount = 0
        when (count) {
            1 -> onGesture(GestureType.SINGLE)
            2 -> onGesture(GestureType.DOUBLE)
            3 -> onGesture(GestureType.TRIPLE)
        }
    }

    fun onKeyDown() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { onKeyDown() }
            return
        }
        if (isKeyDown) return
        isKeyDown = true
        longPressTriggered = false
        handler.removeCallbacks(commitClicksRunnable)
        handler.removeCallbacks(longPressRunnable)
        handler.postDelayed(longPressRunnable, config.longPressDelayMs)
    }

    fun onKeyUp() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { onKeyUp() }
            return
        }
        if (!isKeyDown) return
        isKeyDown = false
        handler.removeCallbacks(longPressRunnable)
        if (longPressTriggered) {
            longPressTriggered = false
            return
        }
        clickCount++
        val fgPkg = com.nothing.essentialremapper.service.EssentialAccessibilityService.currentForegroundPackage
        val hasTriple = (config.findPerAppRule(fgPkg, GestureType.TRIPLE) ?: config.getBinding(buttonId, GestureType.TRIPLE)).action != ActionType.NONE
        val hasDouble = (config.findPerAppRule(fgPkg, GestureType.DOUBLE) ?: config.getBinding(buttonId, GestureType.DOUBLE)).action != ActionType.NONE

        if (clickCount >= 3) {
            clickCount = 0
            handler.removeCallbacks(commitClicksRunnable)
            onGesture(GestureType.TRIPLE)
        } else if (clickCount == 2 && !hasTriple) {
            clickCount = 0
            handler.removeCallbacks(commitClicksRunnable)
            onGesture(GestureType.DOUBLE)
        } else if (clickCount == 1 && !hasDouble && !hasTriple) {
            clickCount = 0
            handler.removeCallbacks(commitClicksRunnable)
            onGesture(GestureType.SINGLE)
        } else {
            handler.postDelayed(commitClicksRunnable, config.multiClickWindowMs)
        }
    }

    fun reset() {
        handler.post {
            isKeyDown = false
            longPressTriggered = false
            clickCount = 0
            handler.removeCallbacksAndMessages(null)
        }
    }
}
