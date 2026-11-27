package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import com.nothing.essentialremapper.service.RootInputService
import java.util.concurrent.Executors

/**
 * Sub-screen for gesture timings, lock-screen root listener, haptics, and key calibration.
 */
class BehaviourActivity : Activity() {

    private lateinit var config: ConfigStore
    private lateinit var calibrateRow: NothingTheme.PreferenceRowRefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NothingTheme.initFonts(this)
        config = ConfigStore(this)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        if (NothingTheme.syncThemeOnResume(this)) return
        refreshKeyInfo()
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
            setOnClickListener { NothingTheme.finishWithSlide(this@BehaviourActivity) }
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
            text = AppStrings.str("beh_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeHeadline
            setPadding(dp(4), dp(4), dp(4), 0)
        })
        root.addView(TextView(this).apply {
            text = AppStrings.str("beh_sec_timings")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.08f
            setPadding(dp(4), dp(4), dp(4), dp(18))
        })

        // Timings & switches card
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("beh_sec_timings")))
        val behaviorCard = NothingTheme.settingsGroupCard(this)

        behaviorCard.addView(
            sliderBlock(
                title = AppStrings.str("beh_long_press"),
                initialValue = config.longPressDelayMs,
                min = 200L,
                max = 1200L
            ) { ms -> config.longPressDelayMs = ms }
        )
        behaviorCard.addView(NothingTheme.divider(this))

        behaviorCard.addView(
            sliderBlock(
                title = AppStrings.str("beh_multi_click"),
                initialValue = config.multiClickWindowMs,
                min = 180L,
                max = 700L
            ) { ms -> config.multiClickWindowMs = ms }
        )
        behaviorCard.addView(NothingTheme.divider(this))

        behaviorCard.addView(
            NothingTheme.switchPreferenceRow(
                this,
                title = AppStrings.str("beh_only_unlocked"),
                summary = AppStrings.str("beh_only_unlocked_sub"),
                checked = config.onlyAppsWhenUnlocked
            ) { checked ->
                config.onlyAppsWhenUnlocked = checked
            }
        )
        behaviorCard.addView(NothingTheme.divider(this))

        behaviorCard.addView(
            NothingTheme.switchPreferenceRow(
                this,
                title = AppStrings.str("beh_haptic"),
                summary = AppStrings.str("beh_haptic_sub"),
                checked = config.hapticEnabled
            ) { checked -> config.hapticEnabled = checked }
        )
        root.addView(behaviorCard)

        // Calibration & test card
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("beh_sec_key")))
        val diagCard = NothingTheme.settingsGroupCard(this)

        calibrateRow = NothingTheme.preferenceRow(this, AppStrings.str("settings_cal_title"), "") {
            startKeyCalibration()
        }
        diagCard.addView(calibrateRow.container)
        diagCard.addView(NothingTheme.divider(this))

        val testCtsRow = NothingTheme.preferenceRow(
            this,
            AppStrings.str("settings_cts_title"),
            AppStrings.str("settings_cts_sub")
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
        diagCard.addView(testCtsRow.container)
        root.addView(diagCard)

        NothingTheme.animateEntrance(root)
        return scroll
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        NothingTheme.finishWithSlide(this)
    }

    private fun sliderBlock(
        title: String,
        initialValue: Long,
        min: Long,
        max: Long,
        onValue: (Long) -> Unit
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(this).apply {
            text = title
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = NothingTheme.ntypeRegular
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueView = TextView(this).apply {
            text = "$initialValue мс"
            setTextColor(NothingTheme.accentInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ndot
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = NothingTheme.rippleBg(this@BehaviourActivity, NothingTheme.surfaceAltInt, 10)
            clipToOutline = true
            isClickable = true
            isFocusable = true
        }
        header.addView(titleView)
        header.addView(valueView)
        box.addView(header)

        val seek = SeekBar(this).apply {
            this.max = (max - min).toInt()
            this.progress = (initialValue - min).toInt()
            setPadding(0, dp(10), 0, dp(2))
            NothingTheme.styleSeekBar(this)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    valueView.text = "$v мс"
                    onValue(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        valueView.setOnClickListener {
            val currentVal = min + seek.progress
            NothingTheme.showNumberInputDialog(
                activity = this,
                title = title,
                minVal = min.toInt(),
                maxVal = max.toInt(),
                unit = "мс",
                currentVal = currentVal.toInt()
            ) { v ->
                val clamped = v.toLong().coerceIn(min, max)
                seek.progress = (clamped - min).toInt()
                valueView.text = "$clamped мс"
                onValue(clamped)
            }
        }
        box.addView(seek)
        return box
    }

    private fun refreshKeyInfo() {
        calibrateRow.summaryView.text =
            "keyCode=${config.keyCode} • scanCode=${config.scanCode} (0x${config.scanCode.toString(16)})"
    }

    private fun syncRootServiceState(notifyIfNoRoot: Boolean = false) {
        val intent = Intent(this, RootInputService::class.java)
        if (!config.rootScreenOffEnabled) {
            stopService(intent)
            return
        }
        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val hasRoot = PrivilegeManager.hasRoot(forceRefresh = true)
            runOnUiThread {
                if (hasRoot) {
                    startForegroundService(intent)
                } else {
                    stopService(intent)
                    if (notifyIfNoRoot) toast(AppStrings.str("beh_root_needed"))
                }
            }
        }
    }

    private fun startKeyCalibration() {
        CalibrationSheet.show(this) { refreshKeyInfo() }
    }

    private fun dp(value: Int): Int = NothingTheme.dp(this, value)

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
