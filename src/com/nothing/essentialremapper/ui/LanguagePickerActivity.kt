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
import com.nothing.essentialremapper.model.AppLanguage
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore

/**
 * Dedicated Language Picker screen modeled after ThemePickerActivity,
 * supporting System auto-detect + 11 popular languages.
 */
class LanguagePickerActivity : Activity() {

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
            setOnClickListener { NothingTheme.finishWithSlide(this@LanguagePickerActivity) }
        })
        header.addView(TextView(this).apply {
            text = AppStrings.str("lang_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        })
        root.addView(header)

        val current = config.language
        AppLanguage.entries.forEach { lang ->
            val selected = lang == current
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(16), dp(18), dp(16))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(NothingTheme.surfaceInt)
                    if (selected) {
                        setStroke(dp(2), NothingTheme.accentInt)
                    } else {
                        setStroke(dp(1), NothingTheme.dividerInt)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                setOnClickListener {
                    if (config.language != lang) {
                        config.language = lang
                        AppStrings.sync(this@LanguagePickerActivity)
                        recreate()
                        overridePendingTransition(0, 0)
                    }
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = AppStrings.languageDisplay(lang)
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = NothingTheme.ntypeHeadline
            })
            textCol.addView(TextView(this).apply {
                text = if (lang == AppLanguage.SYSTEM) AppStrings.str("lang_system_sub") else lang.englishName
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = NothingTheme.ntypeRegular
                setPadding(0, dp(2), 0, 0)
            })
            card.addView(textCol)

            if (selected) {
                card.addView(View(this).apply {
                    val size = dp(10)
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(NothingTheme.accentInt)
                    }
                })
            } else {
                card.addView(TextView(this).apply {
                    text = "›"
                    setTextColor(Color.parseColor("#6E6E78"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    typeface = NothingTheme.ntypeRegular
                })
            }

            root.addView(card)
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
