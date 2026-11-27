package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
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
import com.nothing.essentialremapper.model.PrivilegeMode
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import com.nothing.essentialremapper.service.RootInputService
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

/**
 * Dedicated Nothing OS Settings sub-screen for System services, Root/Shizuku/ADB privileges,
 * Essential Space package control, and overlay/DND permissions.
 */
class SystemPrivilegesActivity : Activity() {

    private lateinit var config: ConfigStore

    private lateinit var accRow: NothingTheme.PreferenceRowRefs
    private lateinit var essentialSpaceRow: NothingTheme.PreferenceRowRefs
    private lateinit var rootRow: NothingTheme.PreferenceRowRefs
    private lateinit var shizukuRow: NothingTheme.PreferenceRowRefs
    private lateinit var adbRow: NothingTheme.PreferenceRowRefs

    private val shizukuPermListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            toast("Shizuku разрешение получено")
        }
        refreshStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NothingTheme.initFonts(this)
        config = ConfigStore(this)
        try {
            Shizuku.addRequestPermissionResultListener(shizukuPermListener)
        } catch (_: Throwable) {
        }
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        if (NothingTheme.syncThemeOnResume(this)) return
        refreshStatus()
        syncRootServiceState()
    }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermListener)
        } catch (_: Throwable) {
        }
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

        // Top back row
        val backRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(8), dp(8))
            setOnClickListener { NothingTheme.finishWithSlide(this@SystemPrivilegesActivity) }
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
            text = AppStrings.str("sys_title")
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeHeadline
            setPadding(dp(4), dp(4), dp(4), 0)
        })
        root.addView(TextView(this).apply {
            text = "ROOT • SHIZUKU • ADB • ACCESSIBILITY"
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.08f
            setPadding(dp(4), dp(4), dp(4), dp(18))
        })

        // Services group
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("sys_sec_services")))
        val srvCard = NothingTheme.settingsGroupCard(this)

        accRow = NothingTheme.preferenceRow(this, AppStrings.str("diag_acc"), "...") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        srvCard.addView(accRow.container)
        srvCard.addView(NothingTheme.divider(this))

        essentialSpaceRow = NothingTheme.preferenceRow(this, AppStrings.str("diag_essential"), "...") {
            toggleEssentialPackages()
        }
        srvCard.addView(essentialSpaceRow.container)
        srvCard.addView(NothingTheme.divider(this))

        val permsRow = NothingTheme.preferenceRow(
            this,
            AppStrings.str("sys_perms_title"),
            AppStrings.str("sys_perms_sub")
        ) {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } else {
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.isNotificationPolicyAccessGranted) {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                } else {
                    toast(AppStrings.str("sys_perms_all_granted"))
                }
            }
        }
        srvCard.addView(permsRow.container)
        root.addView(srvCard)

        // Privileges group (direct switching between Root, Shizuku, and ADB)
        root.addView(NothingTheme.sectionHeader(this, AppStrings.str("sys_sec_privs")))
        val privCard = NothingTheme.settingsGroupCard(this)

        rootRow = NothingTheme.preferenceRow(this, AppStrings.str("sys_root_title"), "...", showChevron = false) {
            config.privilegeMode = PrivilegeMode.ROOT
            com.nothing.essentialremapper.model.AppExecutors.io.execute {
                val granted = PrivilegeManager.hasRoot(forceRefresh = true)
                runOnUiThread {
                    toast(AppStrings.str(if (granted) "sys_root_toast_ok" else "sys_root_toast_no"))
                    refreshStatus()
                    syncRootServiceState()
                }
            }
        }
        privCard.addView(rootRow.container)
        privCard.addView(NothingTheme.divider(this))

        shizukuRow = NothingTheme.preferenceRow(this, "Shizuku", "...", showChevron = false) {
            config.privilegeMode = PrivilegeMode.SHIZUKU
            syncRootServiceState()
            if (!PrivilegeManager.isShizukuInstalled(this)) {
                toast(AppStrings.str("sys_shizuku_not_inst"))
            } else if (!PrivilegeManager.isShizukuRunning()) {
                toast(AppStrings.str("sys_shizuku_not_run"))
            } else if (!PrivilegeManager.hasShizukuPermission()) {
                PrivilegeManager.requestShizukuPermission()
            } else {
                toast(AppStrings.str("sys_shizuku_selected"))
            }
            refreshStatus()
        }
        privCard.addView(shizukuRow.container)
        privCard.addView(NothingTheme.divider(this))

        adbRow = NothingTheme.preferenceRow(
            this,
            AppStrings.str("sys_adb_title"),
            AppStrings.str("sys_perms_sub")
        ) {
            config.privilegeMode = PrivilegeMode.ADB
            syncRootServiceState()
            refreshStatus()
            showAdbDialog()
        }
        privCard.addView(adbRow.container)
        root.addView(privCard)

        NothingTheme.animateEntrance(root)
        return scroll
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        NothingTheme.finishWithSlide(this)
    }

    private fun refreshStatus() {
        val accActive = EssentialAccessibilityService.instance != null
        val essentialDisabled = PrivilegeManager.areEssentialPackagesDisabled(this)

        accRow.summaryView.text = AppStrings.str(if (accActive) "sys_acc_on" else "sys_acc_off")
        accRow.summaryView.setTextColor(
            Color.parseColor(if (accActive) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_AMBER)
        )

        essentialSpaceRow.summaryView.text = AppStrings.str(if (essentialDisabled) "sys_es_off" else "sys_es_on")
        essentialSpaceRow.summaryView.setTextColor(
            Color.parseColor(if (essentialDisabled) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_AMBER)
        )

        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val hasRoot = PrivilegeManager.hasRoot(forceRefresh = true)
            val shizukuRunning = PrivilegeManager.isShizukuRunning()
            val shizukuPerm = PrivilegeManager.hasShizukuPermission()
            val eff = PrivilegeManager.resolveEffectiveMode(config)
            runOnUiThread {
                fun setActiveBadge(refs: NothingTheme.PreferenceRowRefs, active: Boolean, fallbackText: String = "") {
                    refs.badgeView.visibility = if (active || fallbackText.isNotEmpty()) View.VISIBLE else View.GONE
                    if (active) {
                        refs.badgeView.text = "●"
                        refs.badgeView.setTextColor(NothingTheme.accentInt)
                    } else {
                        refs.badgeView.text = fallbackText
                        refs.badgeView.setTextColor(NothingTheme.textSecondaryInt)
                    }
                }

                setActiveBadge(rootRow, eff == PrivilegeMode.ROOT)
                rootRow.summaryView.text = when {
                    eff == PrivilegeMode.ROOT -> AppStrings.str("sys_root_active")
                    hasRoot -> AppStrings.str("sys_root_avail")
                    else -> AppStrings.str("sys_root_none")
                }
                rootRow.summaryView.setTextColor(
                    Color.parseColor(if (hasRoot) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_AMBER)
                )

                setActiveBadge(shizukuRow, eff == PrivilegeMode.SHIZUKU)
                shizukuRow.summaryView.text = when {
                    eff == PrivilegeMode.SHIZUKU -> AppStrings.str("sys_shizuku_active")
                    !PrivilegeManager.isShizukuInstalled(this) -> AppStrings.str("sys_shizuku_not_inst")
                    !shizukuRunning -> AppStrings.str("sys_shizuku_not_run")
                    shizukuPerm -> AppStrings.str("sys_shizuku_ready")
                    else -> AppStrings.str("sys_shizuku_need_perm")
                }
                shizukuRow.summaryView.setTextColor(
                    Color.parseColor(
                        if (shizukuPerm) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_AMBER
                    )
                )

                val adbEnabled = try {
                    Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
                } catch (_: Throwable) {
                    false
                }
                val usbState = AppStrings.str(if (adbEnabled) "sys_usb_on" else "sys_usb_off")
                setActiveBadge(adbRow, eff == PrivilegeMode.ADB, "›")
                adbRow.summaryView.text = if (eff == PrivilegeMode.ADB) {
                    AppStrings.str("sys_adb_active_sub", usbState)
                } else {
                    AppStrings.str("sys_adb_base_sub", usbState)
                }
                adbRow.summaryView.setTextColor(
                    Color.parseColor(if (adbEnabled) NothingTheme.ACCENT_GREEN else NothingTheme.ACCENT_AMBER)
                )
            }
        }
    }

    private fun syncRootServiceState() {
        val enabled = config.rootScreenOffEnabled
        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val shouldRun = enabled &&
                PrivilegeManager.resolveEffectiveMode(config) == PrivilegeMode.ROOT &&
                PrivilegeManager.hasRoot()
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

    private fun toggleEssentialPackages() {
        val currentlyDisabled = PrivilegeManager.areEssentialPackagesDisabled(this)
        val enableTarget = currentlyDisabled
        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val res = PrivilegeManager.setEssentialPackagesEnabled(config, enableTarget)
            runOnUiThread {
                if (res.ok) {
                    toast(if (enableTarget) "Essential Space включён" else "Essential Space отключён")
                } else {
                    toast("Ошибка: ${res.output}")
                }
                refreshStatus()
            }
        }
    }

    private fun showAdbDialog() {
        AdbGuideSheet.show(this)
    }

    private fun dp(value: Int): Int = NothingTheme.dp(this, value)

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
