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
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.GestureType
import com.nothing.essentialremapper.privilege.PrivilegeManager
import com.nothing.essentialremapper.service.EssentialAccessibilityService
import com.nothing.essentialremapper.ui.AppsColumnOverlay
import com.nothing.essentialremapper.ui.HudOverlay
import java.util.concurrent.Executors

/**
 * Executes mapped actions on gesture recognition and provides haptic + Nothing HUD feedback.
 */
class ActionExecutor(private val context: Context) {
    private val config = ConfigStore(context)
    private val hud = HudOverlay(context)
    private val appsColumn = AppsColumnOverlay(context)
    private val worker = Executors.newSingleThreadExecutor()

    @Volatile
    private var torchOn = false

    private val cameraManager: CameraManager by lazy {
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }

    fun shutdown() {
        worker.shutdownNow()
    }

    fun execute(gesture: GestureType) {
        val binding = config.getBinding(gesture)
        if (binding.action == ActionType.NONE) {
            // Silently swallow accidental press (stub)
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
                worker.execute {
                    val res = PrivilegeManager.triggerCircleToSearch(config)
                    if (!res.ok) {
                        showHud("CtS ошибка", res.output)
                    }
                }
            }

            ActionType.FLASHLIGHT -> toggleFlashlight(gesture)

            ActionType.SCREENSHOT -> {
                val svc = EssentialAccessibilityService.instance
                if (svc != null) {
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                } else {
                    worker.execute {
                        PrivilegeManager.runPrivilegedShell(config, "input keyevent KEYCODE_SYSRQ")
                    }
                }
            }

            ActionType.RINGER_CYCLE -> cycleRingerMode(gesture)

            ActionType.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE, "Громкость +", gesture)

            ActionType.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER, "Громкость −", gesture)

            ActionType.VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, "Звук (Mute)", gesture)

            ActionType.VOLUME_PANEL -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
                )
            }

            ActionType.BRIGHTNESS_UP -> adjustBrightness(delta = 32, label = "Яркость +", gesture = gesture)

            ActionType.BRIGHTNESS_DOWN -> adjustBrightness(delta = -32, label = "Яркость −", gesture = gesture)

            ActionType.VOICE_ASSISTANT -> {
                val intent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                } catch (_: Throwable) {
                    showHud("Ассистент недоступен", null)
                }
            }

            ActionType.DND_TOGGLE -> toggleDnd(gesture)

            ActionType.MEDIA_PLAY_PAUSE -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                showHud("Play / Pause", gesture.label)
            }

            ActionType.MEDIA_NEXT -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                showHud("Следующий трек", gesture.label)
            }

            ActionType.MEDIA_PREV -> {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                showHud("Предыдущий трек", gesture.label)
            }

            ActionType.APPS_COLUMN -> {
                val pkgs = binding.extraData.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (pkgs.isEmpty()) {
                    showHud("Колонка пуста", "Выберите приложения")
                    return
                }
                if (!Settings.canDrawOverlays(context)) {
                    showHud("Нет прав HUD", "Разрешите поверх окон")
                    return
                }
                appsColumn.show(pkgs)
            }

            ActionType.APP_SHORTCUT -> {
                val uri = binding.extraData
                if (uri.isBlank()) {
                    showHud("Ярлык не задан", gesture.label)
                    return
                }
                try {
                    val intent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    showHud(binding.appPackage.ifBlank { "Ярлык" }, gesture.label)
                } catch (_: Throwable) {
                    showHud("Ошибка ярлыка", null)
                }
            }

            ActionType.SPECIFIC_ACTIVITY -> {
                val compStr = binding.extraData
                val comp = ComponentName.unflattenFromString(compStr)
                if (comp == null) {
                    showHud("Activity не выбрана", gesture.label)
                    return
                }
                val intent = Intent().apply {
                    component = comp
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    showHud(comp.shortClassName, gesture.label)
                } catch (_: Throwable) {
                    // Fallback for non-exported activities via Root / Shizuku
                    worker.execute {
                        val res = PrivilegeManager.runPrivilegedShell(config, "am start -n $compStr")
                        if (!res.ok) showHud("Нет доступа к Activity", res.output.take(30))
                    }
                }
            }

            ActionType.LAUNCH_APP -> {
                val pkg = binding.appPackage
                if (pkg.isBlank()) {
                    showHud("Приложение не выбрано", gesture.label)
                    return
                }
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    val appName = try {
                        val info = context.packageManager.getApplicationInfo(pkg, 0)
                        context.packageManager.getApplicationLabel(info).toString()
                    } catch (_: Throwable) {
                        pkg
                    }
                    showHud(
                        if (pkg.isBlank()) "Приложение не выбрано" else appName,
                        iconRes = R.drawable.ic_act_launch_app,
                        iconDrawable = try { context.packageManager.getApplicationIcon(pkg) } catch (_: Throwable) { null }
                    )
                } else {
                    showHud("Не удалось открыть", pkg)
                }
            }

            ActionType.CAMERA -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                    showHud("Камера", gesture.label)
                } catch (_: Throwable) {
                    showHud("Камера недоступна", null)
                }
            }

            ActionType.SHELL_COMMAND -> {
                val cmd = binding.shellCommand.trim()
                if (cmd.isBlank()) {
                    showHud("Команда пуста", gesture.label)
                    return
                }
                showHud("Shell", cmd.take(28))
                worker.execute {
                    val res = PrivilegeManager.runPrivilegedShell(config, cmd)
                    if (!res.ok) {
                        showHud("Shell ошибка", res.output.take(40))
                    }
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
            val camId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            torchOn = !torchOn
            cameraManager.setTorchMode(camId, torchOn)
            showHud(if (torchOn) "Фонарик: ВКЛ" else "Фонарик: ВЫКЛ", gesture.label)
        } catch (_: Throwable) {
            showHud("Ошибка фонарика", null)
        }
    }

    private fun cycleRingerMode(gesture: GestureType) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            showHud("Нет доступа DND", "Разрешите в настройках")
            return
        }
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        am.ringerMode = next
        val label = when (next) {
            AudioManager.RINGER_MODE_NORMAL -> "Звук: Обычный"
            AudioManager.RINGER_MODE_VIBRATE -> "Звук: Вибро"
            else -> "Звук: Без звука"
        }
        showHud(label, gesture.label)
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
        showHud(if (currentlyOn) "DND: ВЫКЛ" else "DND: ВКЛ", gesture.label)
    }

    private fun adjustVolume(direction: Int, label: String, gesture: GestureType) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        showHud(label, gesture.label)
    }

    private fun adjustBrightness(delta: Int, label: String, gesture: GestureType) {
        val current = try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (_: Throwable) {
            128
        }
        val next = (current + delta).coerceIn(8, 255)
        if (Settings.System.canWrite(context)) {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
            showHud("$label (${(next * 100) / 255}%)", gesture.label)
        } else {
            worker.execute {
                val res = PrivilegeManager.runPrivilegedShell(
                    config,
                    "settings put system screen_brightness_mode 0 && settings put system screen_brightness $next"
                )
                if (res.ok) {
                    showHud("$label (${(next * 100) / 255}%)", gesture.label)
                } else {
                    showHud("Яркость", "Нужен Root / Shizuku")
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
            "фонарик" in t || "torch" in t -> R.drawable.ic_act_flashlight
            "камера" in t || "camera" in t -> R.drawable.ic_act_camera
            "скрин" in t || "screen" in t -> R.drawable.ic_act_screenshot
            "громкость +" in t -> R.drawable.ic_act_vol_up
            "громкость −" in t -> R.drawable.ic_act_vol_down
            "mute" in t || "звук (" in t -> R.drawable.ic_act_vol_mute
            "панель" in t -> R.drawable.ic_act_vol_panel
            "яркость +" in t -> R.drawable.ic_act_bright_up
            "яркость −" in t -> R.drawable.ic_act_bright_down
            "звонок" in t || "вибро" in t || "без звука" in t -> R.drawable.ic_act_ringer
            "dnd" in t || "беспокоить" in t -> R.drawable.ic_act_dnd
            "ассистент" in t -> R.drawable.ic_act_assistant
            "play" in t -> R.drawable.ic_act_play_pause
            "следующий" in t -> R.drawable.ic_act_next
            "предыдущий" in t -> R.drawable.ic_act_prev
            "ярлык" in t -> R.drawable.ic_act_shortcut
            "activity" in t -> R.drawable.ic_act_activity
            "shell" in t -> R.drawable.ic_act_shell
            else -> R.drawable.ic_act_search
        }
    }
}
