package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.Dialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.PowerManager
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
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import java.util.concurrent.Executors

/**
 * Interactive Diagnostics bottom-sheet modeled after buttonoo's DIAGNOSTICS sheet,
 * with identical slide-up/down, scrim, and drag-to-dismiss animations.
 */
object DiagnosticsSheet {

    private data class DiagItem(
        val title: String,
        val ok: Boolean,
        val statusText: String,
        val onClick: () -> Unit
    )

    fun show(activity: Activity): () -> Unit {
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
            text = AppStrings.str("diag_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val counterView = TextView(activity).apply {
            text = AppStrings.str("of_count", 0, 5)
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        }
        headerRow.addView(titleView)
        headerRow.addView(counterView)
        dragZone.addView(headerRow)
        sheet.addView(dragZone)

        val cardsContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        sheet.addView(cardsContainer)

        fun renderItems(hasRoot: Boolean, shizukuOk: Boolean) {
            cardsContainer.removeAllViews()
            val accOk = EssentialAccessibilityService.instance != null
            val overlayOk = Settings.canDrawOverlays(activity)
            val nm = activity.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val dndOk = nm.isNotificationPolicyAccessGranted
            val pm = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
            val batteryOk = pm.isIgnoringBatteryOptimizations(activity.packageName)
            val essentialOff = PrivilegeManager.areEssentialPackagesDisabled(activity)

            val items = listOf(
                DiagItem(AppStrings.str("diag_acc"), accOk, AppStrings.str(if (accOk) "on" else "off")) {
                    activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                DiagItem(AppStrings.str("diag_overlay"), overlayOk, AppStrings.str(if (overlayOk) "yes_ok" else "no")) {
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}"))
                    )
                },
                DiagItem(AppStrings.str("diag_dnd"), dndOk, AppStrings.str(if (dndOk) "yes_ok" else "no")) {
                    activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                },
                DiagItem(AppStrings.str("diag_battery"), batteryOk, AppStrings.str(if (batteryOk) "yes_ok" else "no")) {
                    try {
                        val intent = if (!batteryOk) {
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${activity.packageName}")
                            )
                        } else {
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        }
                        activity.startActivity(intent)
                    } catch (_: Throwable) {
                        activity.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${activity.packageName}")
                            )
                        )
                    }
                },
                DiagItem(
                    AppStrings.str("diag_essential"),
                    essentialOff,
                    AppStrings.str(if (essentialOff) "disabled_short" else "active_short")
                ) {
                    NothingTheme.openWithSlide(activity, Intent(activity, SystemPrivilegesActivity::class.java))
                }
            )

            val passed = items.count { it.ok }
            counterView.text = AppStrings.str("of_count", passed, items.size)
            counterView.setTextColor(
                if (passed == items.size) Color.parseColor(NothingTheme.ACCENT_GREEN) else NothingTheme.textSecondaryInt
            )

            items.forEachIndexed { idx, item ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
                    clipToOutline = true
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { item.onClick() }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx < items.lastIndex) bottomMargin = dp(8)
                    }
                }

                card.addView(View(activity).apply {
                    val size = dp(9)
                    layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(
                            Color.parseColor(
                                if (item.ok) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_RED
                            )
                        )
                    }
                })

                card.addView(TextView(activity).apply {
                    text = item.title
                    setTextColor(NothingTheme.textPrimaryInt)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = NothingTheme.ntypeRegular
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                card.addView(TextView(activity).apply {
                    text = "${item.statusText}  ›"
                    setTextColor(
                        if (item.ok) Color.parseColor(NothingTheme.ACCENT_GREEN) else NothingTheme.textSecondaryInt
                    )
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = NothingTheme.ndot
                })
                cardsContainer.addView(card)
            }
        }

        val refresh: () -> Unit = {
            if (dialog.isShowing && !isDismissing) {
                com.nothing.essentialremapper.model.AppExecutors.io.execute {
                    val hasRoot = PrivilegeManager.hasRoot()
                    val shizukuOk = PrivilegeManager.hasShizukuPermission()
                    activity.runOnUiThread {
                        if (dialog.isShowing && !isDismissing) {
                            renderItems(hasRoot, shizukuOk)
                        }
                    }
                }
            }
        }

        // Initial synchronous render before async privilege check finishes
        renderItems(hasRoot = false, shizukuOk = PrivilegeManager.hasShizukuPermission())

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
                    val delta = ev.rawY - dragStartY
                    val raw = startTranslationY + delta
                    val nextY = raw.coerceAtLeast(0f)
                    sheet.translationY = nextY
                    val h = sheet.height.coerceAtLeast(1).toFloat()
                    scrim.alpha = (1f - (nextY.coerceAtLeast(0f) / h)).coerceIn(0f, 1f)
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
            refresh()
        }

        return refresh
    }
}
