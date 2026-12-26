package com.nothing.essentialremapper.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.nothing.essentialremapper.R
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.HudStyle
import java.lang.reflect.Method

/**
 * Lightweight Nothing-styled pill HUD overlay shown briefly on gesture trigger.
 * Supports optional live dynamic SurfaceFlinger frosted glass blur (modeled after NothingBlurShortcuts/NothingBlurIcons).
 */
class HudOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var currentRoot: View? = null
    private var currentPill: View? = null
    private var currentEdgeGlow: View? = null
    private var currentEdgeBar: View? = null
    private var currentEdgeIcon: ImageView? = null
    private var currentPillTitle: TextView? = null
    private var currentEdgeParams: WindowManager.LayoutParams? = null
    private var currentUseBlur = false
    private var currentStyle: HudStyle = HudStyle.PILL
    private var currentEdgeRight: Boolean = true
    private val hideRunnable = Runnable { dismiss() }

    fun showOrUpdateEdgePreview(iconRes: Int, forceBlur: Boolean = false) {
        if (!Settings.canDrawOverlays(context)) return
        handler.post {
            NothingTheme.initFonts(context)
            val cfg = ConfigStore(context)
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val card = currentPill as? FrameLayout
            val root = currentRoot as? FrameLayout
            val params = currentEdgeParams
            if (currentStyle == HudStyle.EDGE_CARD && root != null && root.isAttachedToWindow && card != null && params != null) {
                handler.removeCallbacks(hideRunnable)
                root.animate().cancel()
                card.animate().cancel()
                root.alpha = 1f
                card.translationX = 0f
                card.scaleX = 1f
                card.scaleY = 1f
                applyEdgeCardProps(
                    cfg = cfg,
                    card = card,
                    glowView = currentEdgeGlow,
                    edgeBar = currentEdgeBar,
                    iconView = currentEdgeIcon,
                    params = params,
                    isDark = isDark,
                    forceBlur = forceBlur
                )
                try {
                    windowManager.updateViewLayout(root, params)
                } catch (_: Throwable) {
                }
                handler.postDelayed(hideRunnable, maxOf(cfg.edgeDurationMs, 1600L))
            } else {
                dismissImmediate()
                currentStyle = HudStyle.EDGE_CARD
                showEdgeCard(cfg, iconRes, null, isDark, minHoldMs = 1600L, forceBlur = forceBlur)
            }
        }
    }

    fun showOrUpdatePillPreview(title: String, iconRes: Int, forceBlur: Boolean = false) {
        if (!Settings.canDrawOverlays(context)) return
        handler.post {
            NothingTheme.initFonts(context)
            val cfg = ConfigStore(context)
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val pill = currentPill as? LinearLayout
            val root = currentRoot as? FrameLayout
            val params = currentEdgeParams
            if (currentStyle == HudStyle.PILL && root != null && root.isAttachedToWindow && pill != null && params != null) {
                handler.removeCallbacks(hideRunnable)
                pill.animate().cancel()
                pill.alpha = 1f
                pill.translationY = 0f
                applyPillProps(cfg, pill, currentEdgeIcon, currentPillTitle, params, isDark, forceBlur = forceBlur)
                try {
                    windowManager.updateViewLayout(root, params)
                } catch (_: Throwable) {
                }
                handler.postDelayed(hideRunnable, maxOf(cfg.hudDurationMs, 1600L))
            } else {
                dismissImmediate()
                currentStyle = HudStyle.PILL
                showPillInternal(cfg, title, iconRes, null, isDark, minHoldMs = 1600L, forceBlur = forceBlur)
            }
        }
    }

    fun showOrUpdateGlassPreview(title: String, iconRes: Int) {
        if (!Settings.canDrawOverlays(context)) return
        val cfg = ConfigStore(context)
        when (cfg.hudStyle) {
            HudStyle.EDGE_CARD -> showOrUpdateEdgePreview(iconRes, forceBlur = true)
            HudStyle.CORNER_CHIP -> handler.post {
                NothingTheme.initFonts(context)
                val c = ConfigStore(context)
                val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val chip = currentPill as? FrameLayout
                val root = currentRoot as? FrameLayout
                if (currentStyle == HudStyle.CORNER_CHIP && root != null && root.isAttachedToWindow && chip != null) {
                    handler.removeCallbacks(hideRunnable)
                    root.animate().cancel()
                    chip.animate().cancel()
                    root.alpha = 1f
                    chip.scaleX = 1f
                    chip.scaleY = 1f
                    val density = context.resources.displayMetrics.density
                    val blurPx = Math.round(GlassStyleHelper.pctToDp(c.glassBlurPct) * density)
                    val existing = chip.background as? FrostedPillDrawable
                    if (existing != null) {
                        existing.updateGlassStyle(blurPx, c.glassTintMode, c.glassOpacityPct, c.glassBorderEnabled)
                        chip.invalidate()
                    }
                    handler.postDelayed(hideRunnable, maxOf(c.cornerChipDurationMs, 1600L))
                } else {
                    dismissImmediate()
                    currentStyle = HudStyle.CORNER_CHIP
                    showCornerChip(c, iconRes, null, isDark, minHoldMs = 1600L, forceBlur = true)
                }
            }
            else -> showOrUpdatePillPreview(title, iconRes, forceBlur = true)
        }
    }

    fun dismissPreview() {
        handler.post { dismiss() }
    }

    fun show(title: String, iconRes: Int = 0, iconDrawable: Drawable? = null) {
        if (!Settings.canDrawOverlays(context)) return
        GlassStyleHelper.autoRefreshIfSyncedAsync(context)
        handler.post {
            dismissImmediate()

            NothingTheme.initFonts(context)
            val cfg = ConfigStore(context)
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            currentStyle = cfg.hudStyle
            when (cfg.hudStyle) {
                HudStyle.EDGE_CARD -> {
                    showEdgeCard(cfg, iconRes, iconDrawable, isDark)
                    return@post
                }
                HudStyle.KEY_PULSE -> {
                    showKeyPulse(cfg, isDark)
                    return@post
                }
                HudStyle.CORNER_CHIP -> {
                    showCornerChip(cfg, iconRes, iconDrawable, isDark)
                    return@post
                }
                HudStyle.EDGE_GLOW -> {
                    showEdgeGlow(cfg, isDark)
                    return@post
                }
                HudStyle.PILL -> showPillInternal(cfg, title, iconRes, iconDrawable, isDark)
            }
        }
    }

    private fun applyPillProps(
        cfg: ConfigStore,
        pill: LinearLayout,
        iconView: ImageView?,
        titleView: TextView?,
        params: WindowManager.LayoutParams,
        isDark: Boolean,
        forceBlur: Boolean = false
    ) {
        val density = context.resources.displayMetrics.density
        val cornerPx = cfg.pillCornerDp * density
        val blurPx = Math.round(GlassStyleHelper.pctToDp(cfg.glassBlurPct) * density)
        val useBlur = forceBlur || (cfg.hudBlurEnabled && cfg.pillCardStyle == "filled")
        currentUseBlur = useBlur
        val accentColor = resolveAccentColor(cfg.pillAccentMode, isDark)

        pill.minimumWidth = (cfg.pillWidthDp * density).toInt()
        pill.minimumHeight = (cfg.pillHeightDp * density).toInt()

        if (useBlur) {
            val existing = pill.background as? FrostedPillDrawable
            if (existing != null) {
                existing.updateCornerRadius(cornerPx)
                existing.updateGlassStyle(blurPx, cfg.glassTintMode, cfg.glassOpacityPct, cfg.glassBorderEnabled)
                pill.invalidate()
            } else {
                pill.background = FrostedPillDrawable(
                    context = context,
                    isDark = isDark,
                    density = density,
                    cornerRadius = cornerPx,
                    tintMode = cfg.glassTintMode,
                    opacityPct = cfg.glassOpacityPct,
                    borderEnabled = cfg.glassBorderEnabled
                )
                attachDynamicBlur(pill, params, blurPx, cornerPx)
            }
        } else {
            pill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerPx
                when (cfg.pillCardStyle) {
                    "stroke" -> {
                        setColor(if (isDark) 0x33161618 else 0x44FFFFFF)
                        setStroke((1.8f * density).toInt().coerceAtLeast(2), accentColor)
                    }
                    "transparent" -> setColor(Color.TRANSPARENT)
                    else -> {
                        if (isDark) {
                            setColor(Color.parseColor("#EE1C1B1B"))
                            setStroke((1 * density).toInt(), Color.parseColor("#2EFFFFFF"))
                        } else {
                            setColor(Color.parseColor("#F2F3F4F1"))
                            setStroke((1 * density).toInt(), Color.parseColor("#1F000000"))
                        }
                    }
                }
            }
        }

        val fgColor = when {
            cfg.pillCardStyle == "stroke" -> accentColor
            isDark -> Color.parseColor("#F5F5F7")
            else -> Color.parseColor("#141416")
        }
        iconView?.let {
            if (it.tag == "res_icon") it.setColorFilter(accentColor)
        }
        titleView?.setTextColor(fgColor)

        val topM = (cfg.pillPosYDp * density).toInt()
        (pill.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            lp.topMargin = topM
            pill.layoutParams = lp
        }
        params.height = topM + (cfg.pillHeightDp * density).toInt() + (48 * density).toInt()
    }

    private fun showPillInternal(
        cfg: ConfigStore,
        title: String,
        iconRes: Int,
        iconDrawable: Drawable?,
        isDark: Boolean,
        minHoldMs: Long = 0L,
        forceBlur: Boolean = false
    ) {
        val density = context.resources.displayMetrics.density
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(
                (14 * density).toInt(),
                (8 * density).toInt(),
                (18 * density).toInt(),
                (8 * density).toInt()
            )
        }

        val iconView = ImageView(context).apply {
            val size = (20 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = (10 * density).toInt()
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            if (iconDrawable != null) {
                setImageDrawable(iconDrawable)
            } else {
                tag = "res_icon"
                setImageResource(if (iconRes != 0) iconRes else R.drawable.ic_act_search)
            }
        }
        pill.addView(iconView)

        val titleView = TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = NothingTheme.ntypeHeadline
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        pill.addView(titleView)

        val container = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        container.addView(pill, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            0,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 0
            alpha = 1f
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        applyPillProps(cfg, pill, iconView, titleView, params, isDark, forceBlur = forceBlur)

        pill.alpha = 1f
        pill.translationY = -((cfg.pillPosYDp + cfg.pillHeightDp + 16) * density)
        try {
            windowManager.addView(container, params)
            currentRoot = container
            currentPill = pill
            currentEdgeIcon = iconView
            currentPillTitle = titleView
            currentEdgeParams = params
            val anim = pill.animate()
                .translationY(0f)
                .setDuration(280L)
                .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
            if (!currentUseBlur) anim.withLayer()
            anim.start()
            handler.postDelayed(hideRunnable, maxOf(cfg.hudDurationMs, minHoldMs))
        } catch (_: Throwable) {
            currentRoot = null
            currentPill = null
            currentEdgeIcon = null
            currentPillTitle = null
            currentEdgeParams = null
        }
    }

    private fun attachDynamicBlur(
        pill: View,
        params: WindowManager.LayoutParams,
        blurRadiusPx: Int,
        cornerRadiusPx: Float
    ) {
        ensureBlurReflection()
        val frostedBg = pill.background as? FrostedPillDrawable ?: return

        fun tryBindBlurDrawable(): Boolean {
            val createMethod = sCreateBackgroundBlurDrawableMethod ?: return false
            val getVri = sGetViewRootImplMethod ?: return false
            val vri = try {
                getVri.invoke(pill) ?: pill.rootView?.let { getVri.invoke(it) }
            } catch (_: Throwable) {
                null
            } ?: return false

            return try {
                val bd = createMethod.invoke(vri) as? Drawable ?: return false
                val w = pill.width
                val h = pill.height
                val effCorner = if (w > 0 && h > 0) {
                    minOf(cornerRadiusPx, minOf(w, h) / 2f)
                } else {
                    cornerRadiusPx
                }
                sSetBlurRadiusMethod?.invoke(bd, blurRadiusPx)
                sSetCornerRadiusSingleMethod?.invoke(bd, effCorner)
                frostedBg.setBlurDrawable(bd, effCorner, blurRadiusPx)
                Log.i(TAG, "Bound BackgroundBlurDrawable: w=${pill.width} h=${pill.height} r=$blurRadiusPx c=$effCorner")

                // Sync live blur alpha on every frame during entrance/exit animations
                val vto = pill.viewTreeObserver
                if (vto != null && vto.isAlive) {
                    vto.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                        override fun onPreDraw(): Boolean {
                            if (!pill.isAttachedToWindow) return true
                            val a255 = (pill.alpha * 255f).toInt().coerceIn(0, 255)
                            frostedBg.setSyncAlpha(a255)
                            return true
                        }
                    })
                }
                pill.invalidate()
                true
            } catch (t: Throwable) {
                Log.w(TAG, "BackgroundBlurDrawable unavailable: ${t.message}", t)
                false
            }
        }

        if (pill.isAttachedToWindow) {
            if (!tryBindBlurDrawable()) {
                pill.post { tryBindBlurDrawable() }
            }
        } else {
            pill.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (!tryBindBlurDrawable()) {
                        pill.post { tryBindBlurDrawable() }
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {}
            })
        }
    }

    private fun applyEdgeCardProps(
        cfg: ConfigStore,
        card: FrameLayout,
        glowView: View?,
        edgeBar: View?,
        iconView: ImageView?,
        params: WindowManager.LayoutParams,
        isDark: Boolean,
        forceBlur: Boolean = false
    ) {
        val dm = context.resources.displayMetrics
        val density = dm.density
        val cardW = (cfg.edgeWidthDp * density).toInt()
        val cardH = (cfg.edgeHeightDp * density).toInt()
        val distX = (cfg.edgeDistanceX * density).toInt()
        val cornerPx = cfg.edgeCornerDp * density
        val right = cfg.edgeSideRight
        currentEdgeRight = right

        val accentColor = when (cfg.edgeAccentMode) {
            "red" -> Color.parseColor("#D71921")
            "white" -> if (isDark) Color.parseColor("#F5F5F7") else Color.parseColor("#141416")
            "yellow" -> Color.parseColor("#FACC15")
            else -> NothingTheme.accentInt
        }

        val glowW = if (cfg.edgeGlowEnabled) (20 * density).toInt() else 0
        val containerW = distX + cardW + (28 * density).toInt() + glowW
        val containerH = cardH + (24 * density).toInt()

        glowView?.apply {
            visibility = if (cfg.edgeGlowEnabled) View.VISIBLE else View.GONE
            if (cfg.edgeGlowEnabled) {
                val glowColors = if (right) {
                    intArrayOf(0x00000000, (accentColor and 0x00FFFFFF) or 0xAA000000.toInt())
                } else {
                    intArrayOf((accentColor and 0x00FFFFFF) or 0xAA000000.toInt(), 0x00000000)
                }
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, glowColors)
                layoutParams = FrameLayout.LayoutParams(
                    glowW,
                    cardH + (12 * density).toInt(),
                    (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
                )
            }
        }

        edgeBar?.apply {
            visibility = if (cfg.edgeGlowEnabled) View.VISIBLE else View.GONE
            if (cfg.edgeGlowEnabled) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 2 * density
                    setColor(accentColor)
                }
                layoutParams = FrameLayout.LayoutParams(
                    (3 * density).toInt(),
                    (cardH * 0.62f).toInt(),
                    (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
                )
            }
        }

        val useBlur = forceBlur || (cfg.edgeBlurEnabled && cfg.edgeCardStyle == "filled")
        currentUseBlur = useBlur
        val blurRadiusPx = Math.round(GlassStyleHelper.pctToDp(cfg.glassBlurPct) * density)
        if (useBlur) {
            val existing = card.background as? FrostedPillDrawable
            if (existing != null) {
                existing.updateCornerRadius(cornerPx)
                existing.updateGlassStyle(blurRadiusPx, cfg.glassTintMode, cfg.glassOpacityPct, cfg.glassBorderEnabled)
                card.invalidate()
            } else {
                card.background = FrostedPillDrawable(
                    context = context,
                    isDark = isDark,
                    density = density,
                    cornerRadius = cornerPx,
                    tintMode = cfg.glassTintMode,
                    opacityPct = cfg.glassOpacityPct,
                    borderEnabled = cfg.glassBorderEnabled
                )
                attachDynamicBlur(card, params, blurRadiusPx, cornerPx)
            }
        } else {
            card.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerPx
                when (cfg.edgeCardStyle) {
                    "stroke" -> {
                        setColor(if (isDark) 0x33161618 else 0x44FFFFFF)
                        setStroke((1.8f * density).toInt().coerceAtLeast(2), accentColor)
                    }
                    "transparent" -> {
                        setColor(Color.TRANSPARENT)
                    }
                    else -> {
                        setColor(if (isDark) Color.parseColor("#EB161618") else Color.parseColor("#F0F4F4F6"))
                        setStroke(
                            (1 * density).toInt().coerceAtLeast(1),
                            if (isDark) 0x26FFFFFF else 0x1F000000
                        )
                    }
                }
            }
        }
        card.layoutParams = FrameLayout.LayoutParams(
            cardW,
            cardH,
            (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
        ).apply {
            if (right) rightMargin = distX else leftMargin = distX
        }

        val fgColor = when {
            cfg.edgeCardStyle == "stroke" -> accentColor
            isDark -> Color.parseColor("#F5F5F7")
            else -> Color.parseColor("#141416")
        }
        val iconSize = (minOf(cfg.edgeWidthDp, cfg.edgeHeightDp) * 0.46f * density).toInt()
            .coerceIn((18 * density).toInt(), (30 * density).toInt())
        iconView?.apply {
            layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
            if (drawable != null && colorFilter != null || iconView.tag == "res_icon") {
                setColorFilter(fgColor)
            }
        }

        val screenH = dm.heightPixels
        val targetY = ((screenH * (cfg.edgePositionY / 100f)) - (containerH / 2f))
            .toInt()
            .coerceIn((32 * density).toInt(), (screenH - containerH - (32 * density).toInt()).coerceAtLeast(0))

        params.width = containerW
        params.height = containerH
        params.gravity = (if (right) Gravity.END else Gravity.START) or Gravity.TOP
        params.x = 0
        params.y = targetY
    }

    private fun showEdgeCard(
        cfg: ConfigStore,
        iconRes: Int,
        iconDrawable: Drawable?,
        isDark: Boolean,
        minHoldMs: Long = 0L,
        forceBlur: Boolean = false
    ) {
        val density = context.resources.displayMetrics.density
        val right = cfg.edgeSideRight
        currentUseBlur = forceBlur || (cfg.edgeBlurEnabled && cfg.edgeCardStyle == "filled")

        val container = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        val glowView = View(context)
        val edgeBar = View(context)
        val card = FrameLayout(context)
        val iconView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            if (iconDrawable != null) {
                setImageDrawable(iconDrawable)
            } else {
                tag = "res_icon"
                setImageResource(if (iconRes != 0) iconRes else R.drawable.ic_act_flashlight)
            }
        }
        card.addView(iconView)
        container.addView(glowView)
        container.addView(edgeBar)
        container.addView(card)

        val params = WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            alpha = 1f
        }

        applyEdgeCardProps(cfg, card, glowView, edgeBar, iconView, params, isDark, forceBlur = forceBlur)

        val cardW = (cfg.edgeWidthDp * density)
        val cardH = (cfg.edgeHeightDp * density)
        val slideOffset = (if (right) 24f else -24f) * density
        container.alpha = 0f
        card.translationX = slideOffset
        card.scaleX = 0.72f
        card.scaleY = 0.84f
        card.pivotX = if (right) cardW else 0f
        card.pivotY = cardH / 2f

        try {
            windowManager.addView(container, params)
            currentRoot = container
            currentPill = card
            currentEdgeGlow = glowView
            currentEdgeBar = edgeBar
            currentEdgeIcon = iconView
            currentEdgeParams = params
            container.animate()
                .alpha(1f)
                .setDuration(180L)
                .start()
            val anim = card.animate()
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(OvershootInterpolator(1.2f))
            if (!currentUseBlur) anim.withLayer()
            anim.start()
            handler.postDelayed(hideRunnable, maxOf(cfg.edgeDurationMs, minHoldMs))
        } catch (_: Throwable) {
            currentRoot = null
            currentPill = null
            currentEdgeGlow = null
            currentEdgeBar = null
            currentEdgeIcon = null
            currentEdgeParams = null
        }
    }

    private fun resolveAccentColor(mode: String, isDark: Boolean): Int = when (mode) {
        "red" -> Color.parseColor("#D71921")
        "white" -> if (isDark) Color.parseColor("#F5F5F7") else Color.parseColor("#141416")
        "yellow" -> Color.parseColor("#FACC15")
        else -> NothingTheme.accentInt
    }

    private fun showCornerChip(
        cfg: ConfigStore,
        iconRes: Int,
        iconDrawable: Drawable?,
        isDark: Boolean,
        minHoldMs: Long = 0L,
        forceBlur: Boolean = false
    ) {
        val density = context.resources.displayMetrics.density
        val useBlur = forceBlur || (cfg.cornerChipBlurEnabled && cfg.cornerChipCardStyle == "filled")
        currentUseBlur = useBlur
        val cornerPos = cfg.cornerChipCorner
        val isTop = cornerPos.startsWith("top_")
        val right = cornerPos.endsWith("_right")
        currentEdgeRight = right
        val sizePx = (48 * density).toInt()
        val cornerPx = 16f * density
        val blurPx = Math.round(GlassStyleHelper.pctToDp(cfg.glassBlurPct) * density)
        val accentColor = resolveAccentColor(cfg.cornerChipAccentMode, isDark)

        val chip = FrameLayout(context).apply {
            background = if (useBlur) {
                FrostedPillDrawable(
                    context = context,
                    isDark = isDark,
                    density = density,
                    cornerRadius = cornerPx,
                    tintMode = cfg.glassTintMode,
                    opacityPct = cfg.glassOpacityPct,
                    borderEnabled = cfg.glassBorderEnabled
                )
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = cornerPx
                    when (cfg.cornerChipCardStyle) {
                        "stroke" -> {
                            setColor(if (isDark) 0x33161618 else 0x44FFFFFF)
                            setStroke((1.8f * density).toInt().coerceAtLeast(2), accentColor)
                        }
                        "transparent" -> setColor(Color.TRANSPARENT)
                        else -> if (isDark) {
                            setColor(Color.parseColor("#EE1C1B1B"))
                            setStroke((1 * density).toInt(), Color.parseColor("#2EFFFFFF"))
                        } else {
                            setColor(Color.parseColor("#F2F3F4F1"))
                            setStroke((1 * density).toInt(), Color.parseColor("#1F000000"))
                        }
                    }
                }
            }
        }
        chip.addView(ImageView(context).apply {
            val iSize = (22 * density).toInt()
            layoutParams = FrameLayout.LayoutParams(iSize, iSize, Gravity.CENTER)
            scaleType = ImageView.ScaleType.FIT_CENTER
            if (iconDrawable != null) {
                setImageDrawable(iconDrawable)
            } else {
                setImageResource(if (iconRes != 0) iconRes else R.drawable.ic_act_flashlight)
                setColorFilter(accentColor)
            }
        })

        val container = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        container.addView(
            chip,
            FrameLayout.LayoutParams(
                sizePx,
                sizePx,
                (if (isTop) Gravity.TOP else Gravity.BOTTOM) or (if (right) Gravity.END else Gravity.START)
            ).apply {
                if (isTop) topMargin = (46 * density).toInt() else bottomMargin = (56 * density).toInt()
                if (right) rightMargin = (16 * density).toInt() else leftMargin = (16 * density).toInt()
            }
        )

        val params = WindowManager.LayoutParams(
            sizePx + (40 * density).toInt(),
            sizePx + (72 * density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (right) Gravity.END else Gravity.START) or (if (isTop) Gravity.TOP else Gravity.BOTTOM)
            x = 0
            y = 0
            alpha = 1f
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        if (useBlur) attachDynamicBlur(chip, params, blurPx, cornerPx)

        container.alpha = 0f
        chip.alpha = 1f
        chip.scaleX = 0.72f
        chip.scaleY = 0.72f
        try {
            windowManager.addView(container, params)
            currentRoot = container
            currentPill = chip
            container.animate()
                .alpha(1f)
                .setDuration(180L)
                .start()
            val anim = chip.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(OvershootInterpolator(1.1f))
            if (!useBlur) anim.withLayer()
            anim.start()
            handler.postDelayed(hideRunnable, maxOf(cfg.cornerChipDurationMs, minHoldMs))
        } catch (_: Throwable) {
            currentRoot = null
            currentPill = null
        }
    }

    private fun showKeyPulse(cfg: ConfigStore, isDark: Boolean) {
        val dm = context.resources.displayMetrics
        val density = dm.density
        val right = cfg.keyPulseRight
        currentEdgeRight = right
        currentUseBlur = false
        val accentColor = resolveAccentColor(cfg.keyPulseAccentMode, isDark)
        val barH = (cfg.keyPulseHeightDp * density).toInt()
        val glowW = (24 * density).toInt()
        val containerH = barH + (20 * density).toInt()

        val container = FrameLayout(context)
        val glow = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                if (right) intArrayOf(0x00000000, (accentColor and 0x00FFFFFF) or 0xCC000000.toInt())
                else intArrayOf((accentColor and 0x00FFFFFF) or 0xCC000000.toInt(), 0x00000000)
            )
            layoutParams = FrameLayout.LayoutParams(
                glowW,
                barH + (12 * density).toInt(),
                (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            )
        }
        val bar = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 3 * density
                setColor(accentColor)
            }
            layoutParams = FrameLayout.LayoutParams(
                (4 * density).toInt(),
                barH,
                (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            )
        }
        container.addView(glow)
        container.addView(bar)

        val screenH = dm.heightPixels
        val targetY = ((screenH * (cfg.keyPulsePosY / 100f)) - (containerH / 2f))
            .toInt()
            .coerceIn((24 * density).toInt(), (screenH - containerH - (24 * density).toInt()).coerceAtLeast(0))

        val params = WindowManager.LayoutParams(
            glowW,
            containerH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (right) Gravity.END else Gravity.START) or Gravity.TOP
            x = 0
            y = targetY
            alpha = 1f
        }

        container.alpha = 0f
        bar.scaleY = 0.2f
        glow.scaleX = 0.3f
        glow.pivotX = if (right) glowW.toFloat() else 0f
        try {
            windowManager.addView(container, params)
            currentRoot = container
            currentPill = bar
            container.animate().alpha(1f).setDuration(140L).start()
            bar.animate().scaleY(1f).setDuration(200L).setInterpolator(OvershootInterpolator(1.3f)).start()
            glow.animate().scaleX(1f).setDuration(220L).setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f)).start()
            handler.postDelayed(hideRunnable, cfg.keyPulseDurationMs)
        } catch (_: Throwable) {
            currentRoot = null
            currentPill = null
        }
    }

    private fun showEdgeGlow(cfg: ConfigStore, isDark: Boolean) {
        val dm = context.resources.displayMetrics
        val density = dm.density
        currentUseBlur = false
        val accentColor = resolveAccentColor(cfg.edgeGlowAccentMode, isDark)
        val thickPx = (cfg.edgeGlowThicknessDp * density).toInt()
        val glowArgb = (accentColor and 0x00FFFFFF) or 0xCC000000.toInt()
        val side = cfg.edgeGlowSide

        val container = FrameLayout(context)
        if (side == "left" || side == "both" || side == "all") {
            container.addView(View(context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(glowArgb, 0x00000000))
                layoutParams = FrameLayout.LayoutParams(thickPx, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START)
            })
        }
        if (side == "right" || side == "both" || side == "all") {
            container.addView(View(context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0x00000000, glowArgb))
                layoutParams = FrameLayout.LayoutParams(thickPx, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END)
            })
        }
        if (side == "all") {
            container.addView(View(context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(glowArgb, 0x00000000))
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, thickPx, Gravity.TOP)
            })
            container.addView(View(context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, glowArgb))
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, thickPx, Gravity.BOTTOM)
            })
        }

        val params = WindowManager.LayoutParams(
            dm.widthPixels,
            dm.heightPixels,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        container.alpha = 0f
        try {
            windowManager.addView(container, params)
            currentRoot = container
            currentPill = container
            container.animate()
                .alpha(1f)
                .setDuration(180L)
                .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
                .start()
            handler.postDelayed(hideRunnable, cfg.edgeGlowDurationMs)
        } catch (_: Throwable) {
            currentRoot = null
            currentPill = null
        }
    }

    private fun dismiss() {
        val pill = currentPill ?: return
        val density = context.resources.displayMetrics.density
        when (currentStyle) {
            HudStyle.EDGE_CARD -> {
                val slideOut = (if (currentEdgeRight) 20f else -20f) * density
                currentRoot?.animate()
                    ?.alpha(0f)
                    ?.setDuration(180L)
                    ?.setInterpolator(AccelerateInterpolator(1.4f))
                    ?.start()
                val anim = pill.animate()
                    .translationX(slideOut)
                    .scaleX(0.75f)
                    .scaleY(0.86f)
                    .setDuration(180L)
                    .setInterpolator(AccelerateInterpolator(1.4f))
                    .withEndAction { dismissImmediate() }
                if (!currentUseBlur) anim.withLayer()
                anim.start()
            }
            HudStyle.CORNER_CHIP -> {
                currentRoot?.animate()
                    ?.alpha(0f)
                    ?.setDuration(170L)
                    ?.setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                    ?.start()
                val anim = pill.animate()
                    .scaleX(0.72f)
                    .scaleY(0.72f)
                    .setDuration(170L)
                    .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                    .withEndAction { dismissImmediate() }
                if (!currentUseBlur) anim.withLayer()
                anim.start()
            }
            HudStyle.KEY_PULSE, HudStyle.EDGE_GLOW -> {
                currentRoot?.animate()
                    ?.alpha(0f)
                    ?.setDuration(220L)
                    ?.setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                    ?.withEndAction { dismissImmediate() }
                    ?.start()
            }
            HudStyle.PILL -> {
                val cfg = ConfigStore(context)
                val pillH = maxOf(cfg.pillHeightDp * density, pill.height.toFloat())
                val hideY = -(cfg.pillPosYDp * density + pillH + 16f * density)
                val anim = pill.animate()
                    .translationY(hideY)
                    .alpha(0f)
                    .setDuration(240L)
                    .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                    .withEndAction { dismissImmediate() }
                if (!currentUseBlur) anim.withLayer()
                anim.start()
            }
        }
    }

    private fun dismissImmediate() {
        handler.removeCallbacks(hideRunnable)
        currentRoot?.let { view ->
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Throwable) {
            }
        }
        currentRoot = null
        currentPill = null
        currentEdgeGlow = null
        currentEdgeBar = null
        currentEdgeIcon = null
        currentPillTitle = null
        currentEdgeParams = null
    }

    /**
     * Frosted glass capsule drawable combining:
     * 1. SurfaceFlinger BackgroundBlurDrawable (live wallpaper/app blur)
     * 2. Nothing OS translucent Lucent tint
     * 3. AGSL micro-grain + top specular sheen (Android 13+)
     * 4. Directional specular glass border highlight
     */
    private class FrostedPillDrawable(
        private val context: Context,
        private val isDark: Boolean,
        private val density: Float,
        private var cornerRadius: Float,
        private var tintMode: String,
        private var opacityPct: Int,
        private var borderEnabled: Boolean
    ) : Drawable() {

        private var blurDrawable: Drawable? = null
        private var currentBlurRadiusPx: Int = Math.round(GlassStyleHelper.pctToDp(GlassStyleHelper.DEFAULT_BLUR_PCT) * density)
        private var syncAlpha255: Int = 255
        private val clipPath = Path()
        private val rectF = RectF()
        private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, 1.05f * density)
        }
        private var frostedShader: RuntimeShader? = null
        private var shaderFailed = false
        private var innerGrad: LinearGradient? = null
        private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private var borderGrad: LinearGradient? = null
        private var lastW = -1
        private var lastH = -1

        fun updateCornerRadius(newCorner: Float) {
            cornerRadius = newCorner
            val b = bounds
            if (!b.isEmpty) {
                onBoundsChange(b)
            }
            invalidateSelf()
        }

        fun updateGlassStyle(newBlurRadiusPx: Int, newTintMode: String, newOpacityPct: Int, newBorderEnabled: Boolean) {
            currentBlurRadiusPx = newBlurRadiusPx.coerceAtLeast(0)
            tintMode = newTintMode
            opacityPct = newOpacityPct.coerceIn(0, 100)
            borderEnabled = newBorderEnabled
            blurDrawable?.let { bd ->
                try {
                    sSetBlurRadiusMethod?.invoke(bd, currentBlurRadiusPx)
                } catch (_: Throwable) {
                }
            }
            invalidateSelf()
        }

        fun setBlurDrawable(bd: Drawable, effCorner: Float, blurRadius: Int) {
            blurDrawable = bd
            cornerRadius = effCorner
            currentBlurRadiusPx = blurRadius.coerceAtLeast(0)
            bd.bounds = bounds
            bd.alpha = syncAlpha255
            bd.setVisible(syncAlpha255 > 0, false)
            try {
                sSetBlurRadiusMethod?.invoke(bd, currentBlurRadiusPx)
                sSetCornerRadiusSingleMethod?.invoke(bd, effCorner)
            } catch (_: Throwable) {
            }
            invalidateSelf()
        }

        fun setSyncAlpha(alpha255: Int) {
            if (syncAlpha255 == alpha255) return
            syncAlpha255 = alpha255
            blurDrawable?.let {
                it.alpha = alpha255
                it.setVisible(alpha255 > 0, false)
            }
            invalidateSelf()
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            blurDrawable?.bounds = bounds
            val w = bounds.width()
            val h = bounds.height()
            if (w <= 0 || h <= 0) return

            val effCorner = minOf(cornerRadius, minOf(w, h) / 2f)
            if (blurDrawable != null) {
                try {
                    sSetCornerRadiusSingleMethod?.invoke(blurDrawable, effCorner)
                } catch (_: Throwable) {
                }
            }

            rectF.set(bounds)
            clipPath.reset()
            clipPath.addRoundRect(rectF, effCorner, effCorner, Path.Direction.CW)

            if (w != lastW || h != lastH) {
                lastW = w
                lastH = h
                val innerColors = if (isDark) {
                    intArrayOf(0x18FFFFFF, 0x00FFFFFF, 0x0CFFFFFF)
                } else {
                    intArrayOf(0x38FFFFFF, 0x08FFFFFF, 0x1CFFFFFF)
                }
                innerGrad = LinearGradient(
                    0f,
                    bounds.top.toFloat(),
                    0f,
                    bounds.bottom.toFloat(),
                    innerColors,
                    floatArrayOf(0.0f, 0.45f, 1.0f),
                    Shader.TileMode.CLAMP
                )
                innerPaint.shader = innerGrad

                val gradColors = if (isDark) {
                    intArrayOf(0x58FFFFFF, 0x1AFFFFFF, 0x30FFFFFF)
                } else {
                    intArrayOf(0xCCFFFFFF.toInt(), 0x55FFFFFF, 0x80FFFFFF.toInt())
                }
                borderGrad = LinearGradient(
                    bounds.left.toFloat(),
                    bounds.top.toFloat(),
                    bounds.right.toFloat(),
                    bounds.bottom.toFloat(),
                    gradColors,
                    floatArrayOf(0.0f, 0.48f, 1.0f),
                    Shader.TileMode.CLAMP
                )
                borderPaint.shader = borderGrad
            }
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty || syncAlpha255 <= 0) return
            val combinedAlpha = syncAlpha255 / 255f

            // 1. Live SurfaceFlinger blur
            blurDrawable?.let {
                if (currentBlurRadiusPx > 0) {
                    it.alpha = syncAlpha255
                    it.setVisible(true, false)
                    it.draw(canvas)
                }
            }

            // 2. NothingLayer-matched frosted tint (Nothing Neutral / Material You + p^1.6 opacity)
            val baseTint = if (isDark) 0x5C121214 else 0x72F4F4F6
            val adjustedTint = GlassStyleHelper.adjustTintColor(context, baseTint, isDark, tintMode, opacityPct)
            val baseTintA = Color.alpha(adjustedTint)
            val animTintA = Math.round(baseTintA * combinedAlpha)
            if (animTintA > 0) {
                tintPaint.color = (adjustedTint and 0x00FFFFFF) or (animTintA shl 24)
                canvas.drawPath(clipPath, tintPaint)
            }

            // 2b. Subtle vertical glass depth gradient (scales with opacity so 0% stays crystal clear)
            val depthFactor = minOf(1f, opacityPct / 63f)
            val innerAlpha = Math.round(syncAlpha255 * depthFactor).coerceIn(0, 255)
            if (innerAlpha > 0) {
                innerPaint.alpha = innerAlpha
                canvas.drawPath(clipPath, innerPaint)
            }

            // 3. AGSL frosted glass micro-grain & subtle top specular sheen (Android 13+)
            if (Build.VERSION.SDK_INT >= 33 && !shaderFailed) {
                try {
                    if (frostedShader == null) {
                        frostedShader = RuntimeShader(HUN_FROSTED_AGSL).also {
                            glassPaint.shader = it
                        }
                    }
                    frostedShader?.apply {
                        setFloatUniform("uOrigin", b.left.toFloat(), b.top.toFloat())
                        setFloatUniform("uSize", maxOf(1, b.width()).toFloat(), maxOf(1, b.height()).toFloat())
                        setFloatUniform("uAlpha", combinedAlpha)
                        setFloatUniform("uIsDark", if (isDark) 1.0f else 0.0f)
                    }
                    canvas.drawPath(clipPath, glassPaint)
                } catch (_: Throwable) {
                    shaderFailed = true
                }
            }

            // 4. Optional directional specular glass border highlight
            if (borderEnabled) {
                borderPaint.alpha = syncAlpha255
                canvas.drawPath(clipPath, borderPaint)
            }
        }

        override fun setAlpha(alpha: Int) {
            setSyncAlpha(alpha)
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            tintPaint.colorFilter = colorFilter
            glassPaint.colorFilter = colorFilter
            borderPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        private const val TAG = "HudOverlay"

        private const val HUN_FROSTED_AGSL =
            "uniform float2 uOrigin;\n" +
                "uniform float2 uSize;\n" +
                "uniform float uAlpha;\n" +
                "uniform float uIsDark;\n" +
                "half4 main(float2 fragCoord) {\n" +
                "    float2 uv = clamp((fragCoord - uOrigin) / max(uSize, float2(1.0)), 0.0, 1.0);\n" +
                "    float sheen = smoothstep(0.30, 0.0, uv.y) * mix(0.085, 0.055, uIsDark);\n" +
                "    float n = fract(sin(dot(floor(fragCoord), float2(12.9898, 78.233))) * 43758.5453);\n" +
                "    float grain = n - 0.5;\n" +
                "    float whiteA = (sheen + max(0.0, grain) * mix(0.048, 0.036, uIsDark)) * uAlpha;\n" +
                "    float darkA = max(0.0, -grain) * mix(0.018, 0.030, uIsDark) * uAlpha;\n" +
                "    float outA = clamp(whiteA + darkA, 0.0, 1.0);\n" +
                "    return half4(half3(clamp(whiteA, 0.0, 1.0)), half(outA));\n" +
                "}\n"

        private var sReflectionAttempted = false
        private var sGetViewRootImplMethod: Method? = null
        private var sCreateBackgroundBlurDrawableMethod: Method? = null
        private var sSetBlurRadiusMethod: Method? = null
        private var sSetCornerRadiusSingleMethod: Method? = null

        private object HiddenApiStub {
            @JvmStatic fun a() {}
            @JvmStatic fun b() {}
        }

        private fun unsealHiddenApi() {
            try {
                val unsafeCls = Class.forName("sun.misc.Unsafe")
                val unsafe = unsafeCls.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
                val objFieldOffset = unsafeCls.getMethod("objectFieldOffset", java.lang.reflect.Field::class.java)
                val getLongObj = unsafeCls.getMethod("getLong", Any::class.java, Long::class.javaPrimitiveType)
                val putLongObj = unsafeCls.getMethod("putLong", Any::class.java, Long::class.javaPrimitiveType, Long::class.javaPrimitiveType)
                val getIntAddr = unsafeCls.getMethod("getInt", Long::class.javaPrimitiveType)

                val execCls = java.lang.reflect.Executable::class.java
                val artMethodOffset = objFieldOffset.invoke(unsafe, execCls.getDeclaredField("artMethod")) as Long

                val mA = HiddenApiStub::class.java.getDeclaredMethod("a")
                val mB = HiddenApiStub::class.java.getDeclaredMethod("b")
                val addrA = getLongObj.invoke(unsafe, mA, artMethodOffset) as Long
                val addrB = getLongObj.invoke(unsafe, mB, artMethodOffset) as Long
                val artMethodSize = kotlin.math.abs(addrB - addrA)
                val firstMethodAddr = minOf(addrA, addrB)

                var classMethodsOffset = -1L
                var stubMethodsPtr = 0L
                var off = 8L
                while (off <= 128L) {
                    val candidate = getLongObj.invoke(unsafe, HiddenApiStub::class.java, off) as Long
                    if (candidate != 0L && firstMethodAddr - candidate in 4L..128L) {
                        val cnt = getIntAddr.invoke(unsafe, candidate) as Int
                        if (cnt in 2..16) {
                            classMethodsOffset = off
                            stubMethodsPtr = candidate
                            break
                        }
                    }
                    off += 4L
                }
                if (classMethodsOffset < 0L) {
                    Log.w(TAG, "Could not locate Class.methods offset")
                    return
                }
                var bias = firstMethodAddr - stubMethodsPtr
                while (bias > 8L && artMethodSize > 0L) {
                    bias -= artMethodSize
                }

                val vmRuntimeCls = Class.forName("dalvik.system.VMRuntime")
                val vmMethodsPtr = getLongObj.invoke(unsafe, vmRuntimeCls, classMethodsOffset) as Long
                val numMethods = getIntAddr.invoke(unsafe, vmMethodsPtr) as Int

                val stub = HiddenApiStub::class.java.getDeclaredMethod("a").apply { isAccessible = true }
                var runtimeObj: Any? = null
                var setExemptionsAddr = 0L

                for (i in 0 until numMethods) {
                    val ptr = vmMethodsPtr + bias + i * artMethodSize
                    putLongObj.invoke(unsafe, stub, artMethodOffset, ptr)
                    when (stub.name) {
                        "getRuntime" -> if (stub.parameterCount == 0) {
                            runtimeObj = stub.invoke(null)
                        }
                        "setHiddenApiExemptions" -> if (stub.parameterCount == 1) {
                            setExemptionsAddr = ptr
                        }
                    }
                }

                if (runtimeObj != null && setExemptionsAddr != 0L) {
                    putLongObj.invoke(unsafe, stub, artMethodOffset, setExemptionsAddr)
                    stub.invoke(runtimeObj, arrayOf("L"))
                    Log.i(TAG, "Hidden API exemptions applied")
                } else {
                    Log.w(TAG, "VMRuntime methods not found: runtime=$runtimeObj addr=$setExemptionsAddr")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "unsealHiddenApi failed: ${t.message}", t)
            }
        }

        private fun ensureBlurReflection() {
            if (sReflectionAttempted) return
            sReflectionAttempted = true
            unsealHiddenApi()
            try {
                sGetViewRootImplMethod = View::class.java.getMethod("getViewRootImpl").apply {
                    isAccessible = true
                }
                val vriCls = Class.forName("android.view.ViewRootImpl")
                sCreateBackgroundBlurDrawableMethod = vriCls.getMethod("createBackgroundBlurDrawable").apply {
                    isAccessible = true
                }
                val bbdCls = Class.forName("com.android.internal.graphics.drawable.BackgroundBlurDrawable")
                sSetBlurRadiusMethod = bbdCls.getMethod("setBlurRadius", Int::class.javaPrimitiveType).apply {
                    isAccessible = true
                }
                sSetCornerRadiusSingleMethod = bbdCls.getMethod("setCornerRadius", Float::class.javaPrimitiveType).apply {
                    isAccessible = true
                }
                Log.i(TAG, "BackgroundBlurDrawable reflection ready")
            } catch (t: Throwable) {
                Log.w(TAG, "ensureBlurReflection failed: ${t.message}")
            }
        }
    }
}
