package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import java.util.concurrent.Executors

/**
 * Settings screen modeled after buttonoo's Settings page, tailored to NothingEssentialRemapper.
 */
class SettingsActivity : Activity() {

    private lateinit var config: ConfigStore
    private var appliedTheme = com.nothing.essentialremapper.model.AppThemeMode.DARK
    private var appliedAccent = com.nothing.essentialremapper.model.ThemeAccent.RED
    private var appliedLangCode = "ru"
    private lateinit var themeRow: NothingTheme.PreferenceRowRefs
    private lateinit var langRow: NothingTheme.PreferenceRowRefs
    private lateinit var diagRow: NothingTheme.PreferenceRowRefs
    private lateinit var unlockRow: NothingTheme.PreferenceRowRefs
    private lateinit var calRow: NothingTheme.PreferenceRowRefs
    private var activeDiagRefresher: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NothingTheme.initFonts(this)
        config = ConfigStore(this)
        AppStrings.sync(this)
        appliedTheme = config.themeMode
        appliedAccent = config.themeAccent
        appliedLangCode = AppStrings.activeLangCode
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        AppStrings.sync(this)
        if (NothingTheme.syncThemeOnResume(this)) return
        if (config.themeMode != appliedTheme ||
            config.themeAccent != appliedAccent ||
            AppStrings.activeLangCode != appliedLangCode
        ) {
            recreate()
            return
        }
        refreshSummary()
        activeDiagRefresher?.invoke()
    }

    override fun onDestroy() {
        EssentialAccessibilityService.calibrationListener = null
        super.onDestroy()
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

        // Top back + SETTINGS header (like buttonoo)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(16))
        }
        header.addView(TextView(this).apply {
            text = "‹"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeRegular
            setPadding(dp(4), 0, dp(16), 0)
            setOnClickListener { NothingTheme.finishWithSlide(this@SettingsActivity) }
        })
        header.addView(TextView(this).apply {
            text = AppStrings.str("settings_title").uppercase()
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.08f
        })
        root.addView(header)

        // Section 1: Appearance
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("settings_sec_appearance")))
        val appearanceCard = NothingTheme.settingsGroupCard(this)
        themeRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("theme_row_title"),
            summary = "${AppStrings.themeLabel(config.themeMode)} • ${AppStrings.themeSubtitle(config.themeMode)}",
            showChevron = true
        ) {
            NothingTheme.openWithSlide(this, Intent(this, ThemePickerActivity::class.java))
        }
        appearanceCard.addView(themeRow.container)
        appearanceCard.addView(NothingTheme.divider(this))

        langRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("lang_row_title"),
            summary = AppStrings.languageDisplay(config.language),
            showChevron = true
        ) {
            NothingTheme.openWithSlide(this, Intent(this, LanguagePickerActivity::class.java))
        }
        appearanceCard.addView(langRow.container)
        root.addView(appearanceCard)

        // Section 2: System & Diagnostics
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("settings_sec_system")))
        val sysCard = NothingTheme.settingsGroupCard(this)

        unlockRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("settings_unlock_title"),
            summary = "Root • Shizuku • ADB"
        ) {
            NothingTheme.openWithSlide(this, Intent(this, SystemPrivilegesActivity::class.java))
        }
        sysCard.addView(unlockRow.container)
        sysCard.addView(NothingTheme.divider(this))

        diagRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("settings_diag_title"),
            summary = AppStrings.str("settings_diag_sub")
        ) {
            showDiagnosticsDialog()
        }
        sysCard.addView(diagRow.container)
        sysCard.addView(NothingTheme.divider(this))

        calRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("settings_cal_title"),
            summary = AppStrings.str("settings_cal_sub_empty")
        ) {
            startKeyCalibration()
        }
        sysCard.addView(calRow.container)
        sysCard.addView(NothingTheme.divider(this))

        val testCtsRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("settings_cts_title"),
            summary = AppStrings.str("settings_cts_sub")
        ) {
            com.nothing.essentialremapper.model.AppExecutors.io.execute {
                val res = PrivilegeManager.triggerCircleToSearch(config)
                runOnUiThread {
                    toast(
                        if (res.ok) AppStrings.str("settings_cts_ok", res.output)
                        else AppStrings.str("settings_cts_err", res.output)
                    )
                }
            }
        }
        sysCard.addView(testCtsRow.container)
        root.addView(sysCard)

        // Section 3: About
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("settings_sec_about")))
        val aboutCard = NothingTheme.settingsGroupCard(this)
        val aboutRow = NothingTheme.preferenceRow(
            this,
            title = AppStrings.str("settings_about_title"),
            summary = "v1.0.0"
        ) {
            AboutSheet.show(this)
        }
        aboutCard.addView(aboutRow.container)
        root.addView(aboutCard)

        NothingTheme.animateEntrance(root)
        return scroll
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        NothingTheme.finishWithSlide(this)
    }

    private fun refreshSummary() {
        themeRow.summaryView.text =
            "${AppStrings.themeLabel(config.themeMode)} • ${AppStrings.themeSubtitle(config.themeMode)}"
        langRow.summaryView.text = AppStrings.languageDisplay(config.language)
        val disabled = PrivilegeManager.areEssentialPackagesDisabled(this)
        unlockRow.summaryView.text = if (disabled) {
            AppStrings.str("settings_unlock_sub_disabled")
        } else {
            AppStrings.str("settings_unlock_sub_active")
        }
        calRow.summaryView.text = if (config.scanCode > 0 || config.keyCode >= 0) {
            "keyCode=${if (config.keyCode >= 0) config.keyCode else "—"} • scanCode=${config.scanCode}"
        } else {
            AppStrings.str("settings_cal_sub_empty")
        }
    }

    private fun showDiagnosticsDialog() {
        activeDiagRefresher = DiagnosticsSheet.show(this)
    }

    private fun startKeyCalibration() {
        CalibrationSheet.show(this) { refreshSummary() }
    }

    private fun dp(value: Int): Int = NothingTheme.dp(this, value)

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
