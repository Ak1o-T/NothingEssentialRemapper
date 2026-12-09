package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.service.EssentialAccessibilityService

/**
 * Interactive Key Calibration bottom-sheet modeled after DiagnosticsSheet,
 * with identical slide-up/down, scrim, and drag-to-dismiss animations.
 */
object CalibrationSheet {

    fun show(
        activity: Activity,
        onKeyCaptured: ((keyCode: Int, scanCode: Int) -> Unit)? = null,
        onCalibrated: (() -> Unit)? = null
    ) {
        NothingTheme.initFonts(activity)
        val config = ConfigStore(activity)
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dp = { v: Int -> NothingTheme.dp(activity, v) }

        val rootContainer = FrameLayout(activity)
        val scrim = View(activity).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(scrim)

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(NothingTheme.bgInt)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootContainer.addView(sheet)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            sheet.setPadding(dp(18), dp(16), dp(18), dp(18) + bars.bottom)
            insets
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            EssentialAccessibilityService.calibrationListener = null
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(500).toFloat()
            scrim.animate()
                .alpha(0f)
                .setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .start()
            sheet.animate()
                .translationY(h)
                .withLayer()
                .setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction { dialog.dismiss() }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dialog.setOnCancelListener { EssentialAccessibilityService.calibrationListener = null }
        dialog.setOnDismissListener { EssentialAccessibilityService.calibrationListener = null }
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        // Drag zone (handle bar + title row)
        val dragZone = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(2)
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(3).toFloat()
                setColor(Color.parseColor("#52525A"))
            }
        })

        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(16))
        }
        val titleView = TextView(activity).apply {
            text = AppStrings.str("cal_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val statusBadge = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        }
        headerRow.addView(titleView)
        headerRow.addView(statusBadge)
        dragZone.addView(headerRow)
        sheet.addView(dragZone)

        // Status card (waiting / detected / service off)
        val statusDot = View(activity).apply {
            val size = dp(9)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
        }
        val statusText = TextView(activity).apply {
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = NothingTheme.ntypeRegular
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun surfaceCardBg() = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(NothingTheme.surfaceInt)
        }

        val statusCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = surfaceCardBg()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        statusCard.addView(statusDot)
        statusCard.addView(statusText)
        sheet.addView(statusCard)

        // KeyCode & ScanCode readout card
        fun metricBox(label: String): Pair<LinearLayout, TextView> {
            val box = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = surfaceCardBg()
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            box.addView(TextView(activity).apply {
                text = label
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.08f
            })
            val valView = TextView(activity).apply {
                text = "—"
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                typeface = NothingTheme.ndot
                setPadding(0, dp(4), 0, 0)
            }
            box.addView(valView)
            return box to valView
        }

        val (keyBox, keyCodeVal) = metricBox("KEYCODE")
        val (scanBox, scanCodeVal) = metricBox("SCANCODE")
        (keyBox.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)

        val metricsRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        metricsRow.addView(keyBox)
        metricsRow.addView(scanBox)
        sheet.addView(metricsRow)

        // Bottom action button (Open Accessibility or Retry / Close)
        val actionBtn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val actionLabel = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        }
        actionBtn.addView(actionLabel)
        sheet.addView(actionBtn)

        val resetBtn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        resetBtn.addView(TextView(activity).apply {
            text = AppStrings.str("cal_reset_essential")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        })
        sheet.addView(resetBtn)

        fun formatKeyLabel(keyCode: Int, scanCode: Int): String {
            return if (keyCode > 0) {
                android.view.KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
            } else if (scanCode == 250) {
                "ESSENTIAL KEY"
            } else {
                "SCAN $scanCode"
            }
        }

        fun setDotColor(hex: String) {
            statusDot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(hex))
            }
        }

        fun updateResetVisibility() {
            resetBtn.visibility = if (config.keyCode != -1 || config.scanCode != 250) View.VISIBLE else View.GONE
        }

        fun applySavedReadout(keyCode: Int, scanCode: Int, badge: String, msg: String) {
            statusBadge.text = badge
            statusBadge.setTextColor(Color.parseColor(NothingTheme.ACCENT_GREEN))
            setDotColor(NothingTheme.ACCENT_GREEN)
            statusText.text = "$msg (${formatKeyLabel(keyCode, scanCode)})"
            keyCodeVal.text = if (keyCode >= 0) keyCode.toString() else "—"
            scanCodeVal.text = if (scanCode > 0) scanCode.toString() else "—"
            val green = Color.parseColor(NothingTheme.ACCENT_GREEN)
            keyCodeVal.setTextColor(if (keyCode >= 0) green else NothingTheme.textSecondaryInt)
            scanCodeVal.setTextColor(if (scanCode > 0) green else NothingTheme.textSecondaryInt)
            updateResetVisibility()
        }

        resetBtn.setOnClickListener {
            EssentialAccessibilityService.calibrationListener = null
            config.keyCode = -1
            config.scanCode = 250
            applySavedReadout(
                -1,
                250,
                AppStrings.str("cal_saved_badge"),
                AppStrings.str("cal_saved_msg")
            )
            actionLabel.text = AppStrings.str("cal_recalibrate")
            actionLabel.setTextColor(NothingTheme.textPrimaryInt)
            onCalibrated?.invoke()
        }

        fun startListening() {
            val accOk = EssentialAccessibilityService.instance != null
            if (!accOk) {
                statusBadge.text = AppStrings.str("off")
                statusBadge.setTextColor(Color.parseColor(NothingTheme.ACCENT_RED))
                setDotColor(NothingTheme.ACCENT_RED)
                statusText.text = AppStrings.str("cal_acc_off_msg")
                val savedKey = config.keyCode
                val savedScan = config.scanCode
                keyCodeVal.text = if (savedKey >= 0) savedKey.toString() else "—"
                scanCodeVal.text = if (savedScan > 0) savedScan.toString() else "—"
                keyCodeVal.setTextColor(NothingTheme.textSecondaryInt)
                scanCodeVal.setTextColor(NothingTheme.textSecondaryInt)
                actionLabel.text = AppStrings.str("cal_open_acc")
                actionLabel.setTextColor(NothingTheme.accentInt)
                actionBtn.setOnClickListener {
                    dismissAnimated()
                    activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                EssentialAccessibilityService.calibrationListener = null
                return
            }

            statusBadge.text = AppStrings.str("cal_waiting_badge")
            statusBadge.setTextColor(Color.parseColor(NothingTheme.ACCENT_AMBER))
            setDotColor(NothingTheme.ACCENT_AMBER)
            statusText.text = AppStrings.str("cal_waiting_msg")
            keyCodeVal.text = "…"
            scanCodeVal.text = "…"
            keyCodeVal.setTextColor(NothingTheme.textSecondaryInt)
            scanCodeVal.setTextColor(NothingTheme.textSecondaryInt)
            actionLabel.text = AppStrings.str("cancel")
            actionLabel.setTextColor(NothingTheme.textSecondaryInt)
            actionBtn.setOnClickListener { dismissAnimated() }

            EssentialAccessibilityService.calibrationListener = { keyCode, scanCode ->
                activity.runOnUiThread {
                    if (!dialog.isShowing || isDismissing) return@runOnUiThread
                    EssentialAccessibilityService.calibrationListener = null
                    if (onKeyCaptured != null) {
                        onKeyCaptured(keyCode, scanCode)
                        dismissAnimated()
                        return@runOnUiThread
                    }
                    config.keyCode = keyCode
                    config.scanCode = scanCode
                    applySavedReadout(
                        keyCode,
                        scanCode,
                        AppStrings.str("cal_done_badge"),
                        AppStrings.str("cal_done_msg")
                    )
                    actionLabel.text = AppStrings.str("cal_repeat")
                    actionLabel.setTextColor(NothingTheme.textPrimaryInt)
                    actionBtn.setOnClickListener { startListening() }
                    onCalibrated?.invoke()
                }
            }
        }

        if (onKeyCaptured == null && EssentialAccessibilityService.instance != null && (config.scanCode > 0 || config.keyCode >= 0)) {
            applySavedReadout(
                config.keyCode,
                config.scanCode,
                AppStrings.str("cal_saved_badge"),
                AppStrings.str("cal_saved_msg")
            )
            actionLabel.text = AppStrings.str("cal_recalibrate")
            actionLabel.setTextColor(NothingTheme.textPrimaryInt)
            actionBtn.setOnClickListener { startListening() }
        } else {
            startListening()
        }

        // Drag-to-dismiss on header (only downward)
        var dragStartY = 0f
        var startTranslationY = 0f
        var velocityTracker: VelocityTracker? = null
        dragZone.setOnTouchListener { _, ev ->
            if (isDismissing) return@setOnTouchListener true
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sheet.animate().cancel()
                    scrim.animate().cancel()
                    dragStartY = ev.rawY
                    startTranslationY = sheet.translationY
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(ev)
                    val delta = ev.rawY - dragStartY
                    val nextY = (startTranslationY + delta).coerceAtLeast(0f)
                    sheet.translationY = nextY
                    val h = sheet.height.coerceAtLeast(1).toFloat()
                    scrim.alpha = (1f - (nextY / h)).coerceIn(0f, 1f)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.addMovement(ev)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null
                    val threshold = sheet.height * 0.28f
                    if (sheet.translationY > threshold || vy > 900f) {
                        dismissAnimated()
                    } else {
                        scrim.animate().alpha(1f).setDuration(220L).start()
                        sheet.animate()
                            .translationY(0f)
                            .setDuration(220L)
                            .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.3f, 1f))
                            .start()
                    }
                    true
                }
                else -> false
            }
        }

        sheet.visibility = View.INVISIBLE
        dialog.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dialog.window)

        dialog.show()

        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(420).toFloat()
            sheet.translationY = h
            sheet.visibility = View.VISIBLE
            scrim.alpha = 0f
            scrim.animate()
                .alpha(1f)
                .setDuration(250L)
                .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                .start()
            sheet.animate()
                .translationY(0f)
                .withLayer()
                .setDuration(250L)
                .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                .start()
        }
    }
}
