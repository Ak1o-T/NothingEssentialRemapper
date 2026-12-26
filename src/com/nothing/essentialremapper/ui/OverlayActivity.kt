package com.nothing.essentialremapper.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.graphics.drawable.GradientDrawable
import com.nothing.essentialremapper.R
import com.nothing.essentialremapper.model.ActionType
import com.nothing.essentialremapper.model.AppExecutors
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.HudStyle

/**
 * Dedicated screen for Nothing HUD Overlay toggle, permission status, and preview.
 */
class OverlayActivity : Activity() {

    private lateinit var config: ConfigStore
    private lateinit var permRow: NothingTheme.PreferenceRowRefs
    private lateinit var glassRow: NothingTheme.PreferenceRowRefs
    private val styleCards = mutableMapOf<HudStyle, LinearLayout>()
    private var refreshEdgePreview: (() -> Unit)? = null
    private var refreshPillPreview: (() -> Unit)? = null
    private var refreshChipPreview: (() -> Unit)? = null
    private var refreshPulsePreview: (() -> Unit)? = null
    private var refreshGlowPreview: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NothingTheme.initFonts(this)
        config = ConfigStore(this)
        AppStrings.sync(this)
        setContentView(buildUi())
        NothingTheme.registerBackHandler(this)
    }

    override fun onResume() {
        super.onResume()
        if (NothingTheme.syncThemeOnResume(this)) return
        refreshPermStatus()
        refreshGlassSummary()
        GlassStyleHelper.autoRefreshIfSyncedAsync(this) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    refreshGlassSummary()
                    refreshAllGlassMockups()
                }
            }
        }
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(NothingTheme.bgInt)
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(36))
        }
        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            root.setPadding(
                dp(16) + bars.left,
                dp(14) + bars.top,
                dp(16) + bars.right,
                dp(28) + bars.bottom
            )
            insets
        }
        scroll.addView(root)

        val backRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(8), dp(8))
            setOnClickListener { NothingTheme.finishWithSlide(this@OverlayActivity) }
        }
        backRow.addView(TextView(this).apply {
            text = "‹  ${AppStrings.str("back")}"
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        })
        root.addView(backRow)

        root.addView(TextView(this).apply {
            text = AppStrings.str("overlay_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeHeadline
            setPadding(dp(4), dp(4), dp(4), 0)
        })
        root.addView(TextView(this).apply {
            text = "NOTHING HUD"
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.08f
            setPadding(dp(4), dp(4), dp(4), dp(18))
        })

        // Main toggle card
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("overlay_sec_general")))
        val mainCard = NothingTheme.settingsGroupCard(this)

        mainCard.addView(
            NothingTheme.switchPreferenceRow(
                this,
                title = AppStrings.str("overlay_toggle_title"),
                summary = AppStrings.str("main_hud_sub"),
                checked = config.hudEnabled
            ) { checked ->
                config.hudEnabled = checked
            }
        )
        mainCard.addView(NothingTheme.divider(this))

        permRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("diag_overlay"),
            summary = "..."
        ) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        mainCard.addView(permRow.container)
        mainCard.addView(NothingTheme.divider(this))

        glassRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("overlay_glass_title"),
            summary = buildGlassSummary()
        ) {
            showGlassSettingsSheet()
        }
        mainCard.addView(glassRow.container)
        mainCard.addView(NothingTheme.divider(this))

        val testRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("overlay_test_title"),
            summary = AppStrings.str("overlay_test_sub")
        ) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, AppStrings.str("overlay_need_perm"), Toast.LENGTH_SHORT).show()
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } else {
                HudOverlay(this).show(
                    AppStrings.actionLabel(ActionType.FLASHLIGHT),
                    iconRes = R.drawable.ic_act_flashlight
                )
            }
        }
        mainCard.addView(testRow.container)
        root.addView(mainCard)

        // Notification Style visual selector section
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("overlay_sec_style")))
        styleCards.clear()
        HudStyle.entries.forEach { style ->
            val card = buildStyleCard(style)
            styleCards[style] = card
            root.addView(card)
        }

        NothingTheme.animateEntrance(root)
        return scroll
    }

    private fun refreshStyleCards() {
        styleCards.forEach { (style, card) ->
            val selected = config.hudStyle == style
            (card.background as? GradientDrawable)?.setStroke(
                dp(if (selected) 3 else 1),
                if (selected) NothingTheme.accentInt else NothingTheme.dividerInt
            )
        }
    }

    private fun buildStyleCard(style: HudStyle): LinearLayout {
        val selected = config.hudStyle == style
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(NothingTheme.surfaceInt)
                setStroke(
                    dp(if (selected) 3 else 1),
                    if (selected) NothingTheme.accentInt else NothingTheme.dividerInt
                )
            }
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener {
                config.hudStyle = style
                refreshStyleCards()
                if (Settings.canDrawOverlays(this@OverlayActivity)) {
                    HudOverlay(this@OverlayActivity).show(
                        AppStrings.actionLabel(ActionType.FLASHLIGHT),
                        iconRes = R.drawable.ic_act_flashlight
                    )
                }
            }
        }

        // Visual mockup showing the selected notification style
        val mockup = FrameLayout(this).apply {
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(132)
            ).apply { bottomMargin = dp(14) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(NothingTheme.bgInt)
                setStroke(dp(1), NothingTheme.borderInt)
            }
        }

        if (style == HudStyle.EDGE_CARD) {
            val edgeGlowView = View(this)
            val edgeBarView = View(this)
            val edgeCardView = FrameLayout(this)
            val edgeIconView = ImageView(this).apply {
                val size = dp(16)
                layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageResource(R.drawable.ic_act_flashlight)
            }
            edgeCardView.addView(edgeIconView)

            fun updateEdgeMockup() {
                val isSysDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
                val right = config.edgeSideRight
                val accentColor = when (config.edgeAccentMode) {
                    "red" -> Color.parseColor("#D71921")
                    "white" -> if (isSysDark) Color.parseColor("#F5F5F7") else Color.parseColor("#141416")
                    "yellow" -> Color.parseColor("#FACC15")
                    else -> NothingTheme.accentInt
                }
                val glowVis = if (config.edgeGlowEnabled) View.VISIBLE else View.GONE
                edgeGlowView.visibility = glowVis
                edgeBarView.visibility = glowVis
                edgeGlowView.background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    if (right) intArrayOf(0x00000000, (accentColor and 0x00FFFFFF) or 0xAA000000.toInt())
                    else intArrayOf((accentColor and 0x00FFFFFF) or 0xAA000000.toInt(), 0x00000000)
                )
                val cardW = dp((config.edgeWidthDp * 0.72f).toInt().coerceIn(26, 56))
                val cardH = dp((config.edgeHeightDp * 0.72f).toInt().coerceIn(42, 92))
                val dist = dp((config.edgeDistanceX * 0.8f).toInt().coerceIn(2, 22))
                val corner = dp((config.edgeCornerDp * 0.72f).toInt().coerceIn(4, 24)).toFloat()
                val mockupH = dp(132)
                val yFrac = ((config.edgePositionY - 10) / 80f).coerceIn(0f, 1f)
                val topM = ((mockupH - cardH) * yFrac).toInt().coerceIn(dp(4), (mockupH - cardH - dp(4)).coerceAtLeast(dp(4)))
                val glowH = (cardH + dp(16)).coerceAtMost(mockupH)
                val glowTopM = (topM + (cardH - glowH) / 2).coerceIn(0, (mockupH - glowH).coerceAtLeast(0))
                val barH = (cardH * 0.62f).toInt()
                val barTopM = topM + (cardH - barH) / 2

                edgeGlowView.layoutParams = FrameLayout.LayoutParams(
                    dp(16),
                    glowH,
                    (if (right) Gravity.END else Gravity.START) or Gravity.TOP
                ).apply { topMargin = glowTopM }
                edgeBarView.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(2).toFloat()
                    setColor(accentColor)
                }
                edgeBarView.layoutParams = FrameLayout.LayoutParams(
                    dp(3),
                    barH,
                    (if (right) Gravity.END else Gravity.START) or Gravity.TOP
                ).apply { topMargin = barTopM }

                edgeCardView.layoutParams = FrameLayout.LayoutParams(
                    cardW,
                    cardH,
                    (if (right) Gravity.END else Gravity.START) or Gravity.TOP
                ).apply {
                    topMargin = topM
                    if (right) rightMargin = dist else leftMargin = dist
                }
                edgeCardView.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = corner
                    when (config.edgeCardStyle) {
                        "stroke" -> {
                            setColor(if (isSysDark) 0x33161618 else 0x44FFFFFF)
                            setStroke(dp(2), accentColor)
                        }
                        "transparent" -> setColor(Color.TRANSPARENT)
                        else -> if (config.edgeBlurEnabled) {
                            val base = if (isSysDark) 0x7A18181C else 0x88FFFFFF.toInt()
                            setColor(GlassStyleHelper.adjustTintColor(this@OverlayActivity, base, isSysDark, config.glassTintMode, config.glassOpacityPct))
                            if (config.glassBorderEnabled) {
                                setStroke(dp(1), if (isSysDark) 0x55FFFFFF else 0x99FFFFFF.toInt())
                            }
                        } else {
                            setColor(if (isSysDark) Color.parseColor("#EB161618") else Color.parseColor("#F0F4F4F6"))
                            setStroke(dp(1), if (isSysDark) 0x26FFFFFF else 0x1F000000)
                        }
                    }
                }
                val fg = when {
                    config.edgeCardStyle == "stroke" -> accentColor
                    isSysDark -> Color.parseColor("#F5F5F7")
                    else -> Color.parseColor("#141416")
                }
                edgeIconView.setColorFilter(fg)
            }

            // Subtle placeholder content bars on the left/center for screen context
            val ghostLines = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }
            ghostLines.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(140), dp(10)).apply { bottomMargin = dp(8) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(5).toFloat()
                    setColor(NothingTheme.surfaceInt)
                }
            })
            ghostLines.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(96), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(5).toFloat()
                    setColor(NothingTheme.surfaceInt)
                }
            })
            mockup.addView(ghostLines)
            mockup.addView(edgeGlowView)
            mockup.addView(edgeBarView)
            mockup.addView(edgeCardView)
            updateEdgeMockup()
            refreshEdgePreview = { updateEdgeMockup() }
            card.addView(mockup)

            val footer = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = AppStrings.str("overlay_style_edge")
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = NothingTheme.ntypeHeadline
            })
            textCol.addView(TextView(this).apply {
                text = AppStrings.str("overlay_style_edge_sub")
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = NothingTheme.ntypeRegular
                setPadding(0, dp(2), 0, 0)
            })
            footer.addView(textCol)
            val gearBtn = android.widget.ImageButton(this).apply {
                val size = dp(40)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(10) }
                setImageResource(R.drawable.ic_settings)
                setColorFilter(NothingTheme.textPrimaryInt)
                setPadding(dp(9), dp(9), dp(9), dp(9))
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 20)
                clipToOutline = true
                contentDescription = AppStrings.str("overlay_style_settings")
                setOnClickListener { showEdgeCardSettingsSheet() }
            }
            footer.addView(gearBtn)
            card.addView(footer)
            return card
        }

        if (style != HudStyle.PILL) {
            val isSysDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val fgColor = if (isSysDark) Color.parseColor("#F5F5F7") else Color.parseColor("#141416")
            val bgColor = if (isSysDark) Color.parseColor("#EE1C1B1B") else Color.parseColor("#F2F3F4F1")
            val strokeColor = if (isSysDark) 0x2EFFFFFF else 0x1F000000

            fun addGhostBars(layoutGravity: Int, topM: Int = 0, bottomM: Int = 0) {
                val g = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        layoutGravity
                    ).apply {
                        topMargin = topM
                        bottomMargin = bottomM
                    }
                }
                g.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(140), dp(10)).apply { bottomMargin = dp(6) }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(5).toFloat()
                        setColor(NothingTheme.surfaceInt)
                    }
                })
                g.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(96), dp(10))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(5).toFloat()
                        setColor(NothingTheme.surfaceInt)
                    }
                })
                mockup.addView(g)
            }

            fun resolvePreviewAccent(mode: String): Int = when (mode) {
                "red" -> Color.parseColor("#D71921")
                "white" -> fgColor
                "yellow" -> Color.parseColor("#FACC15")
                else -> NothingTheme.accentInt
            }

            val (titleKey, subKey) = when (style) {
                HudStyle.KEY_PULSE -> {
                    addGhostBars(Gravity.CENTER)
                    val pulseGlow = View(this)
                    val pulseBar = View(this)
                    fun updatePulseMockup() {
                        val right = config.keyPulseRight
                        val accent = resolvePreviewAccent(config.keyPulseAccentMode)
                        val barH = dp((config.keyPulseHeightDp * 0.58f).toInt().coerceIn(18, 92))
                        val glowH = (barH + dp(16)).coerceAtMost(dp(128))
                        val mockupH = dp(132)
                        val yFrac = ((config.keyPulsePosY - 10) / 80f).coerceIn(0f, 1f)
                        val barTopM = ((mockupH - barH) * yFrac).toInt().coerceIn(dp(4), (mockupH - barH - dp(4)).coerceAtLeast(dp(4)))
                        val glowTopM = (barTopM + (barH - glowH) / 2).coerceIn(0, (mockupH - glowH).coerceAtLeast(0))

                        pulseGlow.background = GradientDrawable(
                            GradientDrawable.Orientation.LEFT_RIGHT,
                            if (right) intArrayOf(0x00000000, (accent and 0x00FFFFFF) or 0xCC000000.toInt())
                            else intArrayOf((accent and 0x00FFFFFF) or 0xCC000000.toInt(), 0x00000000)
                        )
                        pulseGlow.layoutParams = FrameLayout.LayoutParams(
                            dp(18),
                            glowH,
                            (if (right) Gravity.END else Gravity.START) or Gravity.TOP
                        ).apply { topMargin = glowTopM }

                        pulseBar.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(3).toFloat()
                            setColor(accent)
                        }
                        pulseBar.layoutParams = FrameLayout.LayoutParams(
                            dp(4),
                            barH,
                            (if (right) Gravity.END else Gravity.START) or Gravity.TOP
                        ).apply { topMargin = barTopM }
                    }
                    updatePulseMockup()
                    refreshPulsePreview = { updatePulseMockup() }
                    mockup.addView(pulseGlow)
                    mockup.addView(pulseBar)
                    "overlay_style_pulse" to "overlay_style_pulse_sub"
                }
                HudStyle.CORNER_CHIP -> {
                    addGhostBars(Gravity.CENTER)
                    val chip = FrameLayout(this)
                    val chipIcon = ImageView(this).apply {
                        val s = dp(18)
                        layoutParams = FrameLayout.LayoutParams(s, s, Gravity.CENTER)
                        setImageResource(R.drawable.ic_act_flashlight)
                    }
                    chip.addView(chipIcon)
                    fun updateChipMockup() {
                        val cornerPos = config.cornerChipCorner
                        val isTop = cornerPos.startsWith("top_")
                        val right = cornerPos.endsWith("_right")
                        val accent = resolvePreviewAccent(config.cornerChipAccentMode)
                        val useBlur = config.cornerChipBlurEnabled && config.cornerChipCardStyle == "filled"
                        chip.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(14).toFloat()
                            when (config.cornerChipCardStyle) {
                                "stroke" -> {
                                    setColor(if (isSysDark) 0x33161618 else 0x44FFFFFF)
                                    setStroke(dp(2), accent)
                                }
                                "transparent" -> setColor(Color.TRANSPARENT)
                                else -> if (useBlur) {
                                    val base = if (isSysDark) 0x7A18181C else 0x88FFFFFF.toInt()
                                    setColor(GlassStyleHelper.adjustTintColor(this@OverlayActivity, base, isSysDark, config.glassTintMode, config.glassOpacityPct))
                                    if (config.glassBorderEnabled) {
                                        setStroke(dp(1), if (isSysDark) 0x55FFFFFF else 0x99FFFFFF.toInt())
                                    }
                                } else {
                                    setColor(bgColor)
                                    setStroke(dp(1), strokeColor)
                                }
                            }
                        }
                        chip.layoutParams = FrameLayout.LayoutParams(
                            dp(42),
                            dp(42),
                            (if (isTop) Gravity.TOP else Gravity.BOTTOM) or (if (right) Gravity.END else Gravity.START)
                        ).apply {
                            if (isTop) topMargin = dp(14) else bottomMargin = dp(14)
                            if (right) rightMargin = dp(14) else leftMargin = dp(14)
                        }
                        chipIcon.setColorFilter(accent)
                    }
                    updateChipMockup()
                    refreshChipPreview = { updateChipMockup() }
                    mockup.addView(chip)
                    "overlay_style_chip" to "overlay_style_chip_sub"
                }
                HudStyle.EDGE_GLOW -> {
                    addGhostBars(Gravity.CENTER)
                    val gLeft = View(this)
                    val gRight = View(this)
                    val gTop = View(this)
                    val gBottom = View(this)
                    fun updateGlowMockup() {
                        val accent = resolvePreviewAccent(config.edgeGlowAccentMode)
                        val glowArgb = (accent and 0x00FFFFFF) or 0xCC000000.toInt()
                        val side = config.edgeGlowSide
                        val thick = dp((config.edgeGlowThicknessDp * 0.72f).toInt().coerceIn(6, 40))

                        gLeft.visibility = if (side == "left" || side == "both" || side == "all") View.VISIBLE else View.GONE
                        gLeft.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(glowArgb, 0x00000000))
                        gLeft.layoutParams = FrameLayout.LayoutParams(thick, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START)

                        gRight.visibility = if (side == "right" || side == "both" || side == "all") View.VISIBLE else View.GONE
                        gRight.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0x00000000, glowArgb))
                        gRight.layoutParams = FrameLayout.LayoutParams(thick, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END)

                        gTop.visibility = if (side == "all") View.VISIBLE else View.GONE
                        gTop.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(glowArgb, 0x00000000))
                        gTop.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, thick, Gravity.TOP)

                        gBottom.visibility = if (side == "all") View.VISIBLE else View.GONE
                        gBottom.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, glowArgb))
                        gBottom.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, thick, Gravity.BOTTOM)
                    }
                    updateGlowMockup()
                    refreshGlowPreview = { updateGlowMockup() }
                    mockup.addView(gLeft)
                    mockup.addView(gRight)
                    mockup.addView(gTop)
                    mockup.addView(gBottom)
                    "overlay_style_glow" to "overlay_style_glow_sub"
                }
                else -> "overlay_style_pill" to "overlay_style_pill_sub"
            }

            card.addView(mockup)
            val footer = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = AppStrings.str(titleKey)
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = NothingTheme.ntypeHeadline
            })
            textCol.addView(TextView(this).apply {
                text = AppStrings.str(subKey)
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = NothingTheme.ntypeRegular
                setPadding(0, dp(2), 0, 0)
            })
            footer.addView(textCol)
            val gearBtn = android.widget.ImageButton(this).apply {
                val size = dp(40)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(10) }
                setImageResource(R.drawable.ic_settings)
                setColorFilter(NothingTheme.textPrimaryInt)
                setPadding(dp(9), dp(9), dp(9), dp(9))
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 20)
                clipToOutline = true
                contentDescription = AppStrings.str("overlay_style_settings")
                setOnClickListener { openExtraStyleSettingsSheet(style) }
            }
            footer.addView(gearBtn)
            card.addView(footer)
            return card
        }

        // Punch-hole camera dot at top center
        mockup.addView(View(this).apply {
            val size = dp(7)
            layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = dp(10)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(NothingTheme.surfaceAltInt)
            }
        })

        // Miniature of the actual Top Pill HUD overlay (icon + action name), matching system theme & blur setting
        lateinit var miniPill: LinearLayout
        lateinit var miniIcon: ImageView
        lateinit var miniTitle: TextView
        fun refreshMiniPill() {
            val isSysDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val accentColor = when (config.pillAccentMode) {
                "red" -> Color.parseColor("#D71921")
                "white" -> if (isSysDark) Color.parseColor("#F5F5F7") else Color.parseColor("#141416")
                "yellow" -> Color.parseColor("#FACC15")
                else -> NothingTheme.accentInt
            }
            val useBlur = config.hudBlurEnabled && config.pillCardStyle == "filled"
            val fg = when {
                config.pillCardStyle == "stroke" -> accentColor
                isSysDark -> Color.parseColor("#F5F5F7")
                else -> Color.parseColor("#141416")
            }
            miniPill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp((config.pillCornerDp * 0.78f).toInt().coerceIn(4, 28)).toFloat()
                when (config.pillCardStyle) {
                    "stroke" -> {
                        setColor(if (isSysDark) 0x33161618 else 0x44FFFFFF)
                        setStroke(dp(2), accentColor)
                    }
                    "transparent" -> setColor(Color.TRANSPARENT)
                    else -> if (useBlur) {
                        val base = if (isSysDark) 0x7A18181C else 0x88FFFFFF.toInt()
                        setColor(GlassStyleHelper.adjustTintColor(this@OverlayActivity, base, isSysDark, config.glassTintMode, config.glassOpacityPct))
                        if (config.glassBorderEnabled) {
                            setStroke(dp(1), if (isSysDark) 0x55FFFFFF else 0x99FFFFFF.toInt())
                        }
                    } else {
                        setColor(Color.parseColor(if (isSysDark) "#EE1C1B1B" else "#F2F3F4F1"))
                        setStroke(dp(1), if (isSysDark) 0x2EFFFFFF else 0x1F000000)
                    }
                }
            }
            miniPill.minimumWidth = dp((config.pillWidthDp * 0.65f).toInt().coerceIn(64, 210))
            miniPill.minimumHeight = dp((config.pillHeightDp * 0.72f).toInt().coerceIn(24, 54))
            miniPill.gravity = Gravity.CENTER
            (miniPill.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                lp.topMargin = dp((config.pillPosYDp * 0.55f).toInt().coerceIn(10, 68))
                miniPill.layoutParams = lp
            }
            miniIcon.setColorFilter(accentColor)
            miniTitle.setTextColor(fg)
        }
        refreshPillPreview = { refreshMiniPill() }

        miniPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(14), dp(8))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(24) }
        }
        miniIcon = ImageView(this).apply {
            val size = dp(15)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(8) }
            setImageResource(R.drawable.ic_act_flashlight)
        }
        miniPill.addView(miniIcon)
        miniTitle = TextView(this).apply {
            text = AppStrings.actionLabel(ActionType.FLASHLIGHT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = NothingTheme.ntypeHeadline
        }
        miniPill.addView(miniTitle)
        refreshMiniPill()
        mockup.addView(miniPill)

        // Subtle placeholder content bars below to give screen context
        val ghostLines = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                leftMargin = dp(28)
                rightMargin = dp(28)
                bottomMargin = dp(14)
            }
        }
        ghostLines.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(10)).apply {
                bottomMargin = dp(6)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(5).toFloat()
                setColor(NothingTheme.surfaceInt)
            }
        })
        ghostLines.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(140), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(5).toFloat()
                setColor(NothingTheme.surfaceInt)
            }
        })
        mockup.addView(ghostLines)
        card.addView(mockup)

        // Label row under mockup
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this).apply {
            text = AppStrings.str("overlay_style_pill")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = NothingTheme.ntypeHeadline
        })
        textCol.addView(TextView(this).apply {
            text = AppStrings.str("overlay_style_pill_sub")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        })
        footer.addView(textCol)
        val gearBtn = android.widget.ImageButton(this).apply {
            val size = dp(40)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(10) }
            setImageResource(R.drawable.ic_settings)
            setColorFilter(NothingTheme.textPrimaryInt)
            setPadding(dp(9), dp(9), dp(9), dp(9))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 20)
            clipToOutline = true
            contentDescription = AppStrings.str("overlay_style_settings")
            setOnClickListener { showStyleSettingsSheet() }
        }
        footer.addView(gearBtn)
        card.addView(footer)
        return card
    }

    private fun showStyleSettingsSheet() {
        val liveOverlay = HudOverlay(this)
        val dlg = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val rootContainer = FrameLayout(this)
        val scrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(scrim)

        val maxSheetH = (resources.displayMetrics.heightPixels * 0.80f).toInt()
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(22))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(NothingTheme.bgInt)
            }
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootContainer.addView(sheet)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            sheet.setPadding(dp(18), dp(16), dp(18), dp(22) + bars.bottom)
            insets
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            liveOverlay.dismissPreview()
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(560).toFloat()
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
                .withEndAction { dlg.dismiss() }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dlg.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        val dragZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(this).apply {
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
        dragZone.addView(TextView(this).apply {
            text = AppStrings.str("overlay_style_pill").uppercase()
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            setPadding(dp(4), 0, dp(4), dp(12))
        })
        sheet.addView(dragZone)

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

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun addPillSegmented(
            parent: LinearLayout,
            title: String,
            options: List<Pair<String, String>>,
            selectedId: String,
            onSelect: (String) -> Unit
        ) {
            parent.addView(
                NothingTheme.segmentedControl(this, title, listOf(options), selectedId) { id ->
                    onSelect(id)
                    refreshPillPreview?.invoke()
                    liveOverlay.showOrUpdatePillPreview(AppStrings.actionLabel(ActionType.FLASHLIGHT), R.drawable.ic_act_flashlight)
                }
            )
        }

        fun addPillSlider(
            parent: LinearLayout,
            title: String,
            minVal: Int,
            maxVal: Int,
            step: Int,
            currentVal: Int,
            unit: String,
            onChange: (Int) -> Unit
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(TextView(this).apply {
                text = title
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = NothingTheme.ntypeRegular
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            var liveVal = currentVal
            val valTv = TextView(this).apply {
                text = "$currentVal $unit"
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ndot
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 10)
                clipToOutline = true
                isClickable = true
                isFocusable = true
            }
            header.addView(valTv)
            row.addView(header)

            val seek = android.widget.SeekBar(this).apply {
                max = (maxVal - minVal) / step
                progress = ((currentVal - minVal) / step).coerceIn(0, max)
                setPadding(0, dp(10), 0, dp(2))
                NothingTheme.styleSeekBar(this)
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                        val v = minVal + p * step
                        liveVal = v
                        valTv.text = "$v $unit"
                        onChange(v)
                        refreshPillPreview?.invoke()
                        if (fromUser) {
                            liveOverlay.showOrUpdatePillPreview(AppStrings.actionLabel(ActionType.FLASHLIGHT), R.drawable.ic_act_flashlight)
                        }
                    }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
                })
            }
            valTv.setOnClickListener {
                showNumberInputDialog(title, minVal, maxVal, unit, liveVal) { v ->
                    liveVal = v
                    seek.progress = ((v - minVal) / step).coerceIn(0, seek.max)
                    valTv.text = "$v $unit"
                    onChange(v)
                    refreshPillPreview?.invoke()
                    liveOverlay.showOrUpdatePillPreview(AppStrings.actionLabel(ActionType.FLASHLIGHT), R.drawable.ic_act_flashlight)
                }
            }
            row.addView(seek)
            parent.addView(row)
        }

        // Card 1: Position & Dimensions
        val posCard = NothingTheme.settingsGroupCard(this)
        addPillSlider(posCard, AppStrings.str("pill_pos_y"), 8, 120, 1, config.pillPosYDp, "dp") { config.pillPosYDp = it }
        posCard.addView(NothingTheme.divider(this))
        addPillSlider(posCard, AppStrings.str("edge_width"), 100, 320, 2, config.pillWidthDp, "dp") { config.pillWidthDp = it }
        posCard.addView(NothingTheme.divider(this))
        addPillSlider(posCard, AppStrings.str("edge_height"), 32, 76, 1, config.pillHeightDp, "dp") { config.pillHeightDp = it }
        posCard.addView(NothingTheme.divider(this))
        addPillSlider(posCard, AppStrings.str("edge_corner"), 4, 38, 1, config.pillCornerDp, "dp") { config.pillCornerDp = it }
        body.addView(posCard)

        // Card 2: Blur, Accent, Style, Duration (without Edge Glow)
        val styleCard = NothingTheme.settingsGroupCard(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        styleCard.addView(
            NothingTheme.switchPreferenceRow(
                this,
                title = AppStrings.str("overlay_blur_title"),
                summary = AppStrings.str("overlay_blur_sub"),
                checked = config.hudBlurEnabled
            ) { checked ->
                config.hudBlurEnabled = checked
                refreshPillPreview?.invoke()
                liveOverlay.showOrUpdatePillPreview(AppStrings.actionLabel(ActionType.FLASHLIGHT), R.drawable.ic_act_flashlight)
            }
        )
        styleCard.addView(NothingTheme.divider(this))
        addPillSegmented(
            styleCard,
            title = AppStrings.str("edge_accent"),
            options = listOf(
                "theme" to AppStrings.str("edge_accent_theme"),
                "red" to AppStrings.str("edge_accent_red"),
                "white" to AppStrings.str("edge_accent_white"),
                "yellow" to AppStrings.str("edge_accent_yellow")
            ),
            selectedId = config.pillAccentMode
        ) { config.pillAccentMode = it }
        styleCard.addView(NothingTheme.divider(this))
        addPillSegmented(
            styleCard,
            title = AppStrings.str("edge_card_style"),
            options = listOf(
                "filled" to AppStrings.str("edge_style_filled"),
                "stroke" to AppStrings.str("edge_style_stroke"),
                "transparent" to AppStrings.str("edge_style_transparent")
            ),
            selectedId = config.pillCardStyle
        ) { config.pillCardStyle = it }
        styleCard.addView(NothingTheme.divider(this))
        addPillSlider(
            styleCard,
            AppStrings.str("overlay_duration"),
            300,
            4000,
            50,
            config.hudDurationMs.toInt(),
            "мс"
        ) { config.hudDurationMs = it.toLong() }
        body.addView(styleCard)

        scroll.addView(body)
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxSheetH - dp(150)
        )
        sheet.addView(scroll)

        val testBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                if (Settings.canDrawOverlays(this@OverlayActivity)) {
                    config.hudStyle = HudStyle.PILL
                    refreshStyleCards()
                    HudOverlay(this@OverlayActivity).show(
                        AppStrings.actionLabel(ActionType.FLASHLIGHT),
                        iconRes = R.drawable.ic_act_flashlight
                    )
                } else {
                    Toast.makeText(this@OverlayActivity, AppStrings.str("overlay_need_perm"), Toast.LENGTH_SHORT).show()
                }
            }
            addView(TextView(this@OverlayActivity).apply {
                text = AppStrings.str("overlay_test_title").uppercase()
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
            })
        }
        sheet.addView(testBtn)

        sheet.visibility = View.INVISIBLE
        dlg.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dlg.window)
        dlg.show()
        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(560).toFloat()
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

    private fun showEdgeCardSettingsSheet() {
        val liveOverlay = HudOverlay(this)
        val dlg = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val rootContainer = FrameLayout(this)
        val scrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(scrim)

        val maxSheetH = (resources.displayMetrics.heightPixels * 0.80f).toInt()
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(22))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(NothingTheme.bgInt)
            }
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootContainer.addView(sheet)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            sheet.setPadding(dp(18), dp(16), dp(18), dp(22) + bars.bottom)
            insets
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            liveOverlay.dismissPreview()
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(560).toFloat()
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
                .withEndAction { dlg.dismiss() }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dlg.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        val dragZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(this).apply {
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
        dragZone.addView(TextView(this).apply {
            text = AppStrings.str("overlay_style_edge").uppercase()
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            setPadding(dp(4), 0, dp(4), dp(12))
        })
        sheet.addView(dragZone)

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

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                height = minOf(maxSheetH - dp(140), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun addSegmentedRow(
            parent: LinearLayout,
            title: String,
            options: List<Pair<String, String>>,
            selectedId: String,
            onSelect: (String) -> Unit
        ) {
            parent.addView(
                NothingTheme.segmentedControl(this, title, listOf(options), selectedId) { id ->
                    onSelect(id)
                    refreshEdgePreview?.invoke()
                    liveOverlay.showOrUpdateEdgePreview(R.drawable.ic_act_flashlight)
                }
            )
        }

        fun addSliderRow(
            parent: LinearLayout,
            title: String,
            minVal: Int,
            maxVal: Int,
            step: Int,
            currentVal: Int,
            unit: String,
            onChange: (Int) -> Unit
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(TextView(this).apply {
                text = title
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = NothingTheme.ntypeRegular
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            var liveVal = currentVal
            val valTv = TextView(this).apply {
                text = "$currentVal $unit"
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ndot
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 10)
                clipToOutline = true
                isClickable = true
                isFocusable = true
            }
            header.addView(valTv)
            row.addView(header)

            val seek = android.widget.SeekBar(this).apply {
                max = (maxVal - minVal) / step
                progress = ((currentVal - minVal) / step).coerceIn(0, max)
                setPadding(0, dp(10), 0, dp(2))
                NothingTheme.styleSeekBar(this)
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                        val v = minVal + p * step
                        liveVal = v
                        valTv.text = "$v $unit"
                        onChange(v)
                        refreshEdgePreview?.invoke()
                        if (fromUser) {
                            liveOverlay.showOrUpdateEdgePreview(R.drawable.ic_act_flashlight)
                        }
                    }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
                })
            }
            valTv.setOnClickListener {
                showNumberInputDialog(
                    title = title,
                    minVal = minVal,
                    maxVal = maxVal,
                    unit = unit,
                    currentVal = liveVal
                ) { v ->
                    liveVal = v
                    seek.progress = ((v - minVal) / step).coerceIn(0, seek.max)
                    valTv.text = "$v $unit"
                    onChange(v)
                    refreshEdgePreview?.invoke()
                    liveOverlay.showOrUpdateEdgePreview(R.drawable.ic_act_flashlight)
                }
            }
            row.addView(seek)
            parent.addView(row)
        }

        // Card 1: Position & Dimensions
        val posCard = NothingTheme.settingsGroupCard(this)
        addSegmentedRow(
            posCard,
            title = AppStrings.str("edge_side"),
            options = listOf("left" to AppStrings.str("edge_left"), "right" to AppStrings.str("edge_right")),
            selectedId = if (config.edgeSideRight) "right" else "left"
        ) { config.edgeSideRight = (it == "right") }
        posCard.addView(NothingTheme.divider(this))
        addSliderRow(posCard, AppStrings.str("edge_pos_y"), 10, 90, 1, config.edgePositionY, "%") { config.edgePositionY = it }
        posCard.addView(NothingTheme.divider(this))
        addSliderRow(posCard, AppStrings.str("edge_dist_x"), 0, 32, 1, config.edgeDistanceX, "dp") { config.edgeDistanceX = it }
        posCard.addView(NothingTheme.divider(this))
        addSliderRow(posCard, AppStrings.str("edge_width"), 32, 96, 1, config.edgeWidthDp, "dp") { config.edgeWidthDp = it }
        posCard.addView(NothingTheme.divider(this))
        addSliderRow(posCard, AppStrings.str("edge_height"), 48, 160, 1, config.edgeHeightDp, "dp") { config.edgeHeightDp = it }
        posCard.addView(NothingTheme.divider(this))
        addSliderRow(posCard, AppStrings.str("edge_corner"), 4, 40, 1, config.edgeCornerDp, "dp") { config.edgeCornerDp = it }
        body.addView(posCard)

        // Card 2: Glow, Accent, Style, Duration
        val styleCard = NothingTheme.settingsGroupCard(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        styleCard.addView(
            NothingTheme.switchPreferenceRow(
                this,
                title = AppStrings.str("overlay_blur_title"),
                summary = AppStrings.str("overlay_blur_sub"),
                checked = config.edgeBlurEnabled
            ) { checked ->
                config.edgeBlurEnabled = checked
                refreshEdgePreview?.invoke()
                liveOverlay.showOrUpdateEdgePreview(R.drawable.ic_act_flashlight)
            }
        )
        styleCard.addView(NothingTheme.divider(this))
        styleCard.addView(
            NothingTheme.switchPreferenceRow(
                this,
                title = AppStrings.str("edge_glow"),
                summary = "",
                checked = config.edgeGlowEnabled
            ) { checked ->
                config.edgeGlowEnabled = checked
                refreshEdgePreview?.invoke()
                liveOverlay.showOrUpdateEdgePreview(R.drawable.ic_act_flashlight)
            }
        )
        styleCard.addView(NothingTheme.divider(this))
        addSegmentedRow(
            styleCard,
            title = AppStrings.str("edge_accent"),
            options = listOf(
                "theme" to AppStrings.str("edge_accent_theme"),
                "red" to AppStrings.str("edge_accent_red"),
                "white" to AppStrings.str("edge_accent_white"),
                "yellow" to AppStrings.str("edge_accent_yellow")
            ),
            selectedId = config.edgeAccentMode
        ) { config.edgeAccentMode = it }
        styleCard.addView(NothingTheme.divider(this))
        addSegmentedRow(
            styleCard,
            title = AppStrings.str("edge_card_style"),
            options = listOf(
                "filled" to AppStrings.str("edge_style_filled"),
                "stroke" to AppStrings.str("edge_style_stroke"),
                "transparent" to AppStrings.str("edge_style_transparent")
            ),
            selectedId = config.edgeCardStyle
        ) { config.edgeCardStyle = it }
        styleCard.addView(NothingTheme.divider(this))
        addSliderRow(
            styleCard,
            AppStrings.str("edge_hold"),
            300,
            3000,
            50,
            config.edgeDurationMs.toInt(),
            "мс"
        ) { config.edgeDurationMs = it.toLong() }
        body.addView(styleCard)

        scroll.addView(body)
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxSheetH - dp(150)
        )
        sheet.addView(scroll)

        val testBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                if (Settings.canDrawOverlays(this@OverlayActivity)) {
                    val prevStyle = config.hudStyle
                    config.hudStyle = HudStyle.EDGE_CARD
                    refreshStyleCards()
                    HudOverlay(this@OverlayActivity).show(
                        AppStrings.actionLabel(ActionType.FLASHLIGHT),
                        iconRes = R.drawable.ic_act_flashlight
                    )
                    if (prevStyle != HudStyle.EDGE_CARD) {
                        config.hudStyle = HudStyle.EDGE_CARD
                    }
                } else {
                    Toast.makeText(this@OverlayActivity, AppStrings.str("overlay_need_perm"), Toast.LENGTH_SHORT).show()
                }
            }
            addView(TextView(this@OverlayActivity).apply {
                text = AppStrings.str("overlay_test_title").uppercase()
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
            })
        }
        sheet.addView(testBtn)

        sheet.visibility = View.INVISIBLE
        dlg.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dlg.window)
        dlg.show()
        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(560).toFloat()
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

    private fun openExtraStyleSettingsSheet(style: HudStyle) {
        val titleKey = when (style) {
            HudStyle.KEY_PULSE -> "overlay_style_pulse"
            HudStyle.CORNER_CHIP -> "overlay_style_chip"
            HudStyle.EDGE_GLOW -> "overlay_style_glow"
            else -> "overlay_style_settings"
        }
        val liveOverlay = HudOverlay(this)
        fun triggerPreview() {
            if (Settings.canDrawOverlays(this@OverlayActivity)) {
                config.hudStyle = style
                refreshStyleCards()
                liveOverlay.show(
                    AppStrings.actionLabel(ActionType.FLASHLIGHT),
                    iconRes = R.drawable.ic_act_flashlight
                )
            }
        }
        val dlg = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val rootContainer = FrameLayout(this)
        val scrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(scrim)

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(22))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(NothingTheme.bgInt)
            }
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootContainer.addView(sheet)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            sheet.setPadding(dp(18), dp(16), dp(18), dp(22) + bars.bottom)
            insets
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            liveOverlay.dismissPreview()
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(460).toFloat()
            scrim.animate().alpha(0f).setDuration(200L).setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f)).start()
            sheet.animate()
                .translationY(h)
                .withLayer()
                .setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction { dlg.dismiss() }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dlg.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        val dragZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(this).apply {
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
        dragZone.addView(TextView(this).apply {
            text = AppStrings.str(titleKey).uppercase()
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            setPadding(dp(4), 0, dp(4), dp(14))
        })
        sheet.addView(dragZone)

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

        val card = NothingTheme.settingsGroupCard(this)

        fun addBlurRow(checked: Boolean, onChange: (Boolean) -> Unit) {
            card.addView(
                NothingTheme.switchPreferenceRow(
                    this,
                    title = AppStrings.str("overlay_blur_title"),
                    summary = AppStrings.str("overlay_blur_sub"),
                    checked = checked
                ) {
                    onChange(it)
                    triggerPreview()
                }
            )
            card.addView(NothingTheme.divider(this))
        }

        fun addExtraSlider(title: String, minVal: Int, maxVal: Int, step: Int, currentVal: Int, unit: String, onChange: (Int) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(TextView(this).apply {
                text = title
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = NothingTheme.ntypeRegular
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            var liveVal = currentVal
            val valTv = TextView(this).apply {
                text = "$currentVal $unit"
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ndot
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 10)
                clipToOutline = true
                isClickable = true
                isFocusable = true
            }
            header.addView(valTv)
            row.addView(header)

            val seek = android.widget.SeekBar(this).apply {
                max = (maxVal - minVal) / step
                progress = ((currentVal - minVal) / step).coerceIn(0, max)
                setPadding(0, dp(10), 0, dp(2))
                NothingTheme.styleSeekBar(this)
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                        val v = minVal + p * step
                        liveVal = v
                        valTv.text = "$v $unit"
                        onChange(v)
                    }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {
                        triggerPreview()
                    }
                })
            }
            valTv.setOnClickListener {
                showNumberInputDialog(title, minVal, maxVal, unit, liveVal) { v ->
                    liveVal = v
                    seek.progress = ((v - minVal) / step).coerceIn(0, seek.max)
                    valTv.text = "$v $unit"
                    onChange(v)
                    triggerPreview()
                }
            }
            row.addView(seek)
            card.addView(row)
        }

        fun addExtraSegmented(title: String, options: List<Pair<String, String>>, selectedId: String, onSelect: (String) -> Unit) {
            card.addView(
                NothingTheme.segmentedControl(this, title, listOf(options), selectedId, textSizeSp = 12f) { id ->
                    onSelect(id)
                    triggerPreview()
                }
            )
        }

        when (style) {
            HudStyle.CORNER_CHIP -> {
                val cornerRows = listOf(
                    listOf("top_left" to AppStrings.str("corner_tl"), "top_right" to AppStrings.str("corner_tr")),
                    listOf("bottom_left" to AppStrings.str("corner_bl"), "bottom_right" to AppStrings.str("corner_br"))
                )
                card.addView(
                    NothingTheme.segmentedControl(this, AppStrings.str("corner_side"), cornerRows, config.cornerChipCorner) { id ->
                        config.cornerChipCorner = id
                        refreshChipPreview?.invoke()
                        triggerPreview()
                    }
                )
                card.addView(NothingTheme.divider(this))
                addBlurRow(config.cornerChipBlurEnabled) {
                    config.cornerChipBlurEnabled = it
                    refreshChipPreview?.invoke()
                }
                addExtraSegmented(
                    AppStrings.str("edge_accent"),
                    listOf(
                        "theme" to AppStrings.str("edge_accent_theme"),
                        "red" to AppStrings.str("edge_accent_red"),
                        "white" to AppStrings.str("edge_accent_white"),
                        "yellow" to AppStrings.str("edge_accent_yellow")
                    ),
                    config.cornerChipAccentMode
                ) {
                    config.cornerChipAccentMode = it
                    refreshChipPreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSegmented(
                    AppStrings.str("edge_card_style"),
                    listOf(
                        "filled" to AppStrings.str("edge_style_filled"),
                        "stroke" to AppStrings.str("edge_style_stroke"),
                        "transparent" to AppStrings.str("edge_style_transparent")
                    ),
                    config.cornerChipCardStyle
                ) {
                    config.cornerChipCardStyle = it
                    refreshChipPreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSlider(AppStrings.str("overlay_duration"), 400, 4000, 50, config.cornerChipDurationMs.toInt(), "мс") {
                    config.cornerChipDurationMs = it.toLong()
                }
            }
            HudStyle.KEY_PULSE -> {
                addExtraSegmented(
                    AppStrings.str("edge_side"),
                    listOf("left" to AppStrings.str("edge_left"), "right" to AppStrings.str("edge_right")),
                    if (config.keyPulseRight) "right" else "left"
                ) {
                    config.keyPulseRight = (it == "right")
                    refreshPulsePreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSlider(AppStrings.str("edge_pos_y"), 10, 90, 1, config.keyPulsePosY, "%") {
                    config.keyPulsePosY = it
                    refreshPulsePreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSlider(AppStrings.str("edge_height"), 28, 160, 1, config.keyPulseHeightDp, "dp") {
                    config.keyPulseHeightDp = it
                    refreshPulsePreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSegmented(
                    AppStrings.str("edge_accent"),
                    listOf(
                        "theme" to AppStrings.str("edge_accent_theme"),
                        "red" to AppStrings.str("edge_accent_red"),
                        "white" to AppStrings.str("edge_accent_white"),
                        "yellow" to AppStrings.str("edge_accent_yellow")
                    ),
                    config.keyPulseAccentMode
                ) {
                    config.keyPulseAccentMode = it
                    refreshPulsePreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSlider(AppStrings.str("edge_hold"), 250, 2000, 50, config.keyPulseDurationMs.toInt(), "мс") {
                    config.keyPulseDurationMs = it.toLong()
                }
            }
            HudStyle.EDGE_GLOW -> {
                addExtraSegmented(
                    AppStrings.str("glow_sides"),
                    listOf(
                        "left" to AppStrings.str("edge_left"),
                        "right" to AppStrings.str("edge_right"),
                        "both" to AppStrings.str("glow_both"),
                        "all" to AppStrings.str("glow_all")
                    ),
                    config.edgeGlowSide
                ) {
                    config.edgeGlowSide = it
                    refreshGlowPreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSlider(AppStrings.str("glow_thickness"), 8, 56, 1, config.edgeGlowThicknessDp, "dp") {
                    config.edgeGlowThicknessDp = it
                    refreshGlowPreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSegmented(
                    AppStrings.str("edge_accent"),
                    listOf(
                        "theme" to AppStrings.str("edge_accent_theme"),
                        "red" to AppStrings.str("edge_accent_red"),
                        "white" to AppStrings.str("edge_accent_white"),
                        "yellow" to AppStrings.str("edge_accent_yellow")
                    ),
                    config.edgeGlowAccentMode
                ) {
                    config.edgeGlowAccentMode = it
                    refreshGlowPreview?.invoke()
                }
                card.addView(NothingTheme.divider(this))
                addExtraSlider(AppStrings.str("edge_hold"), 250, 2500, 50, config.edgeGlowDurationMs.toInt(), "мс") {
                    config.edgeGlowDurationMs = it.toLong()
                }
            }
            else -> {}
        }

        sheet.addView(card)

        val testBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                if (Settings.canDrawOverlays(this@OverlayActivity)) {
                    config.hudStyle = style
                    refreshStyleCards()
                    HudOverlay(this@OverlayActivity).show(
                        AppStrings.actionLabel(ActionType.FLASHLIGHT),
                        iconRes = R.drawable.ic_act_flashlight
                    )
                } else {
                    Toast.makeText(this@OverlayActivity, AppStrings.str("overlay_need_perm"), Toast.LENGTH_SHORT).show()
                }
            }
            addView(TextView(this@OverlayActivity).apply {
                text = AppStrings.str("overlay_test_title").uppercase()
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
            })
        }
        sheet.addView(testBtn)

        sheet.visibility = View.INVISIBLE
        dlg.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dlg.window)
        dlg.show()
        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(460).toFloat()
            sheet.translationY = h
            sheet.visibility = View.VISIBLE
            scrim.animate().alpha(1f).setDuration(250L).setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f)).start()
            sheet.animate().translationY(0f).withLayer().setDuration(250L).setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f)).start()
        }
    }

    private fun buildGlassSummary(): String {
        val tintLabel = if (config.glassTintMode == GlassStyleHelper.TINT_MATERIAL) {
            AppStrings.str("glass_tint_material")
        } else {
            AppStrings.str("glass_tint_nothing")
        }
        val base = "$tintLabel • ${config.glassBlurPct}% / ${config.glassOpacityPct}%"
        return if (config.glassSyncNothingLayer) "$base • NothingLayer" else base
    }

    private fun refreshGlassSummary() {
        if (::glassRow.isInitialized) {
            glassRow.summaryView.text = buildGlassSummary()
        }
    }

    private fun refreshAllGlassMockups() {
        refreshPillPreview?.invoke()
        refreshEdgePreview?.invoke()
        refreshChipPreview?.invoke()
    }

    private fun showGlassSettingsSheet() {
        val liveOverlay = HudOverlay(this)
        val dlg = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val rootContainer = FrameLayout(this)
        val scrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(scrim)

        val maxSheetH = (resources.displayMetrics.heightPixels * 0.80f).toInt()
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(22))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(NothingTheme.bgInt)
            }
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootContainer.addView(sheet)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            sheet.setPadding(dp(18), dp(16), dp(18), dp(22) + bars.bottom)
            insets
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            liveOverlay.dismissPreview()
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(560).toFloat()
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
                .withEndAction { dlg.dismiss() }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dlg.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        val dragZone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(this).apply {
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
        dragZone.addView(TextView(this).apply {
            text = AppStrings.str("glass_sheet_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            setPadding(dp(4), 0, dp(4), dp(12))
        })
        sheet.addView(dragZone)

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

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val uiRefreshers = mutableListOf<() -> Unit>()
        fun triggerGlassPreview() {
            refreshGlassSummary()
            refreshAllGlassMockups()
            if (Settings.canDrawOverlays(this@OverlayActivity)) {
                liveOverlay.showOrUpdateGlassPreview(
                    AppStrings.actionLabel(ActionType.FLASHLIGHT),
                    R.drawable.ic_act_flashlight
                )
            }
        }

        fun styleChipButton(tv: TextView, active: Boolean) {
            tv.gravity = Gravity.CENTER
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            tv.typeface = if (active) NothingTheme.ndot else NothingTheme.ntypeHeadline
            tv.setTextColor(if (active) NothingTheme.accentInt else NothingTheme.textPrimaryInt)
            val bg = if (active) NothingTheme.selectedCardInt else NothingTheme.surfaceAltInt
            val stroke = if (active) NothingTheme.accentInt else NothingTheme.borderInt
            tv.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(bg)
                setStroke(dp(1), stroke)
            }
            tv.clipToOutline = true
        }

        // Card 1: Glass Tint Mode (Nothing / Material You)
        val tintCard = NothingTheme.settingsGroupCard(this).apply {
            setPadding(dp(18), dp(14), dp(18), dp(16))
        }
        tintCard.addView(TextView(this).apply {
            text = AppStrings.str("glass_tint_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = NothingTheme.ntypeHeadline
            setPadding(0, 0, 0, dp(10))
        })
        val tintRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnTintNothing = TextView(this).apply {
            text = AppStrings.str("glass_tint_nothing")
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(8) }
        }
        val btnTintMaterial = TextView(this).apply {
            text = AppStrings.str("glass_tint_material")
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
        }
        val refreshTint = {
            val isMat = config.glassTintMode == GlassStyleHelper.TINT_MATERIAL
            styleChipButton(btnTintNothing, !isMat)
            styleChipButton(btnTintMaterial, isMat)
        }
        btnTintNothing.setOnClickListener {
            config.glassTintMode = GlassStyleHelper.TINT_NOTHING
            config.glassSyncNothingLayer = false
            uiRefreshers.forEach { it() }
            triggerGlassPreview()
        }
        btnTintMaterial.setOnClickListener {
            config.glassTintMode = GlassStyleHelper.TINT_MATERIAL
            config.glassSyncNothingLayer = false
            uiRefreshers.forEach { it() }
            triggerGlassPreview()
        }
        tintRow.addView(btnTintNothing)
        tintRow.addView(btnTintMaterial)
        tintCard.addView(tintRow)
        uiRefreshers.add(refreshTint)
        body.addView(tintCard)

        // Card 2: Presets (Clear, Balanced, Frosted, Ultra + Sync with NothingLayer)
        val presetsCard = NothingTheme.settingsGroupCard(this).apply {
            setPadding(dp(18), dp(14), dp(18), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        presetsCard.addView(TextView(this).apply {
            text = AppStrings.str("glass_presets_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = NothingTheme.ntypeHeadline
            setPadding(0, 0, 0, dp(10))
        })

        val presetScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val presetChips = mutableListOf<Pair<GlassStyleHelper.GlassPreset, TextView>>()
        GlassStyleHelper.BUILT_IN_PRESETS.forEachIndexed { idx, preset ->
            val chip = TextView(this).apply {
                text = "${AppStrings.str(preset.nameKey)}  ${preset.blurPct}/${preset.opacityPct}"
                setPadding(dp(14), 0, dp(14), 0)
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(36)
                ).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    config.glassBlurPct = preset.blurPct
                    config.glassOpacityPct = preset.opacityPct
                    config.glassSyncNothingLayer = false
                    uiRefreshers.forEach { it() }
                    triggerGlassPreview()
                }
            }
            presetRow.addView(chip)
            presetChips.add(preset to chip)
        }
        presetScroll.addView(presetRow)
        presetsCard.addView(presetScroll)

        // Dedicated preset button: Sync with NothingLayer
        val syncBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val syncDot = View(this).apply {
            val s = dp(8)
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = dp(8) }
        }
        val syncText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ntypeHeadline
        }
        syncBtn.addView(syncDot)
        syncBtn.addView(syncText)
        presetsCard.addView(syncBtn)

        val refreshPresets = {
            val isSynced = config.glassSyncNothingLayer
            presetChips.forEach { (preset, chip) ->
                val active = !isSynced &&
                    config.glassBlurPct == preset.blurPct &&
                    config.glassOpacityPct == preset.opacityPct
                styleChipButton(chip, active)
            }
            syncDot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isSynced) Color.parseColor(NothingTheme.ACCENT_GREEN) else NothingTheme.accentInt)
            }
            syncText.text = AppStrings.str(if (isSynced) "glass_sync_nl_active" else "glass_sync_nl")
            syncText.setTextColor(if (isSynced) NothingTheme.accentInt else NothingTheme.textPrimaryInt)
            syncBtn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(if (isSynced) NothingTheme.selectedCardInt else NothingTheme.surfaceAltInt)
                setStroke(dp(1), if (isSynced) NothingTheme.accentInt else NothingTheme.borderInt)
            }
            syncBtn.clipToOutline = true
        }
        syncBtn.setOnClickListener {
            syncBtn.isEnabled = false
            AppExecutors.io.execute {
                val result = GlassStyleHelper.syncFromNothingLayer(applicationContext)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    syncBtn.isEnabled = true
                    when (result) {
                        is GlassStyleHelper.SyncResult.Success -> {
                            uiRefreshers.forEach { it() }
                            triggerGlassPreview()
                            Toast.makeText(
                                this@OverlayActivity,
                                AppStrings.str("glass_sync_nl_ok", result.values.blurPct, result.values.opacityPct),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        GlassStyleHelper.SyncResult.NotInstalled -> {
                            Toast.makeText(
                                this@OverlayActivity,
                                AppStrings.str("glass_sync_nl_not_installed"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        GlassStyleHelper.SyncResult.AccessDenied -> {
                            Toast.makeText(
                                this@OverlayActivity,
                                AppStrings.str("glass_sync_nl_err"),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        }
        uiRefreshers.add(refreshPresets)
        body.addView(presetsCard)

        // Card 3: Blur %, Opacity %, Glass Border
        val paramsCard = NothingTheme.settingsGroupCard(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        fun addGlassSlider(
            title: String,
            getVal: () -> Int,
            setVal: (Int) -> Unit
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(TextView(this).apply {
                text = title
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = NothingTheme.ntypeRegular
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val valTv = TextView(this).apply {
                text = "${getVal()}%"
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ndot
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceAltInt, 10)
                clipToOutline = true
                isClickable = true
                isFocusable = true
            }
            header.addView(valTv)
            row.addView(header)

            var programmatic = false
            val seek = android.widget.SeekBar(this).apply {
                max = 100
                progress = getVal().coerceIn(0, 100)
                setPadding(0, dp(10), 0, dp(2))
                NothingTheme.styleSeekBar(this)
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                        valTv.text = "$p%"
                        if (!programmatic && fromUser) {
                            setVal(p)
                            config.glassSyncNothingLayer = false
                            refreshPresets()
                            triggerGlassPreview()
                        }
                    }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
                })
            }
            valTv.setOnClickListener {
                showNumberInputDialog(title, 0, 100, "%", getVal()) { v ->
                    setVal(v)
                    config.glassSyncNothingLayer = false
                    uiRefreshers.forEach { it() }
                    triggerGlassPreview()
                }
            }
            uiRefreshers.add {
                val cur = getVal().coerceIn(0, 100)
                programmatic = true
                seek.progress = cur
                valTv.text = "$cur%"
                programmatic = false
            }
            row.addView(seek)
            paramsCard.addView(row)
        }

        addGlassSlider(
            AppStrings.str("glass_blur_lbl"),
            getVal = { config.glassBlurPct },
            setVal = { config.glassBlurPct = it }
        )
        paramsCard.addView(NothingTheme.divider(this))
        addGlassSlider(
            AppStrings.str("glass_opacity_lbl"),
            getVal = { config.glassOpacityPct },
            setVal = { config.glassOpacityPct = it }
        )
        paramsCard.addView(NothingTheme.divider(this))

        // Border switch row with programmatic sync support
        var syncingBorder = false
        val borderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceInt)
            isClickable = true
            isFocusable = true
        }
        val borderTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        }
        borderTextCol.addView(TextView(this).apply {
            text = AppStrings.str("glass_border_lbl")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = NothingTheme.ntypeRegular
        })
        borderTextCol.addView(TextView(this).apply {
            text = AppStrings.str("glass_border_sub")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        })
        borderRow.addView(borderTextCol)
        val borderSwitch = NothingTheme.nothingSwitch(this, config.glassBorderEnabled)
        borderSwitch.setOnCheckedChangeListener { _, checked ->
            if (syncingBorder) return@setOnCheckedChangeListener
            config.glassBorderEnabled = checked
            config.glassSyncNothingLayer = false
            refreshPresets()
            triggerGlassPreview()
        }
        borderRow.setOnClickListener { borderSwitch.toggle() }
        borderRow.addView(borderSwitch)
        paramsCard.addView(borderRow)
        uiRefreshers.add {
            syncingBorder = true
            borderSwitch.isChecked = config.glassBorderEnabled
            syncingBorder = false
        }

        body.addView(paramsCard)
        uiRefreshers.forEach { it() }

        scroll.addView(body)
        scroll.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxSheetH - dp(156)
        )
        sheet.addView(scroll)

        // Bottom actions: Reset + Preview
        val footerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val resetBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                config.glassTintMode = GlassStyleHelper.TINT_NOTHING
                config.glassBlurPct = GlassStyleHelper.DEFAULT_BLUR_PCT
                config.glassOpacityPct = GlassStyleHelper.DEFAULT_OPACITY_PCT
                config.glassBorderEnabled = GlassStyleHelper.DEFAULT_BORDER
                config.glassSyncNothingLayer = false
                uiRefreshers.forEach { it() }
                triggerGlassPreview()
                Toast.makeText(this@OverlayActivity, AppStrings.str("glass_reset_ok"), Toast.LENGTH_SHORT).show()
            }
            addView(TextView(this@OverlayActivity).apply {
                text = AppStrings.str("glass_reset_btn")
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
            })
        }
        val testBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = NothingTheme.rippleBg(this@OverlayActivity, NothingTheme.surfaceInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
            setOnClickListener {
                if (Settings.canDrawOverlays(this@OverlayActivity)) {
                    liveOverlay.showOrUpdateGlassPreview(
                        AppStrings.actionLabel(ActionType.FLASHLIGHT),
                        R.drawable.ic_act_flashlight
                    )
                } else {
                    Toast.makeText(this@OverlayActivity, AppStrings.str("overlay_need_perm"), Toast.LENGTH_SHORT).show()
                }
            }
            addView(TextView(this@OverlayActivity).apply {
                text = AppStrings.str("overlay_test_title").uppercase()
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
            })
        }
        footerRow.addView(resetBtn)
        footerRow.addView(testBtn)
        sheet.addView(footerRow)

        sheet.visibility = View.INVISIBLE
        dlg.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dlg.window)
        dlg.show()
        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(560).toFloat()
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

    private fun showNumberInputDialog(
        title: String,
        minVal: Int,
        maxVal: Int,
        unit: String,
        currentVal: Int,
        onApply: (Int) -> Unit
    ) {
        NothingTheme.showNumberInputDialog(this, title, minVal, maxVal, unit, currentVal, onApply)
    }

    private fun refreshPermStatus() {
        val ok = Settings.canDrawOverlays(this)
        permRow.summaryView.text = AppStrings.str(if (ok) "yes_ok" else "no")
        permRow.summaryView.setTextColor(
            Color.parseColor(if (ok) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_RED)
        )
    }

    private fun dp(value: Int): Int = NothingTheme.dp(this, value)
}
