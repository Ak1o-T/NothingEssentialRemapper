package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.nothing.essentialremapper.R
import com.nothing.essentialremapper.model.AppStrings

/**
 * Interactive "About Essential Remapper" bottom-sheet modeled after DiagnosticsSheet,
 * with identical slide-up/down, scrim, and drag-to-dismiss animations.
 */
object AboutSheet {

    fun show(activity: Activity) {
        NothingTheme.initFonts(activity)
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
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(460).toFloat()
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
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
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
            setPadding(dp(4), 0, dp(4), dp(14))
        }
        headerRow.addView(ImageView(activity).apply {
            val size = dp(38)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(12) }
            setImageResource(R.mipmap.ic_launcher_round)
            scaleType = ImageView.ScaleType.FIT_CENTER
        })
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = "ESSENTIAL REMAPPER"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
        })
        titleCol.addView(TextView(activity).apply {
            text = AppStrings.str("settings_about_title")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ntypeRegular
        })
        headerRow.addView(titleCol)
        dragZone.addView(headerRow)
        sheet.addView(dragZone)

        // Info card built from localized settings_about_msg lines
        val infoCard = NothingTheme.settingsGroupCard(activity)
        val lines = AppStrings.str(
            "settings_about_msg",
            activity.packageName,
            Build.MODEL,
            Build.VERSION.RELEASE
        ).split("\n").filter { it.isNotBlank() }

        lines.forEachIndexed { idx, line ->
            val colonIdx = line.indexOf(':')
            val label = if (colonIdx > 0) line.substring(0, colonIdx).trim() else ""
            val value = if (colonIdx > 0) line.substring(colonIdx + 1).trim() else line.trim()

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(13), dp(18), dp(13))
            }
            if (label.isNotEmpty()) {
                row.addView(TextView(activity).apply {
                    text = label
                    setTextColor(NothingTheme.textSecondaryInt)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = NothingTheme.ntypeRegular
                    layoutParams = LinearLayout.LayoutParams(dp(106), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(10)
                    }
                })
            }
            row.addView(TextView(activity).apply {
                text = value
                setTextColor(if (idx == 0) NothingTheme.accentInt else NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = if (idx == 0) NothingTheme.ndot else NothingTheme.ntypeHeadline
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            infoCard.addView(row)
            if (idx < lines.lastIndex) {
                infoCard.addView(NothingTheme.divider(activity))
            }
        }
        sheet.addView(infoCard)

        // Close button
        val closeBtn = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { dismissAnimated() }
            addView(TextView(activity).apply {
                text = AppStrings.str("ok").uppercase()
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
            })
        }
        sheet.addView(closeBtn)

        // Drag-to-dismiss on header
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
                    val nextY = (startTranslationY + (ev.rawY - dragStartY)).coerceAtLeast(0f)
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

                    val h = sheet.height.coerceAtLeast(dp(360)).toFloat()
                    if (sheet.translationY > h * 0.25f || vy > 1100f) {
                        dismissAnimated()
                    } else {
                        scrim.animate().alpha(1f).setDuration(200L).start()
                        sheet.animate()
                            .translationY(0f)
                            .withLayer()
                            .setDuration(220L)
                            .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                            .start()
                    }
                    true
                }
                else -> false
            }
        }

        sheet.visibility = View.INVISIBLE
        dialog.setContentView(rootContainer)
        dialog.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setWindowAnimations(0)
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            setDecorFitsSystemWindows(false)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            navigationBarDividerColor = Color.TRANSPARENT
            isNavigationBarContrastEnforced = false
            isStatusBarContrastEnforced = false
            decorView.windowInsetsController?.setSystemBarsAppearance(
                if (NothingTheme.isLightTheme) {
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                } else {
                    0
                },
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        }
        dialog.show()
        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(460).toFloat()
            sheet.translationY = h
            sheet.visibility = View.VISIBLE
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
