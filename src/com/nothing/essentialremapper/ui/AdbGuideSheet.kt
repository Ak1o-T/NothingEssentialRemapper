package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.privilege.PrivilegeManager

/**
 * Interactive ADB commands bottom-sheet modeled after DiagnosticsSheet,
 * with identical slide-up/down, scrim, and drag-to-dismiss animations.
 */
object AdbGuideSheet {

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
            text = AppStrings.str("adb_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val adbEnabled = try {
            Settings.Global.getInt(activity.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Throwable) {
            false
        }
        val essentialDisabled = PrivilegeManager.areEssentialPackagesDisabled(activity)
        val statusBadge = TextView(activity).apply {
            text = AppStrings.str(if (adbEnabled) "adb_on_badge" else "adb_off_badge")
            setTextColor(
                Color.parseColor(if (adbEnabled) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_RED)
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        }
        headerRow.addView(titleView)
        headerRow.addView(statusBadge)
        dragZone.addView(headerRow)
        sheet.addView(dragZone)

        fun surfaceCardBg() = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(NothingTheme.surfaceInt)
        }

        // ADB USB Debugging status card (tap to open Developer Options)
        val adbStatusCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            setOnClickListener {
                try {
                    activity.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                } catch (_: Throwable) {
                    activity.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        adbStatusCard.addView(View(activity).apply {
            val size = dp(9)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(
                    Color.parseColor(
                        if (adbEnabled) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_RED
                    )
                )
            }
        })
        adbStatusCard.addView(TextView(activity).apply {
            text = AppStrings.str("adb_usb_row")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = NothingTheme.ntypeRegular
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        adbStatusCard.addView(TextView(activity).apply {
            text = "${AppStrings.str(if (adbEnabled) "on" else "off")}  ›"
            setTextColor(
                Color.parseColor(if (adbEnabled) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_RED)
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ndot
        })
        sheet.addView(adbStatusCard)

        // Description card
        val infoCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = surfaceCardBg()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        infoCard.addView(View(activity).apply {
            val size = dp(9)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(
                    Color.parseColor(
                        if (essentialDisabled) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_AMBER
                    )
                )
            }
        })
        infoCard.addView(TextView(activity).apply {
            text = AppStrings.str("adb_desc")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = NothingTheme.ntypeRegular
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        sheet.addView(infoCard)

        // Commands card
        val cmds = PrivilegeManager.buildAdbDisableCommands()
        val cmdCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = surfaceCardBg()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        cmdCard.addView(TextView(activity).apply {
            text = cmds
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextIsSelectable(true)
        })
        sheet.addView(cmdCard)

        // Bottom actions row: Copy + Close
        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        fun makeBtn(label: String, textColor: Int, marginEndDp: Int = 0, onClick: () -> Unit): LinearLayout {
            return LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
                clipToOutline = true
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (marginEndDp > 0) marginEnd = dp(marginEndDp)
                }
                addView(TextView(activity).apply {
                    text = label
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = NothingTheme.ndot
                    letterSpacing = 0.06f
                })
            }
        }

        btnRow.addView(makeBtn(AppStrings.str("copy"), NothingTheme.accentInt, marginEndDp = 8) {
            val cb = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("adb", cmds))
            Toast.makeText(activity, AppStrings.str("adb_copied"), Toast.LENGTH_SHORT).show()
        })
        btnRow.addView(makeBtn(AppStrings.str("close"), NothingTheme.textSecondaryInt) {
            dismissAnimated()
        })
        sheet.addView(btnRow)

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
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(440).toFloat()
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
