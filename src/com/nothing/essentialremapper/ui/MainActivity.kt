package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.nothing.essentialremapper.model.ActionType
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.GestureBinding
import com.nothing.essentialremapper.model.GestureType
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import com.nothing.essentialremapper.service.RootInputService

/**
 * Main screen modeled after buttonoo's clean card-per-item layout combined with Nothing OS styling.
 */
class MainActivity : Activity() {

    private lateinit var config: ConfigStore
    private var appliedTheme = com.nothing.essentialremapper.model.AppThemeMode.DARK
    private var appliedAccent = com.nothing.essentialremapper.model.ThemeAccent.RED
    private var appliedLangCode = "ru"

    private lateinit var reminderScroll: HorizontalScrollView
    private lateinit var reminderRow: LinearLayout
    private lateinit var remapperDot: View
    private lateinit var remapperTitle: TextView
    private lateinit var remapperSub: TextView
    private lateinit var remapperSwitch: Switch

    private lateinit var hudSub: TextView
    private lateinit var behaviourSub: TextView
    private lateinit var perAppSub: TextView
    private lateinit var buttonTabsRow: LinearLayout
    private var selectedButtonId: String = ConfigStore.DEFAULT_BUTTON_ID

    private val gestureBadgeViews = mutableMapOf<GestureType, TextView>()
    private val gestureIconViews = mutableMapOf<GestureType, ImageView>()
    private val gestureTitleViews = mutableMapOf<GestureType, TextView>()
    private val gestureSubViews = mutableMapOf<GestureType, TextView>()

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
        refreshStatus()
        syncRootServiceState()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ActionPickerSheet.REQ_CREATE_SHORTCUT && resultCode == RESULT_OK && data != null) {
            val shortcutIntent = data.getParcelableExtra<Intent>(Intent.EXTRA_SHORTCUT_INTENT)
            val shortcutName = data.getStringExtra(Intent.EXTRA_SHORTCUT_NAME) ?: "Ярлык"
            val cb = ActionPickerSheet.pendingShortcutCallback
            ActionPickerSheet.pendingShortcutCallback = null
            ActionPickerSheet.pendingShortcutGesture = null
            if (shortcutIntent != null && cb != null) {
                cb(
                    GestureBinding(
                        ActionType.APP_SHORTCUT,
                        appPackage = shortcutName,
                        extraData = shortcutIntent.toUri(Intent.URI_INTENT_SCHEME)
                    )
                )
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

        // Top bar: Title
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(2), dp(12))
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "Essential Key"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeHeadline
        })
        titleCol.addView(TextView(this).apply {
            text = "NOTHING OS • REMAPPER"
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.08f
            setPadding(0, dp(2), 0, 0)
        })
        topBar.addView(titleCol)

        val settingsBtn = ImageButton(this).apply {
            val size = dp(42)
            layoutParams = LinearLayout.LayoutParams(size, size)
            setImageResource(com.nothing.essentialremapper.R.drawable.ic_settings)
            setColorFilter(NothingTheme.textPrimaryInt)
            setPadding(dp(9), dp(9), dp(9), dp(9))
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            background = NothingTheme.rippleBg(this@MainActivity, NothingTheme.surfaceInt, 21)
            clipToOutline = true
            contentDescription = AppStrings.str("main_settings_cd")
            setOnClickListener {
                NothingTheme.openWithSlide(
                    this@MainActivity,
                    Intent(this@MainActivity, SettingsActivity::class.java)
                )
            }
        }
        topBar.addView(settingsBtn)
        root.addView(topBar)

        // Top reminder pills bar (buttonoo style — shows only what still needs to be enabled)
        reminderScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        reminderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        reminderScroll.addView(reminderRow)
        root.addView(reminderScroll)

        // Card 1: Remapper Status Card
        val remapperCard = soloCard(bottomMarginDp = 8) {
            NothingTheme.openWithSlide(this, Intent(this, SystemPrivilegesActivity::class.java))
        }.apply {
            background = NothingTheme.rippleBg(this@MainActivity, NothingTheme.surfaceInt, 24)
        }
        remapperDot = View(this).apply {
            val size = dp(10)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(NothingTheme.ACCENT_RED))
            }
        }
        remapperCard.addView(remapperDot)

        val remTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        remapperTitle = TextView(this).apply {
            text = "Remapper активен"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = NothingTheme.ntypeRegular
        }
        remapperSub = TextView(this).apply {
            text = "Нажмите для настройки системы"
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        }
        remTextCol.addView(remapperTitle)
        remTextCol.addView(remapperSub)
        remapperCard.addView(remTextCol)

        remapperSwitch = NothingTheme.nothingSwitch(this, false).apply {
            setOnClickListener {
                // Redirect to Accessibility settings (only user can toggle AccessibilityService)
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        remapperCard.addView(remapperSwitch)
        root.addView(remapperCard)

        // Section: Gesture Group Card (Nothing OS grouped settings card with pill badges)
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("main_sec_gestures")))

        // Multi-button selector bar (Essential Key + extra calibrated buttons + "+")
        val buttonTabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        buttonTabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        buttonTabsScroll.addView(buttonTabsRow)
        root.addView(buttonTabsScroll)

        val gesturesCard = NothingTheme.settingsGroupCard(this)
        GestureType.entries.forEachIndexed { idx, gesture ->
            if (idx > 0) gesturesCard.addView(NothingTheme.divider(this))
            val row = groupRow {
                showGestureActionDialog(gesture)
            }

            val badgeText = when (gesture) {
                GestureType.SINGLE -> "1×"
                GestureType.DOUBLE -> "2×"
                GestureType.TRIPLE -> "3×"
                GestureType.LONG -> "HOLD"
            }
            val badge = TextView(this).apply {
                text = badgeText
                setTextColor(NothingTheme.accentInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (gesture == GestureType.LONG) 11.5f else 15f)
                typeface = NothingTheme.ndot
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(NothingTheme.surfaceAltInt)
                    setStroke(dp(1), NothingTheme.borderInt)
                }
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(34)).apply {
                    marginEnd = dp(14)
                }
            }
            gestureBadgeViews[gesture] = badge
            row.addView(badge)

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val appIconView = ImageView(this).apply {
                val size = dp(20)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(8) }
                visibility = View.GONE
            }
            val actionTitle = TextView(this).apply {
                text = "Не назначено"
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = NothingTheme.ntypeRegular
                maxLines = 1
            }
            titleRow.addView(appIconView)
            titleRow.addView(actionTitle)

            val gestureSub = TextView(this).apply {
                text = gesture.label
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = NothingTheme.ntypeRegular
                setPadding(0, dp(2), 0, 0)
            }
            gestureIconViews[gesture] = appIconView
            gestureTitleViews[gesture] = actionTitle
            gestureSubViews[gesture] = gestureSub
            col.addView(titleRow)
            col.addView(gestureSub)
            row.addView(col)
            row.addView(chevronView())
            gesturesCard.addView(row)
        }
        root.addView(gesturesCard)

        // Section: Overlay (HUD) + Behaviour & Calibration grouped card
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("main_sec_more")))
        val moreCard = NothingTheme.settingsGroupCard(this)

        val hudRow = groupRow {
            NothingTheme.openWithSlide(this, Intent(this, OverlayActivity::class.java))
        }
        val hudCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        hudCol.addView(TextView(this).apply {
            text = AppStrings.str("main_hud_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = NothingTheme.ntypeRegular
        })
        hudSub = TextView(this).apply {
            text = AppStrings.str("main_hud_sub")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        }
        hudCol.addView(hudSub)
        hudRow.addView(hudCol)
        hudRow.addView(chevronView())
        moreCard.addView(hudRow)

        moreCard.addView(NothingTheme.divider(this))

        val behRow = groupRow {
            NothingTheme.openWithSlide(this, Intent(this, BehaviourActivity::class.java))
        }
        val behCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        behCol.addView(TextView(this).apply {
            text = AppStrings.str("main_behaviour_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = NothingTheme.ntypeRegular
        })
        behaviourSub = TextView(this).apply {
            text = AppStrings.str("main_behaviour_sub")
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        }
        behCol.addView(behaviourSub)
        behRow.addView(behCol)
        behRow.addView(chevronView())
        moreCard.addView(behRow)

        moreCard.addView(NothingTheme.divider(this))

        val perAppRow = groupRow {
            PerAppSheet.show(this) { refreshStatus() }
        }
        val perAppCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        perAppCol.addView(TextView(this).apply {
            text = AppStrings.str("per_app_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = NothingTheme.ntypeRegular
        })
        perAppSub = TextView(this).apply {
            text = AppStrings.str("per_app_sub", 0)
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        }
        perAppCol.addView(perAppSub)
        perAppRow.addView(perAppCol)
        perAppRow.addView(chevronView())
        moreCard.addView(perAppRow)

        root.addView(moreCard)

        NothingTheme.animateEntrance(root)
        return scroll
    }

    private fun groupRow(onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = NothingTheme.rippleBg(this@MainActivity, Color.TRANSPARENT, 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun soloCard(bottomMarginDp: Int, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = NothingTheme.rippleBg(this@MainActivity, NothingTheme.surfaceInt, 22)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(bottomMarginDp) }
        }
    }

    private fun chevronView(): TextView {
        return TextView(this).apply {
            text = "›"
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = NothingTheme.ntypeRegular
            setPadding(dp(10), 0, 0, 0)
        }
    }

    private fun refreshStatus() {
        val accActive = EssentialAccessibilityService.instance != null
        val essentialDisabled = PrivilegeManager.areEssentialPackagesDisabled(this)
        val hasOverlay = Settings.canDrawOverlays(this)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val hasDnd = nm.isNotificationPolicyAccessGranted

        updateReminderPills(accActive, essentialDisabled, hasOverlay, hasDnd)

        remapperSwitch.isChecked = accActive
        (remapperDot.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (accActive) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_RED)
        )
        remapperTitle.text = if (accActive) AppStrings.str("main_remapper_on") else AppStrings.str("main_remapper_off")
        remapperSub.text = if (accActive) {
            AppStrings.str("main_remapper_on_sub")
        } else {
            AppStrings.str("main_remapper_off_sub")
        }

        hudSub.text = "${AppStrings.str(if (config.hudEnabled) "on" else "off")} • ${AppStrings.str("main_hud_sub")}"
        behaviourSub.text =
            AppStrings.str("main_timing_summary", config.longPressDelayMs, config.multiClickWindowMs, config.scanCode)
        perAppSub.text = AppStrings.str("per_app_sub", config.getPerAppRules().size)

        val profiles = config.getButtonProfiles()
        if (profiles.none { it.id == selectedButtonId }) {
            selectedButtonId = ConfigStore.DEFAULT_BUTTON_ID
        }
        renderButtonTabs(profiles)

        GestureType.entries.forEach { gesture ->
            val b = config.getBinding(selectedButtonId, gesture)
            val iconView = gestureIconViews[gesture]
            iconView?.clearColorFilter()
            iconView?.visibility = View.GONE

            val actionTitle = when (b.action) {
                ActionType.NONE -> AppStrings.str("main_not_assigned")
                ActionType.APPS_COLUMN -> {
                    val count = b.extraData.split(",").count { it.isNotBlank() }
                    showActionIcon(b.action, iconView)
                    AppStrings.str("main_apps_column_count", count)
                }
                ActionType.APP_SHORTCUT -> {
                    showActionIcon(b.action, iconView)
                    AppStrings.str("main_shortcut_prefix", b.appPackage.ifBlank { AppStrings.str("main_not_set") })
                }
                ActionType.SPECIFIC_ACTIVITY -> {
                    val (_, icon) = com.nothing.essentialremapper.model.AppExecutors.getAppMeta(this, b.appPackage)
                    showCachedAppIcon(icon, iconView)
                    "Activity: ${b.extraData.substringAfterLast('.')}"
                }
                ActionType.LAUNCH_APP -> {
                    if (b.appPackage.isBlank()) {
                        showActionIcon(b.action, iconView)
                        AppStrings.actionLabel(ActionType.LAUNCH_APP)
                    } else {
                        val (label, icon) = com.nothing.essentialremapper.model.AppExecutors.getAppMeta(this, b.appPackage)
                        showCachedAppIcon(icon, iconView)
                        label
                    }
                }
                ActionType.SHELL_COMMAND -> {
                    showActionIcon(b.action, iconView)
                    b.shellCommand.ifBlank { AppStrings.actionLabel(ActionType.SHELL_COMMAND) }
                }
                else -> {
                    showActionIcon(b.action, iconView)
                    AppStrings.actionLabel(b.action)
                }
            }
            val isAssigned = b.action != ActionType.NONE
            gestureBadgeViews[gesture]?.let { badge ->
                badge.setTextColor(if (isAssigned) NothingTheme.accentInt else NothingTheme.textSecondaryInt)
                (badge.background as? GradientDrawable)?.apply {
                    setColor(if (isAssigned) NothingTheme.selectedCardInt else NothingTheme.surfaceAltInt)
                    setStroke(dp(1), if (isAssigned) NothingTheme.accentInt else NothingTheme.borderInt)
                }
            }
            gestureTitleViews[gesture]?.text = actionTitle
            gestureTitleViews[gesture]?.setTextColor(
                if (isAssigned) NothingTheme.textPrimaryInt else NothingTheme.textSecondaryInt
            )
            gestureSubViews[gesture]?.text = if (gesture == GestureType.LONG) {
                AppStrings.str("main_long_sub", config.longPressDelayMs)
            } else {
                AppStrings.gestureLabel(gesture)
            }
        }
    }

    private fun showCachedAppIcon(icon: android.graphics.drawable.Drawable?, target: ImageView?) {
        if (target == null) return
        if (icon != null) {
            target.clearColorFilter()
            target.setImageDrawable(icon)
            target.visibility = View.VISIBLE
        } else {
            target.visibility = View.GONE
        }
    }

    private fun showActionIcon(action: ActionType, target: ImageView?) {
        if (target == null) return
        target.setImageResource(ActionPickerSheet.iconForAction(action))
        target.setColorFilter(NothingTheme.accentInt)
        target.visibility = View.VISIBLE
    }

    private fun updateReminderPills(
        accActive: Boolean,
        essentialDisabled: Boolean,
        hasOverlay: Boolean,
        hasDnd: Boolean
    ) {
        reminderRow.removeAllViews()
        if (!accActive) {
            reminderRow.addView(reminderPill(AppStrings.str("pill_acc")) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
        }
        if (!essentialDisabled) {
            reminderRow.addView(reminderPill(AppStrings.str("pill_essential")) {
                startActivity(Intent(this, SystemPrivilegesActivity::class.java))
            })
        }
        if (!hasOverlay) {
            reminderRow.addView(reminderPill(AppStrings.str("pill_hud")) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            })
        }
        if (!hasDnd) {
            reminderRow.addView(reminderPill(AppStrings.str("pill_dnd")) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            })
        }
        reminderScroll.visibility = if (reminderRow.childCount > 0) View.VISIBLE else View.GONE
    }

    private fun reminderPill(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = NothingTheme.ndot
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(NothingTheme.selectedCardInt)
                setStroke(dp(1), NothingTheme.accentInt)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener { onClick() }
        }
    }

    private fun syncRootServiceState() {
        val enabled = config.rootScreenOffEnabled
        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val shouldRun = enabled && PrivilegeManager.hasRoot()
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val intent = Intent(this, RootInputService::class.java)
                if (shouldRun) {
                    startForegroundService(intent)
                } else {
                    stopService(intent)
                }
            }
        }
    }

    private fun renderButtonTabs(profiles: List<com.nothing.essentialremapper.model.ButtonProfile>) {
        buttonTabsRow.removeAllViews()
        profiles.forEach { p ->
            val selected = p.id == selectedButtonId
            val pill = TextView(this).apply {
                text = p.name.uppercase()
                setTextColor(if (selected) NothingTheme.accentInt else NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.05f
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(if (selected) NothingTheme.selectedCardInt else NothingTheme.surfaceInt)
                    setStroke(dp(1), if (selected) NothingTheme.accentInt else NothingTheme.dividerInt)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    if (selectedButtonId != p.id) {
                        selectedButtonId = p.id
                        refreshStatus()
                    }
                }
                if (p.id != ConfigStore.DEFAULT_BUTTON_ID) {
                    setOnLongClickListener {
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle(p.name)
                            .setMessage(AppStrings.str("btn_remove_confirm"))
                            .setPositiveButton(AppStrings.str("ok")) { _, _ ->
                                config.removeButtonProfile(p.id)
                                if (selectedButtonId == p.id) selectedButtonId = ConfigStore.DEFAULT_BUTTON_ID
                                refreshStatus()
                            }
                            .setNegativeButton(AppStrings.str("cancel"), null)
                            .show()
                        true
                    }
                }
            }
            buttonTabsRow.addView(pill)
        }
        val addPill = TextView(this).apply {
            text = "+  ${AppStrings.str("btn_add_short")}"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.05f
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(NothingTheme.surfaceInt)
                setStroke(dp(1), NothingTheme.borderInt)
            }
            setOnClickListener {
                CalibrationSheet.show(this@MainActivity, onKeyCaptured = { kc, sc ->
                    val created = config.addButtonProfile(kc, sc)
                    selectedButtonId = created.id
                    refreshStatus()
                })
            }
        }
        buttonTabsRow.addView(addPill)
    }

    private fun showGestureActionDialog(gesture: GestureType) {
        ActionPickerSheet.show(this, gesture, config.getBinding(selectedButtonId, gesture)) { binding ->
            config.setBinding(selectedButtonId, gesture, binding)
            refreshStatus()
        }
    }

    private fun dp(value: Int): Int = NothingTheme.dp(this, value)
}
