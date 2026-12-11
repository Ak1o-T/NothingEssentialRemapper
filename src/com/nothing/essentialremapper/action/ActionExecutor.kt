package com.nothing.essentialremapper.action

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.nothing.essentialremapper.R
import com.nothing.essentialremapper.model.ActionType
import com.nothing.essentialremapper.model.AppExecutors
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.GestureType
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import com.nothing.essentialremapper.ui.AppsColumnOverlay
import com.nothing.essentialremapper.ui.HudOverlay

/**
 * Executes mapped actions on gesture recognition and provides haptic + Nothing HUD feedback.
 */
class ActionExecutor(private val context: Context) {
    private val config = ConfigStore(context)
    private val hud = HudOverlay(context)
    private val appsColumn = AppsColumnOverlay(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var torchOn = false
    @Volatile
    private var torchCameraId: String? = null
    private var torchCallbackRegistered = false

    private val cameraManager: CameraManager by lazy {
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (torchCameraId == null || torchCameraId == cameraId) {
                torchCameraId = cameraId
                torchOn = enabled
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (torchCameraId == cameraId) {
                torchOn = false
            }
        }
    }

    init {
        try {
            cameraManager.registerTorchCallback(torchCallback, mainHandler)
            torchCallbackRegistered = true
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        if (torchCallbackRegistered) {
            torchCallbackRegistered = false
            try {
                cameraManager.unregisterTorchCallback(torchCallback)
            } catch (_: Throwable) {
            }
        }
    }

    fun execute(
        gesture: GestureType,
        buttonId: String = ConfigStore.DEFAULT_BUTTON_ID,
        triggerKeyCode: Int = config.keyCode
    ) {
        AppStrings.sync(context)
        val fgPkg = EssentialAccessibilityService.currentForegroundPackage
        val binding = config.findPerAppRule(fgPkg, gesture) ?: config.getBinding(buttonId, gesture)
        if (binding.action == ActionType.NONE) {
            // If user mapped a Volume key for Double/Triple/Hold and left Single unassigned,
            // keep normal single-press volume control working.
            if (gesture == GestureType.SINGLE) {
                when (triggerKeyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    }
                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    }
                }
            }
            return
        }
        if (config.onlyAppsWhenUnlocked &&
            (binding.action == ActionType.LAUNCH_APP || binding.action == ActionType.CIRCLE_TO_SEARCH) &&
            !isDeviceUnlockedAndInteractive()
        ) {
            return
        }

        if (config.hapticEnabled) {
            vibrate(gesture)
        }

        when (binding.action) {
            ActionType.CIRCLE_TO_SEARCH -> {
                // Do not show HUD before Circle to Search so it isn't captured in the CtS screenshot
                AppExecutors.io.execute {
                    val res = PrivilegeManager.triggerCircleToSearch(config)
                    if (!res.ok) {
                        showHud(AppStrings.str("hud_cts_err"), res.output, iconRes = R.drawable.ic_act_search)
                    }
                }
            }

            ActionType.FLASHLIGHT -> toggleFlashlight(gesture)

            ActionType.SCREENSHOT -> {
                val svc = EssentialAccessibilityService.instance
                if (svc != null) {
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                } else {
                    AppExecutors.io.execute {
                        PrivilegeManager.runPrivilegedShell(config, "input keyevent KEYCODE_SYSRQ")
                    }
                }
            }

            ActionType.RINGER_CYCLE -> cycleRingerMode(gesture)

            ActionType.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE, AppStrings.str("hud_vol_up"), gesture, R.drawable.ic_act_vol_up)

            ActionType.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER, AppStrings.str("hud_vol_down"), gesture, R.drawable.ic_act_vol_down)

            ActionType.VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, AppStrings.str("hud_vol_mute"), gesture, R.drawable.ic_act_vol_mute)

            ActionType.VOLUME_PANEL -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
                )
            }

            ActionType.BRIGHTNESS_UP -> adjustBrightness(delta = 32, label = AppStrings.str("hud_bright_up"), gesture = gesture, iconRes = R.drawable.ic_act_bright_up)

            ActionType.BRIGHTNESS_DOWN -> adjustBrightness(delta = -32, label = AppStrings.str("hud_bright_down"), gesture = gesture, iconRes = R.drawable.ic_act_bright_down)

            ActionType.VOICE_ASSISTANT -> {
                val intent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                } catch (_: Throwable) {
                    showHud(AppStrings.str("hud_assistant_unavail"), null, iconRes = R.drawable.ic_act_assistant)
                }
            }

            ActionType.DND_TOGGLE -> toggleDnd(gesture)

            ActionType.MEDIA_PLAY_PAUSE -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                showHud("Play / Pause", gesture.label, iconRes = R.drawable.ic_act_play_pause)
            }

            ActionType.MEDIA_NEXT -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                showHud(AppStrings.str("hud_media_next"), gesture.label, iconRes = R.drawable.ic_act_next)
            }

            ActionType.MEDIA_PREV -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                showHud(AppStrings.str("hud_media_prev"), gesture.label, iconRes = R.drawable.ic_act_prev)
            }

            ActionType.APPS_COLUMN -> {
                val pkgs = binding.extraData.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (pkgs.isEmpty()) {
                    showHud(AppStrings.str("hud_col_empty"), AppStrings.str("hud_col_pick"), iconRes = R.drawable.ic_act_apps_col)
                    return
                }
                if (!Settings.canDrawOverlays(context)) {
                    showHud(AppStrings.str("hud_no_overlay"), AppStrings.str("hud_allow_overlay"), iconRes = R.drawable.ic_act_apps_col)
                    return
                }
                appsColumn.show(pkgs)
            }

            ActionType.APP_SHORTCUT -> {
                val uri = binding.extraData
                if (uri.isBlank()) {
                    showHud(AppStrings.str("hud_shortcut_empty"), gesture.label, iconRes = R.drawable.ic_act_shortcut)
                    return
                }
                try {
                    val intent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    showHud(binding.appPackage.ifBlank { AppStrings.str("hud_shortcut") }, gesture.label, iconRes = R.drawable.ic_act_shortcut)
                } catch (_: Throwable) {
                    showHud(AppStrings.str("hud_shortcut_err"), null, iconRes = R.drawable.ic_act_shortcut)
                }
            }

            ActionType.SPECIFIC_ACTIVITY -> {
                val compStr = binding.extraData
                val comp = ComponentName.unflattenFromString(compStr)
                if (comp == null) {
                    showHud(AppStrings.str("hud_activity_empty"), gesture.label, iconRes = R.drawable.ic_act_activity)
                    return
                }
                val intent = Intent().apply {
                    component = comp
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    showHud(comp.shortClassName, gesture.label, iconRes = R.drawable.ic_act_activity)
                } catch (_: Throwable) {
                    // Fallback for non-exported activities via Root / Shizuku
                    AppExecutors.io.execute {
                        val res = PrivilegeManager.runPrivilegedShell(config, "am start -n $compStr")
                        if (!res.ok) showHud(AppStrings.str("hud_activity_err"), res.output.take(30), iconRes = R.drawable.ic_act_activity)
                    }
                }
            }

            ActionType.LAUNCH_APP -> {
                val pkg = binding.appPackage
                if (pkg.isBlank()) {
                    showHud(AppStrings.str("hud_app_empty"), gesture.label, iconRes = R.drawable.ic_act_launch_app)
                    return
                }
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    val (appName, appIcon) = AppExecutors.getAppMeta(context, pkg)
                    showHud(
                        appName,
                        iconRes = R.drawable.ic_act_launch_app,
                        iconDrawable = appIcon
                    )
                } else {
                    showHud(AppStrings.str("hud_app_err"), pkg, iconRes = R.drawable.ic_act_launch_app)
                }
            }

            ActionType.CAMERA -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    showHud(AppStrings.str("hud_camera"), gesture.label, iconRes = R.drawable.ic_act_camera)
                } catch (_: Throwable) {
                    showHud(AppStrings.str("hud_camera_unavail"), null, iconRes = R.drawable.ic_act_camera)
                }
            }

            ActionType.SHELL_COMMAND -> {
                val cmd = binding.shellCommand.trim()
                if (cmd.isBlank()) {
                    showHud(AppStrings.str("hud_shell_empty"), gesture.label, iconRes = R.drawable.ic_act_shell)
                    return
                }
                showHud("Shell", cmd.take(28), iconRes = R.drawable.ic_act_shell)
                AppExecutors.io.execute {
                    val res = PrivilegeManager.runPrivilegedShell(config, cmd)
                    if (!res.ok) {
                        showHud(AppStrings.str("hud_shell_err"), res.output.take(40), iconRes = R.drawable.ic_act_shell)
                    }
                }
            }

            ActionType.LOCK_SCREEN -> {
                val svc = EssentialAccessibilityService.instance
                if (svc != null) {
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                } else {
                    AppExecutors.io.execute { PrivilegeManager.runPrivilegedShell(config, "input keyevent KEYCODE_POWER") }
                }
            }

            ActionType.NOTIFICATIONS -> {
                EssentialAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }

            ActionType.QUICK_SETTINGS -> {
                EssentialAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            }

            ActionType.NAV_BACK -> {
                val svc = EssentialAccessibilityService.instance
                if (svc != null) {
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                } else {
                    AppExecutors.io.execute { PrivilegeManager.runPrivilegedShell(config, "input keyevent KEYCODE_BACK") }
                }
            }

            ActionType.NAV_HOME -> {
                val svc = EssentialAccessibilityService.instance
                if (svc != null) {
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                } else {
                    AppExecutors.io.execute { PrivilegeManager.runPrivilegedShell(config, "input keyevent KEYCODE_HOME") }
                }
            }

            ActionType.NAV_RECENTS -> {
                val svc = EssentialAccessibilityService.instance
                if (svc != null) {
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                } else {
                    AppExecutors.io.execute { PrivilegeManager.runPrivilegedShell(config, "input keyevent KEYCODE_APP_SWITCH") }
                }
            }

            ActionType.SPLIT_SCREEN -> {
                @Suppress("DEPRECATION")
                EssentialAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            }

            ActionType.HAPP_VPN -> {
                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("happ://toggle_without_ui")).apply {
                    setPackage("su.happ.proxyutility")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    showHud(AppStrings.str("hud_happ_vpn"), gesture.label, iconRes = R.drawable.ic_act_vpn)
                } catch (_: Throwable) {
                    showHud(AppStrings.str("hud_happ_missing"), null, iconRes = R.drawable.ic_act_vpn)
                }
            }

            ActionType.NONE -> Unit
        }
    }

    private fun isDeviceUnlockedAndInteractive(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive ?: true
        val locked = km?.isKeyguardLocked ?: false
        return interactive && !locked
    }

    private fun toggleFlashlight(gesture: GestureType) {
        try {
            val camId = torchCameraId ?: cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }?.also { torchCameraId = it } ?: return
            val next = !torchOn
            cameraManager.setTorchMode(camId, next)
            torchOn = next
            showHud(
                AppStrings.str(if (next) "hud_torch_on" else "hud_torch_off"),
                gesture.label,
                iconRes = R.drawable.ic_act_flashlight
            )
        } catch (_: Throwable) {
            showHud(AppStrings.str("hud_torch_err"), null, iconRes = R.drawable.ic_act_flashlight)
        }
    }

    private fun cycleRingerMode(gesture: GestureType) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            showHud(AppStrings.str("hud_no_dnd"), AppStrings.str("hud_allow_settings"), iconRes = R.drawable.ic_act_ringer)
            return
        }
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        am.ringerMode = next
        val label = when (next) {
            AudioManager.RINGER_MODE_NORMAL -> AppStrings.str("hud_ringer_normal")
            AudioManager.RINGER_MODE_VIBRATE -> AppStrings.str("hud_ringer_vibrate")
            else -> AppStrings.str("hud_ringer_silent")
        }
        showHud(label, gesture.label, iconRes = R.drawable.ic_act_ringer)
    }

    private fun toggleDnd(gesture: GestureType) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        }
        val currentlyOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        val target = if (currentlyOn) {
            NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        }
        nm.setInterruptionFilter(target)
        showHud(
            AppStrings.str(if (currentlyOn) "hud_dnd_off" else "hud_dnd_on"),
            gesture.label,
            iconRes = R.drawable.ic_act_dnd
        )
    }

    private fun adjustVolume(direction: Int, label: String, gesture: GestureType, iconRes: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        showHud(label, gesture.label, iconRes = iconRes)
    }

    private fun adjustBrightness(delta: Int, label: String, gesture: GestureType, iconRes: Int) {
        val current = try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (_: Throwable) {
            128
        }
        val next = (current + delta).coerceIn(8, 255)
        if (Settings.System.canWrite(context)) {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
            showHud("$label (${(next * 100) / 255}%)", gesture.label, iconRes = iconRes)
        } else {
            AppExecutors.io.execute {
                val res = PrivilegeManager.runPrivilegedShell(
                    config,
                    "settings put system screen_brightness_mode 0 && settings put system screen_brightness $next"
                )
                if (res.ok) {
                    showHud("$label (${(next * 100) / 255}%)", gesture.label, iconRes = iconRes)
                } else {
                    showHud(AppStrings.str("hud_bright"), AppStrings.str("hud_need_priv"), iconRes = iconRes)
                }
            }
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun vibrate(gesture: GestureType) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val effect = if (gesture == GestureType.LONG) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        } else {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ACCESSIBILITY)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            vibrator.vibrate(effect)
        }
    }

    private fun showHud(
        title: String,
        subtitleOrIgnored: String? = null,
        iconRes: Int = 0,
        iconDrawable: android.graphics.drawable.Drawable? = null
    ) {
        if (!config.hudEnabled) return
        val resolvedIcon = if (iconRes != 0) iconRes else guessIconForTitle(title)
        hud.show(title, iconRes = resolvedIcon, iconDrawable = iconDrawable)
    }

    private fun guessIconForTitle(title: String): Int {
        val t = title.lowercase()
        return when {
            "фонарик" in t || "torch" in t || "flashlight" in t -> R.drawable.ic_act_flashlight
            "камера" in t || "camera" in t -> R.drawable.ic_act_camera
            "скрин" in t || "screen" in t -> R.drawable.ic_act_screenshot
            "громкость +" in t || "volume +" in t -> R.drawable.ic_act_vol_up
            "громкость −" in t || "volume −" in t -> R.drawable.ic_act_vol_down
            "mute" in t || "звук (" in t -> R.drawable.ic_act_vol_mute
            "панель" in t || "panel" in t -> R.drawable.ic_act_vol_panel
            "яркость +" in t || "brightness +" in t -> R.drawable.ic_act_bright_up
            "яркость −" in t || "brightness −" in t -> R.drawable.ic_act_bright_down
            "звонок" in t || "вибро" in t || "без звука" in t || "ringer" in t -> R.drawable.ic_act_ringer
            "dnd" in t || "беспокоить" in t -> R.drawable.ic_act_dnd
            "ассистент" in t || "assistant" in t -> R.drawable.ic_act_assistant
            "play" in t -> R.drawable.ic_act_play_pause
            "следующий" in t || "next" in t -> R.drawable.ic_act_next
            "предыдущий" in t || "prev" in t -> R.drawable.ic_act_prev
            "ярлык" in t || "shortcut" in t -> R.drawable.ic_act_shortcut
            "activity" in t -> R.drawable.ic_act_activity
            "shell" in t -> R.drawable.ic_act_shell
            else -> R.drawable.ic_act_search
        }
    }
}
