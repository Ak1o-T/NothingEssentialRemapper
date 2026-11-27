package com.nothing.essentialremapper.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.AppThemeMode
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.ThemeAccent

/**
 * Dedicated Theme Picker screen modeled after buttonoo's 3-tab theme selector + 4th "Material"
 * (Material You dynamic system colors) option.
 */
class ThemePickerActivity : Activity() {

    private lateinit var config: ConfigStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NothingTheme.initFonts(this)
        config = ConfigStore(this)
        AppStrings.sync(this)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        NothingTheme.syncThemeOnResume(this)
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(NothingTheme.bgInt)
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(36))
        }
        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            root.setPadding(
                dp(18) + bars.left,
                dp(14) + bars.top,
                dp(18) + bars.right,
                dp(28) + bars.bottom
            )
            insets
        }
        scroll.addView(root)

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(18))
        }
        header.addView(TextView(this).apply {
            text = "‹"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeRegular
            setPadding(dp(4), 0, dp(16), 0)
            setOnClickListener { NothingTheme.finishWithSlide(this@ThemePickerActivity) }
        })
        header.addView(TextView(this).apply {
            text = AppStrings.str("theme_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        })
        root.addView(header)

        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("theme_select_mode")))

        val currentMode = config.themeMode
        AppThemeMode.entries.forEach { mode ->
            val selected = mode == currentMode
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(16), dp(18), dp(16))
                background = NothingTheme.rippleBg(
                    this@ThemePickerActivity,
                    if (selected) NothingTheme.selectedCardInt else NothingTheme.surfaceInt,
                    22
                )
                clipToOutline = true
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (config.themeMode != mode) {
                        config.themeMode = mode
                        NothingTheme.applyTheme(this@ThemePickerActivity)
                        recreate()
                        @Suppress("DEPRECATION")
                        overridePendingTransition(0, 0)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            // Color swatch circle representing each mode
            val swatch = View(this).apply {
                val size = dp(22)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(16) }
                val swatchColor = when (mode) {
                    AppThemeMode.SYSTEM -> Color.parseColor("#6E6E75")
                    AppThemeMode.DARK -> Color.parseColor("#0A0A0C")
                    AppThemeMode.LIGHT -> Color.parseColor("#F2F2F6")
                    AppThemeMode.MATERIAL -> getColor(android.R.color.system_accent1_300)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(swatchColor)
                    setStroke(dp(2), if (selected) NothingTheme.accentInt else NothingTheme.borderInt)
                }
            }
            card.addView(swatch)

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = AppStrings.themeLabel(mode)
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = NothingTheme.ntypeRegular
            })
            col.addView(TextView(this).apply {
                text = AppStrings.themeSubtitle(mode)
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = NothingTheme.ntypeRegular
                setPadding(0, dp(3), 0, 0)
            })
            card.addView(col)

            if (selected) {
                card.addView(View(this).apply {
                    val size = dp(10)
                    layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(8) }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(NothingTheme.accentInt)
                    }
                })
            }
            root.addView(card)
        }

        if (currentMode != AppThemeMode.MATERIAL) {
            root.addView(NothingTheme.sectionHeader(this, AppStrings.str("theme_accent_section")))
            val paletteCard = NothingTheme.settingsGroupCard(this).apply {
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            val currentAccent = config.themeAccent
            val rows = ThemeAccent.entries.chunked(4)
            rows.forEachIndexed { rowIdx, rowItems ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (rowIdx < rows.lastIndex) bottomMargin = dp(12)
                    }
                }
                rowItems.forEach { accent ->
                    val isPicked = accent == currentAccent
                    val swatchHex = if (NothingTheme.isLightTheme) accent.lightHex else accent.darkHex
                    val swatchColor = Color.parseColor(swatchHex)

                    val slot = android.widget.FrameLayout(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            if (config.themeAccent != accent) {
                                config.themeAccent = accent
                                NothingTheme.applyTheme(this@ThemePickerActivity)
                                recreate()
                                @Suppress("DEPRECATION")
                                overridePendingTransition(0, 0)
                            }
                        }
                    }

                    val circle = View(this).apply {
                        val size = dp(34)
                        layoutParams = android.widget.FrameLayout.LayoutParams(size, size, Gravity.CENTER)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(swatchColor)
                            if (isPicked) {
                                setStroke(dp(3), NothingTheme.textPrimaryInt)
                            } else {
                                setStroke(dp(1), NothingTheme.dividerInt)
                            }
                        }
                    }
                    slot.addView(circle)

                    if (isPicked) {
                        val innerDot = View(this).apply {
                            val size = dp(10)
                            layoutParams = android.widget.FrameLayout.LayoutParams(size, size, Gravity.CENTER)
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(
                                    if (accent == ThemeAccent.MONO) {
                                        if (NothingTheme.isLightTheme) Color.WHITE else Color.BLACK
                                    } else {
                                        Color.WHITE
                                    }
                                )
                            }
                        }
                        slot.addView(innerDot)
                    }
                    row.addView(slot)
                }
                paletteCard.addView(row)
            }
            root.addView(paletteCard)
        }

        NothingTheme.animateEntrance(root)
        return scroll
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        NothingTheme.finishWithSlide(this)
    }

    private fun dp(value: Int): Int = NothingTheme.dp(this, value)
}
