package com.nothing.essentialremapper.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.AppThemeMode
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.ThemeAccent

/**
 * Dynamic theme tokens (System, Nothing Dark, Nothing Light, Material You),
 * JetBrains Mono font loader, and native preference-style view builders.
 */
object NothingTheme {
    const val BG = "#000000"
    const val SURFACE = "#141416"
    const val SURFACE_ALT = "#1C1C1F"
    const val DIVIDER = "#222226"
    const val TEXT_PRIMARY = "#F5F5F7"
    const val TEXT_SECONDARY = "#8E8E93"
    const val ACCENT_RED = "#D71921"
    const val ACCENT_GREEN = "#30D158"
    const val ACCENT_AMBER = "#FFD60A"

    var bgInt: Int = Color.parseColor(BG)
        private set
    var surfaceInt: Int = Color.parseColor(SURFACE)
        private set
    var surfaceAltInt: Int = Color.parseColor(SURFACE_ALT)
        private set
    var dividerInt: Int = Color.parseColor(DIVIDER)
        private set
    var borderInt: Int = Color.parseColor("#2C2C32")
        private set
    var textPrimaryInt: Int = Color.parseColor(TEXT_PRIMARY)
        private set
    var textSecondaryInt: Int = Color.parseColor(TEXT_SECONDARY)
        private set
    var accentInt: Int = Color.parseColor(ACCENT_RED)
        private set
    var selectedCardInt: Int = Color.parseColor("#231618")
        private set
    var isLightTheme: Boolean = false
        private set

    private var fontsLoaded = false
    var ndot: Typeface = Typeface.MONOSPACE
        private set
    var ntypeHeadline: Typeface = Typeface.MONOSPACE
        private set
    var ntypeRegular: Typeface = Typeface.MONOSPACE
        private set
    var interMedium: Typeface = Typeface.MONOSPACE
        private set

    fun initFonts(context: Context? = null) {
        if (context != null) applyTheme(context)
        if (fontsLoaded || context == null) return
        fontsLoaded = true
        val am = context.assets
        val sgBold = try { Typeface.createFromAsset(am, "fonts/SpaceGrotesk-Bold.ttf") } catch (_: Throwable) { null }
        val sgMedium = try { Typeface.createFromAsset(am, "fonts/SpaceGrotesk-Medium.ttf") } catch (_: Throwable) { null }
        val interReg = try { Typeface.createFromAsset(am, "fonts/Inter-Regular.ttf") } catch (_: Throwable) { null }

        ndot = sgBold ?: sgMedium ?: Typeface.SANS_SERIF
        ntypeHeadline = sgBold ?: sgMedium ?: Typeface.SANS_SERIF
        ntypeRegular = interReg ?: Typeface.SANS_SERIF
        interMedium = sgMedium ?: interReg ?: Typeface.SANS_SERIF
    }

    private val activityThemeSig = java.util.WeakHashMap<Activity, String>()
    private var lastAmoledCheckMs = 0L
    private var lastAmoledResult = false

    fun applyTheme(context: Context, forceAmoledRefresh: Boolean = false) {
        if (forceAmoledRefresh) forceNextAmoledRefresh = true
        val cfg = ConfigStore(context)
        val mode = cfg.themeMode
        val accent = cfg.themeAccent
        val sysNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        when (mode) {
            AppThemeMode.DARK -> setNothingDark(context, accent)
            AppThemeMode.LIGHT -> setNothingLight(accent)
            AppThemeMode.SYSTEM -> if (sysNight) setNothingDark(context, accent) else setNothingLight(accent)
            AppThemeMode.MATERIAL -> setMaterialYou(context, sysNight)
        }

        if (context is Activity) {
            activityThemeSig.putIfAbsent(context, "$bgInt:$surfaceInt:$accentInt:$isLightTheme")
            applySystemBars(context)
        }
    }

    fun applySystemBars(activity: Activity) {
        val window = activity.window ?: return
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bgInt))
        applyEdgeToEdgeBars(window)
    }

    fun applySheetDialogWindow(window: android.view.Window?) {
        if (window == null) return
        window.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )
        window.setWindowAnimations(0)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        applyEdgeToEdgeBars(window)
    }

    private fun applyEdgeToEdgeBars(window: android.view.Window) {
        window.setDecorFitsSystemWindows(false)
        @Suppress("DEPRECATION")
        window.clearFlags(
            android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
        )
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            window.navigationBarDividerColor = Color.TRANSPARENT
        }
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false

        val applyAppearance = {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val appearance = if (isLightTheme) mask else 0
            window.decorView.windowInsetsController?.setSystemBarsAppearance(appearance, mask)
            if (android.os.Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                val vis = window.decorView.systemUiVisibility
                @Suppress("DEPRECATION")
                val lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = if (isLightTheme) (vis or lightFlags) else (vis and lightFlags.inv())
            }
        }
        applyAppearance()
        window.decorView.post {
            if (window.decorView.isAttachedToWindow) {
                applyAppearance()
            }
        }
    }

    fun syncThemeOnResume(activity: Activity): Boolean {
        val prevSig = activityThemeSig[activity]
        applyTheme(activity, forceAmoledRefresh = true)
        val curSig = "$bgInt:$surfaceInt:$accentInt:$isLightTheme"
        if (prevSig != null && prevSig != curSig) {
            activityThemeSig[activity] = curSig
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
            activity.recreate()
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
            return true
        }
        activityThemeSig[activity] = curSig
        return false
    }

    private fun blendColors(base: Int, overlay: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(base) * inv + Color.red(overlay) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(base) * inv + Color.green(overlay) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(base) * inv + Color.blue(overlay) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private var forceNextAmoledRefresh = false

    private fun isSystemAmoledDark(context: Context): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (!forceNextAmoledRefresh && lastAmoledCheckMs != 0L && now - lastAmoledCheckMs < 1500L) {
            return lastAmoledResult
        }
        forceNextAmoledRefresh = false
        val detected = querySystemAmoledDark(context)
        lastAmoledCheckMs = now
        lastAmoledResult = detected
        return detected
    }

    private fun querySystemAmoledDark(context: Context): Boolean {
        val cr = context.contentResolver
        val keys = arrayOf(
            "nt_extra_dark",
            "nt_extra_dark_mode",
            "extra_dark_mode",
            "extra_dark",
            "amoled_mode",
            "dark_mode_amoled",
            "pure_black"
        )
        for (k in keys) {
            try {
                if (android.provider.Settings.Secure.getInt(cr, k, 0) == 1) return true
            } catch (_: Throwable) {}
            try {
                if (android.provider.Settings.System.getInt(cr, k, 0) == 1) return true
            } catch (_: Throwable) {}
            try {
                if (android.provider.Settings.Global.getInt(cr, k, 0) == 1) return true
            } catch (_: Throwable) {}
        }
        // Check Nothing OS / Android Settings RRO extradark overlay effect on surface/background color
        try {
            val res = context.packageManager.getResourcesForApplication("com.android.settings")
            val nightCfg = Configuration(res.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            }
            val nightCtx = context.createPackageContext("com.android.settings", 0)
                .createConfigurationContext(nightCfg)
            val nightRes = nightCtx.resources
            val candidates = arrayOf(
                "nt_window_background_color",
                "nt_spa_background_color",
                "settingslib_color_surface_dark",
                "settingslib_material_color_background_dark",
                "nt_bg_color",
                "background_dark"
            )
            for (name in candidates) {
                val id = nightRes.getIdentifier(name, "color", "com.android.settings")
                if (id != 0) {
                    val c = nightRes.getColor(id, null)
                    if (Color.alpha(c) == 255 && Color.red(c) <= 4 && Color.green(c) <= 4 && Color.blue(c) <= 4) {
                        return true
                    }
                }
            }
        } catch (_: Throwable) {}
        return false
    }

    private fun setNothingDark(context: Context, accent: ThemeAccent) {
        isLightTheme = false
        val amoled = isSystemAmoledDark(context)
        if (amoled) {
            bgInt = Color.parseColor("#000000")
            surfaceInt = Color.parseColor("#111113")
            surfaceAltInt = Color.parseColor("#19191D")
            dividerInt = Color.parseColor("#1F1F24")
            borderInt = Color.parseColor("#29292F")
        } else {
            bgInt = Color.parseColor("#121214")
            surfaceInt = Color.parseColor("#1C1C20")
            surfaceAltInt = Color.parseColor("#242429")
            dividerInt = Color.parseColor("#2A2A30")
            borderInt = Color.parseColor("#34343B")
        }
        textPrimaryInt = Color.parseColor("#F5F5F7")
        textSecondaryInt = Color.parseColor("#8E8E93")
        accentInt = Color.parseColor(accent.darkHex)
        selectedCardInt = blendColors(surfaceInt, accentInt, 0.14f)
    }

    private fun setNothingLight(accent: ThemeAccent) {
        isLightTheme = true
        bgInt = Color.parseColor("#F2F2F6")
        surfaceInt = Color.parseColor("#FFFFFF")
        surfaceAltInt = Color.parseColor("#E9E9EE")
        dividerInt = Color.parseColor("#E2E2E8")
        borderInt = Color.parseColor("#D1D1D8")
        textPrimaryInt = Color.parseColor("#111113")
        textSecondaryInt = Color.parseColor("#6E6E75")
        accentInt = Color.parseColor(accent.lightHex)
        selectedCardInt = blendColors(surfaceInt, accentInt, 0.10f)
    }

    private fun setMaterialYou(context: Context, isNight: Boolean) {
        isLightTheme = !isNight
        if (isNight) {
            val amoled = isSystemAmoledDark(context)
            textPrimaryInt = context.getColor(android.R.color.system_neutral1_50)
            textSecondaryInt = context.getColor(android.R.color.system_neutral2_200)
            accentInt = context.getColor(android.R.color.system_accent1_200)
            if (amoled) {
                bgInt = Color.parseColor("#000000")
                surfaceInt = blendColors(Color.BLACK, context.getColor(android.R.color.system_neutral1_900), 0.55f)
                surfaceAltInt = blendColors(Color.BLACK, context.getColor(android.R.color.system_neutral2_800), 0.50f)
                dividerInt = blendColors(Color.BLACK, context.getColor(android.R.color.system_neutral2_800), 0.65f)
                borderInt = blendColors(Color.BLACK, context.getColor(android.R.color.system_neutral2_700), 0.65f)
                selectedCardInt = blendColors(surfaceInt, accentInt, 0.16f)
            } else {
                bgInt = context.getColor(android.R.color.system_neutral1_900)
                surfaceInt = context.getColor(android.R.color.system_neutral1_800)
                surfaceAltInt = context.getColor(android.R.color.system_neutral2_800)
                dividerInt = context.getColor(android.R.color.system_neutral2_700)
                borderInt = context.getColor(android.R.color.system_neutral2_600)
                selectedCardInt = context.getColor(android.R.color.system_accent1_800)
            }
        } else {
            bgInt = context.getColor(android.R.color.system_neutral1_50)
            surfaceInt = context.getColor(android.R.color.system_neutral1_0)
            surfaceAltInt = context.getColor(android.R.color.system_neutral2_100)
            dividerInt = context.getColor(android.R.color.system_neutral2_200)
            borderInt = context.getColor(android.R.color.system_neutral2_300)
            textPrimaryInt = context.getColor(android.R.color.system_neutral1_900)
            textSecondaryInt = context.getColor(android.R.color.system_neutral2_600)
            accentInt = context.getColor(android.R.color.system_accent1_600)
            selectedCardInt = context.getColor(android.R.color.system_accent1_100)
        }
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun sectionHeader(context: Context, title: String): TextView {
        return TextView(context).apply {
            text = title.uppercase()
            setTextColor(textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = ndot
            letterSpacing = 0.08f
            setPadding(dp(context, 16), dp(context, 18), dp(context, 16), dp(context, 8))
        }
    }

    fun settingsGroupCard(context: Context): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, 24).toFloat()
                setColor(surfaceInt)
            }
            clipToOutline = true
        }
    }

    fun divider(context: Context): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                1
            ).apply {
                marginStart = dp(context, 20)
                marginEnd = dp(context, 20)
            }
            setBackgroundColor(dividerInt)
        }
    }

    fun rippleBg(context: Context, baseColorInt: Int = surfaceInt, radiusDp: Int = 0): RippleDrawable {
        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            if (radiusDp > 0) cornerRadius = dp(context, radiusDp).toFloat()
            setColor(baseColorInt)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            if (radiusDp > 0) cornerRadius = dp(context, radiusDp).toFloat()
            setColor(Color.WHITE)
        }
        val rippleColor = if (isLightTheme) "#18000000" else "#26FFFFFF"
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor(rippleColor)), content, mask)
    }

    fun rippleBg(context: Context, baseColor: String, radiusDp: Int = 0): RippleDrawable =
        rippleBg(context, Color.parseColor(baseColor), radiusDp)

    data class PreferenceRowRefs(
        val container: LinearLayout,
        val titleView: TextView,
        val summaryView: TextView,
        val badgeView: TextView
    )

    fun preferenceRow(
        context: Context,
        title: String,
        summary: String = "",
        showChevron: Boolean = true,
        onClick: (() -> Unit)? = null
    ): PreferenceRowRefs {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 20), dp(context, 16), dp(context, 20), dp(context, 16))
            if (onClick != null) {
                background = rippleBg(context, surfaceInt)
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(context).apply {
            text = title
            setTextColor(textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = ntypeRegular
        }
        val summaryView = TextView(context).apply {
            text = summary
            setTextColor(textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = ntypeRegular
            setPadding(0, dp(context, 3), 0, 0)
            visibility = if (summary.isEmpty()) View.GONE else View.VISIBLE
        }
        textCol.addView(titleView)
        textCol.addView(summaryView)
        row.addView(textCol)

        val badgeView = TextView(context).apply {
            text = if (showChevron) "›" else ""
            setTextColor(textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = ntypeRegular
            setPadding(dp(context, 12), 0, 0, 0)
            visibility = if (showChevron) View.VISIBLE else View.GONE
        }
        row.addView(badgeView)

        return PreferenceRowRefs(row, titleView, summaryView, badgeView)
    }

    fun switchPreferenceRow(
        context: Context,
        title: String,
        summary: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 20), dp(context, 14), dp(context, 20), dp(context, 14))
            background = rippleBg(context, surfaceInt)
            isClickable = true
            isFocusable = true
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 12)
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            setTextColor(textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = ntypeRegular
        })
        textCol.addView(TextView(context).apply {
            text = summary
            setTextColor(textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = ntypeRegular
            setPadding(0, dp(context, 3), 0, 0)
        })
        row.addView(textCol)

        val sw = nothingSwitch(context, checked)
        sw.setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        row.setOnClickListener { sw.toggle() }
        row.addView(sw)

        return row
    }

    fun nothingSwitch(context: Context, checked: Boolean): Switch {
        val trackW = dp(context, 52)
        val trackH = dp(context, 28)
        val thumbSize = dp(context, 20)
        val inset = dp(context, 4)

        val trackOn = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = (trackH / 2f)
            setSize(trackW, trackH)
            setColor(accentInt)
        }
        val trackOff = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = (trackH / 2f)
            setSize(trackW, trackH)
            setColor(surfaceAltInt)
            setStroke(dp(context, 1), borderInt)
        }
        val track = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), trackOn)
            addState(intArrayOf(), trackOff)
        }

        val thumbOnShape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setColor(if (isLightTheme && ConfigStore(context).themeMode == AppThemeMode.MATERIAL) Color.WHITE else Color.WHITE)
        }
        val thumbOffShape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setColor(textSecondaryInt)
        }
        val thumbOn = LayerDrawable(arrayOf(thumbOnShape)).apply {
            setLayerInset(0, inset, inset, inset, inset)
        }
        val thumbOff = LayerDrawable(arrayOf(thumbOffShape)).apply {
            setLayerInset(0, inset, inset, inset, inset)
        }
        val thumb = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), thumbOn)
            addState(intArrayOf(), thumbOff)
        }

        return Switch(context).apply {
            isChecked = checked
            text = ""
            showText = false
            switchMinWidth = trackW
            thumbTextPadding = 0
            trackDrawable = track
            thumbDrawable = thumb
        }
    }

    fun styleSeekBar(seekBar: SeekBar) {
        val accent = ColorStateList.valueOf(accentInt)
        seekBar.progressTintList = accent
        seekBar.thumbTintList = ColorStateList.valueOf(textPrimaryInt)
        seekBar.progressBackgroundTintList = ColorStateList.valueOf(dividerInt)
    }

    @Suppress("DEPRECATION")
    fun openWithSlide(activity: Activity, intent: Intent) {
        activity.startActivity(intent)
        activity.overridePendingTransition(
            com.nothing.essentialremapper.R.anim.slide_in_right,
            com.nothing.essentialremapper.R.anim.slide_out_left
        )
    }

    @Suppress("DEPRECATION")
    fun registerBackHandler(activity: Activity) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) {
                finishWithSlide(activity)
            }
        }
    }

    fun finishWithSlide(activity: Activity) {
        activity.finish()
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(
            com.nothing.essentialremapper.R.anim.slide_in_left,
            com.nothing.essentialremapper.R.anim.slide_out_right
        )
    }

    fun animateEntrance(container: LinearLayout) {
        val offset = dp(container.context, 14).toFloat()
        val interp = PathInterpolator(0.2f, 0f, 0f, 1f)
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            child.alpha = 0f
            child.translationY = offset
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .withLayer()
                .setStartDelay((i.coerceAtMost(7) * 24L))
                .setDuration(220L)
                .setInterpolator(interp)
                .start()
        }
    }

    fun showNumberInputDialog(
        activity: Activity,
        title: String,
        minVal: Int,
        maxVal: Int,
        unit: String,
        currentVal: Int,
        onApply: (Int) -> Unit
    ) {
        initFonts(activity)
        val dp = { v: Int -> dp(activity, v) }
        val dlg = android.app.Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)

        val backdrop = android.widget.FrameLayout(activity)
        val scrim = View(activity).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        backdrop.addView(scrim)

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(bgInt)
                setStroke(dp(1), dividerInt)
            }
            isClickable = true
            isFocusable = true
            layoutParams = android.widget.FrameLayout.LayoutParams(
                dp(320).coerceAtMost(activity.resources.displayMetrics.widthPixels - dp(40)),
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            scrim.animate()
                .alpha(0f)
                .setDuration(160L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .start()
            card.animate()
                .alpha(0f)
                .scaleX(0.90f)
                .scaleY(0.90f)
                .translationY(dp(14).toFloat())
                .withLayer()
                .setDuration(160L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction { dlg.dismiss() }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dlg.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        card.addView(TextView(activity).apply {
            text = title
            setTextColor(textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = ntypeHeadline
        })
        card.addView(TextView(activity).apply {
            text = "$minVal – $maxVal $unit"
            setTextColor(textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ndot
            letterSpacing = 0.06f
            setPadding(0, dp(4), 0, dp(14))
        })

        val input = android.widget.EditText(activity).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(currentVal.toString())
            setSelection(0, text.length)
            hint = "$minVal–$maxVal"
            setTextColor(textPrimaryInt)
            setHintTextColor(textSecondaryInt)
            highlightColor = Color.argb(
                95,
                Color.red(accentInt),
                Color.green(accentInt),
                Color.blue(accentInt)
            )
            textCursorDrawable?.let { setTextCursorDrawable(it.mutate().apply { setTint(accentInt) }) }
            textSelectHandle?.let { setTextSelectHandle(it.mutate().apply { setTint(accentInt) }) }
            textSelectHandleLeft?.let { setTextSelectHandleLeft(it.mutate().apply { setTint(accentInt) }) }
            textSelectHandleRight?.let { setTextSelectHandleRight(it.mutate().apply { setTint(accentInt) }) }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = ndot
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(surfaceInt)
                setStroke(dp(1), accentInt)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        card.addView(input)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        fun actionBtn(label: String, textColor: Int, bgColor: Int, marginEndDp: Int = 0, onClick: () -> Unit): LinearLayout {
            return LinearLayout(activity).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rippleBg(activity, bgColor, 16)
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
                    typeface = ndot
                    letterSpacing = 0.06f
                })
            }
        }

        btnRow.addView(actionBtn(AppStrings.str("cancel"), textSecondaryInt, surfaceInt, marginEndDp = 8) {
            dismissAnimated()
        })
        btnRow.addView(actionBtn(AppStrings.str("ok"), accentInt, selectedCardInt) {
            val parsed = input.text?.toString()?.trim()?.toIntOrNull()
            if (parsed != null) {
                onApply(parsed.coerceIn(minVal, maxVal))
            }
            dismissAnimated()
        })
        card.addView(btnRow)

        backdrop.addView(card)
        card.alpha = 0f
        card.scaleX = 0.88f
        card.scaleY = 0.88f
        card.translationY = dp(20).toFloat()

        dlg.setContentView(backdrop)
        dlg.window?.apply {
            setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            setWindowAnimations(0)
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            setDecorFitsSystemWindows(false)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            navigationBarDividerColor = Color.TRANSPARENT
            isNavigationBarContrastEnforced = false
            isStatusBarContrastEnforced = false
            decorView.windowInsetsController?.setSystemBarsAppearance(
                if (isLightTheme) {
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                } else {
                    0
                },
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        dlg.show()
        scrim.animate()
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
            .start()
        card.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .withLayer()
            .setDuration(240L)
            .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
            .start()
        input.requestFocus()
    }

    /**
     * Animated segmented pill selector supporting both single-row and 2D grid (e.g. 2x2 corners)
     * with a sliding background pill and smooth text color cross-fade.
     */
    fun segmentedControl(
        context: Context,
        title: String,
        rows: List<List<Pair<String, String>>>,
        selectedId: String,
        textSizeSp: Float = 12.5f,
        onSelect: (String) -> Unit
    ): LinearLayout {
        initFonts(context)
        val dp = { v: Int -> dp(context, v) }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        container.addView(TextView(context).apply {
            text = title
            setTextColor(textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = ntypeRegular
            setPadding(0, 0, 0, dp(10))
        })

        val track = android.widget.FrameLayout(context).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(bgInt)
            }
        }

        val indicator = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(textPrimaryInt)
            }
            visibility = View.INVISIBLE
        }
        track.addView(indicator, android.widget.FrameLayout.LayoutParams(0, 0))

        val rowsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        var currentId = selectedId
        val btnMap = linkedMapOf<String, TextView>()
        var activeAnim: ValueAnimator? = null
        val argbEval = ArgbEvaluator()

        fun placeIndicatorImmediate(target: TextView) {
            val w = target.width
            val h = target.height
            if (w <= 0 || h <= 0) return
            val parentRow = target.parent as? View ?: return
            val tx = target.left.toFloat()
            val ty = parentRow.top.toFloat() + target.top.toFloat()
            val lp = indicator.layoutParams as android.widget.FrameLayout.LayoutParams
            if (lp.width != w || lp.height != h) {
                lp.width = w
                lp.height = h
                indicator.layoutParams = lp
            }
            indicator.translationX = tx
            indicator.translationY = ty
            indicator.visibility = View.VISIBLE
        }

        fun animateTo(newId: String) {
            val newBtn = btnMap[newId] ?: return
            val oldId = currentId
            val oldBtn = btnMap[oldId]
            currentId = newId

            if (oldId == newId || oldBtn == null || newBtn.width <= 0 || indicator.visibility != View.VISIBLE) {
                btnMap.forEach { (id, tv) ->
                    tv.setTextColor(if (id == currentId) bgInt else textSecondaryInt)
                }
                newBtn.post { placeIndicatorImmediate(newBtn) }
                return
            }

            activeAnim?.cancel()
            val startX = indicator.translationX
            val startY = indicator.translationY
            val startW = indicator.width.toFloat().coerceAtLeast(1f)
            val startH = indicator.height.toFloat().coerceAtLeast(1f)

            val parentRow = newBtn.parent as? View ?: return
            val endX = newBtn.left.toFloat()
            val endY = parentRow.top.toFloat() + newBtn.top.toFloat()
            val endW = newBtn.width.toFloat().coerceAtLeast(1f)
            val endH = newBtn.height.toFloat().coerceAtLeast(1f)

            val anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 230L
                interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
                addUpdateListener { va ->
                    val f = va.animatedFraction
                    indicator.translationX = startX + (endX - startX) * f
                    indicator.translationY = startY + (endY - startY) * f
                    val curW = (startW + (endW - startW) * f).toInt()
                    val curH = (startH + (endH - startH) * f).toInt()
                    val lp = indicator.layoutParams as android.widget.FrameLayout.LayoutParams
                    if (lp.width != curW || lp.height != curH) {
                        lp.width = curW
                        lp.height = curH
                        indicator.layoutParams = lp
                    }
                    oldBtn.setTextColor(argbEval.evaluate(f, bgInt, textSecondaryInt) as Int)
                    newBtn.setTextColor(argbEval.evaluate(f, textSecondaryInt, bgInt) as Int)
                }
            }
            activeAnim = anim
            anim.start()
        }

        rows.forEachIndexed { rIdx, rowItems ->
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rIdx < rows.lastIndex) setPadding(0, 0, 0, dp(4))
            }
            rowItems.forEach { (id, label) ->
                val tv = TextView(context).apply {
                    text = label
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(9), dp(6), dp(9))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                    typeface = ntypeHeadline
                    setTextColor(if (id == currentId) bgInt else textSecondaryInt)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        if (currentId != id) {
                            animateTo(id)
                            onSelect(id)
                        }
                    }
                }
                btnMap[id] = tv
                rowLayout.addView(tv)
            }
            rowsCol.addView(rowLayout)
        }

        track.addView(
            rowsCol,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        track.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (activeAnim?.isRunning != true) {
                btnMap[currentId]?.let { placeIndicatorImmediate(it) }
            }
        }

        container.addView(track)
        return container
    }
}
