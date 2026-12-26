package com.nothing.essentialremapper.model

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

enum class GestureType(val key: String, val label: String) {
    SINGLE("single", "Одиночное нажатие"),
    DOUBLE("double", "Двойное нажатие"),
    TRIPLE("triple", "Тройное нажатие"),
    LONG("long", "Долгое удержание")
}

enum class ActionType(val id: String, val label: String) {
    NONE("none", "Очистить жест (Clear this gesture)"),
    CIRCLE_TO_SEARCH("cts", "Circle to Search"),
    FLASHLIGHT("flashlight", "Фонарик"),
    CAMERA("camera", "Камера"),
    SCREENSHOT("screenshot", "Скриншот"),
    VOLUME_UP("vol_up", "Громкость +"),
    VOLUME_DOWN("vol_down", "Громкость −"),
    VOLUME_MUTE("vol_mute", "Выкл / Вкл звук (Mute)"),
    VOLUME_PANEL("vol_panel", "Панель громкости"),
    BRIGHTNESS_UP("bright_up", "Яркость +"),
    BRIGHTNESS_DOWN("bright_down", "Яркость −"),
    RINGER_CYCLE("ringer_cycle", "Режимы звука (Звонок / Вибро / Тихо)"),
    DND_TOGGLE("dnd", "Не беспокоить (DND)"),
    VOICE_ASSISTANT("assistant", "Голосовой ассистент"),
    MEDIA_PLAY_PAUSE("media_play_pause", "Медиа: Play / Pause"),
    MEDIA_NEXT("media_next", "Медиа: Следующий трек"),
    MEDIA_PREV("media_prev", "Медиа: Предыдущий трек"),
    APPS_COLUMN("apps_column", "Колонка приложений (Apps Column)"),
    LAUNCH_APP("launch_app", "Запуск приложения (Launch an app)"),
    APP_SHORTCUT("app_shortcut", "Ярлык приложения (App Shortcut)"),
    SPECIFIC_ACTIVITY("specific_activity", "Конкретная Activity (Specific Activity)"),
    SHELL_COMMAND("shell", "Своя Shell-команда"),
    LOCK_SCREEN("lock_screen", "Блокировка экрана"),
    NOTIFICATIONS("notifications", "Шторка уведомлений"),
    QUICK_SETTINGS("quick_settings", "Быстрые настройки"),
    NAV_BACK("nav_back", "Назад"),
    NAV_HOME("nav_home", "Домой"),
    NAV_RECENTS("nav_recents", "Недавние приложения"),
    SPLIT_SCREEN("split_screen", "Разделённый экран"),
    HAPP_VPN("happ_vpn", "Happ VPN (Вкл / Выкл)");

    companion object {
        fun fromId(id: String?): ActionType =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class PrivilegeMode(val id: String, val label: String) {
    AUTO("auto", "Авто (Root → Shizuku → ADB)"),
    ROOT("root", "Root (KernelSU / Magisk)"),
    SHIZUKU("shizuku", "Shizuku (без Root)"),
    ADB("adb", "ADB / Только Accessibility");

    companion object {
        fun fromId(id: String?): PrivilegeMode =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class AppThemeMode(val id: String, val label: String, val subtitle: String) {
    SYSTEM("system", "Система", "Следует системной теме Android"),
    DARK("dark", "Тёмная", "Nothing OS Dark"),
    LIGHT("light", "Светлая", "Nothing OS Light"),
    MATERIAL("material", "Material", "Динамические цвета системы (Material You)");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class ThemeAccent(val id: String, val darkHex: String, val lightHex: String) {
    RED("red", "#D71921", "#D71921"),
    BLUE("blue", "#0A84FF", "#0066CC"),
    GREEN("green", "#30D158", "#1E9E40"),
    PURPLE("purple", "#BF5AF2", "#8944AB"),
    ORANGE("orange", "#FF9F0A", "#D97706"),
    CYAN("cyan", "#64D2FF", "#0284C7"),
    PINK("pink", "#FF375F", "#DB2777"),
    MONO("mono", "#F5F5F7", "#111113");

    companion object {
        fun fromId(id: String?): ThemeAccent =
            entries.firstOrNull { it.id == id } ?: RED
    }
}

enum class AppLanguage(val code: String, val nativeName: String, val englishName: String) {
    SYSTEM("system", "System", "System default"),
    RU("ru", "Русский", "Russian"),
    EN("en", "English", "English"),
    UK("uk", "Українська", "Ukrainian"),
    DE("de", "Deutsch", "German"),
    FR("fr", "Français", "French"),
    ES("es", "Español", "Spanish"),
    PL("pl", "Polski", "Polish"),
    TR("tr", "Türkçe", "Turkish"),
    ZH("zh", "中文 (简体)", "Chinese (Simplified)"),
    JA("ja", "日本語", "Japanese"),
    KO("ko", "한국어", "Korean");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

enum class HudStyle(val id: String) {
    PILL("pill"),
    EDGE_CARD("edge_card"),
    KEY_PULSE("key_pulse"),
    CORNER_CHIP("corner_chip"),
    EDGE_GLOW("edge_glow");

    companion object {
        fun fromId(id: String?): HudStyle =
            entries.firstOrNull { it.id == id } ?: PILL
    }
}

data class GestureBinding(
    val action: ActionType,
    val appPackage: String = "",
    val shellCommand: String = "",
    val extraData: String = ""
)

data class ButtonProfile(
    val id: String,
    val name: String,
    val keyCode: Int,
    val scanCode: Int
)

data class PerAppRule(
    val pkg: String,
    val gesture: GestureType,
    val binding: GestureBinding
)

class ConfigStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("essential_remapper_prefs", Context.MODE_PRIVATE)

    var keyCode: Int
        get() = prefs.getInt("key_code", -1)
        set(value) = prefs.edit().putInt("key_code", value).apply()

    // Nothing Phone (3) gpio-keys Essential Key defaults to scanCode 250 (0x00fa)
    var scanCode: Int
        get() = prefs.getInt("scan_code", 250)
        set(value) = prefs.edit().putInt("scan_code", value).apply()

    var inputDevice: String
        get() = prefs.getString("input_device", "/dev/input/event0") ?: "/dev/input/event0"
        set(value) = prefs.edit().putString("input_device", value).apply()

    var longPressDelayMs: Long
        get() = prefs.getLong("long_press_ms", 400L).coerceIn(200L, 1200L)
        set(value) = prefs.edit().putLong("long_press_ms", value.coerceIn(200L, 1200L)).apply()

    var multiClickWindowMs: Long
        get() = prefs.getLong("multi_click_ms", 320L).coerceIn(180L, 700L)
        set(value) = prefs.edit().putLong("multi_click_ms", value.coerceIn(180L, 700L)).apply()

    var privilegeMode: PrivilegeMode
        get() = PrivilegeMode.fromId(prefs.getString("privilege_mode", PrivilegeMode.AUTO.id))
        set(value) = prefs.edit().putString("privilege_mode", value.id).apply()

    var rootScreenOffEnabled: Boolean
        get() = prefs.getBoolean("root_screen_off", true)
        set(value) = prefs.edit().putBoolean("root_screen_off", value).apply()

    var onlyAppsWhenUnlocked: Boolean
        get() = prefs.getBoolean("only_apps_unlocked", true)
        set(value) = prefs.edit().putBoolean("only_apps_unlocked", value).apply()

    var hudEnabled: Boolean
        get() = prefs.getBoolean("hud_enabled", true)
        set(value) = prefs.edit().putBoolean("hud_enabled", value).apply()

    var hudStyle: HudStyle
        get() = HudStyle.fromId(prefs.getString("hud_style", HudStyle.PILL.id))
        set(value) = prefs.edit().putString("hud_style", value.id).apply()

    var hudDurationMs: Long
        get() = prefs.getLong("hud_duration_ms", 1100L).coerceIn(300L, 4000L)
        set(value) = prefs.edit().putLong("hud_duration_ms", value.coerceIn(300L, 4000L)).apply()

    var hudBlurEnabled: Boolean
        get() = prefs.getBoolean("hud_blur_enabled", false)
        set(value) = prefs.edit().putBoolean("hud_blur_enabled", value).apply()

    var glassTintMode: String
        get() = prefs.getString("glass_tint_mode", "nothing") ?: "nothing"
        set(value) = prefs.edit().putString("glass_tint_mode", value).apply()

    var glassBlurPct: Int
        get() = prefs.getInt("glass_blur_pct", 58).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("glass_blur_pct", value.coerceIn(0, 100)).apply()

    var glassOpacityPct: Int
        get() = prefs.getInt("glass_opacity_pct", 63).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("glass_opacity_pct", value.coerceIn(0, 100)).apply()

    var glassBorderEnabled: Boolean
        get() = prefs.getBoolean("glass_border_enabled", false)
        set(value) = prefs.edit().putBoolean("glass_border_enabled", value).apply()

    var glassSyncNothingLayer: Boolean
        get() = prefs.getBoolean("glass_sync_nothing_layer", false)
        set(value) = prefs.edit().putBoolean("glass_sync_nothing_layer", value).apply()

    var pillPosYDp: Int
        get() = prefs.getInt("pill_pos_y_dp", 42).coerceIn(8, 120)
        set(value) = prefs.edit().putInt("pill_pos_y_dp", value.coerceIn(8, 120)).apply()

    var pillWidthDp: Int
        get() = prefs.getInt("pill_width_dp", 150).coerceIn(100, 320)
        set(value) = prefs.edit().putInt("pill_width_dp", value.coerceIn(100, 320)).apply()

    var pillHeightDp: Int
        get() = prefs.getInt("pill_height_dp", 42).coerceIn(32, 76)
        set(value) = prefs.edit().putInt("pill_height_dp", value.coerceIn(32, 76)).apply()

    var pillCornerDp: Int
        get() = prefs.getInt("pill_corner_dp", 28).coerceIn(4, 38)
        set(value) = prefs.edit().putInt("pill_corner_dp", value.coerceIn(4, 38)).apply()

    var pillAccentMode: String
        get() = prefs.getString("pill_accent_mode", "theme") ?: "theme"
        set(value) = prefs.edit().putString("pill_accent_mode", value).apply()

    var pillCardStyle: String
        get() = prefs.getString("pill_card_style", "filled") ?: "filled"
        set(value) = prefs.edit().putString("pill_card_style", value).apply()

    var edgeSideRight: Boolean
        get() = prefs.getBoolean("edge_side_right", true)
        set(value) = prefs.edit().putBoolean("edge_side_right", value).apply()

    var edgePositionY: Int
        get() = prefs.getInt("edge_pos_y", 41).coerceIn(10, 90)
        set(value) = prefs.edit().putInt("edge_pos_y", value.coerceIn(10, 90)).apply()

    var edgeDistanceX: Int
        get() = prefs.getInt("edge_dist_x", 9).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("edge_dist_x", value.coerceIn(0, 32)).apply()

    var edgeWidthDp: Int
        get() = prefs.getInt("edge_width_dp", 46).coerceIn(32, 96)
        set(value) = prefs.edit().putInt("edge_width_dp", value.coerceIn(32, 96)).apply()

    var edgeHeightDp: Int
        get() = prefs.getInt("edge_height_dp", 84).coerceIn(48, 160)
        set(value) = prefs.edit().putInt("edge_height_dp", value.coerceIn(48, 160)).apply()

    var edgeCornerDp: Int
        get() = prefs.getInt("edge_corner_dp", 18).coerceIn(4, 40)
        set(value) = prefs.edit().putInt("edge_corner_dp", value.coerceIn(4, 40)).apply()

    var edgeGlowEnabled: Boolean
        get() = prefs.getBoolean("edge_glow", true)
        set(value) = prefs.edit().putBoolean("edge_glow", value).apply()

    var edgeAccentMode: String
        get() = prefs.getString("edge_accent_mode", "theme") ?: "theme"
        set(value) = prefs.edit().putString("edge_accent_mode", value).apply()

    var edgeCardStyle: String
        get() = prefs.getString("edge_card_style", "filled") ?: "filled"
        set(value) = prefs.edit().putString("edge_card_style", value).apply()

    var edgeDurationMs: Long
        get() = prefs.getLong("edge_duration_ms", 700L).coerceIn(300L, 3000L)
        set(value) = prefs.edit().putLong("edge_duration_ms", value.coerceIn(300L, 3000L)).apply()

    var edgeBlurEnabled: Boolean
        get() = prefs.getBoolean("edge_blur_enabled", false)
        set(value) = prefs.edit().putBoolean("edge_blur_enabled", value).apply()

    var cornerChipCorner: String
        get() = prefs.getString("corner_chip_corner", if (prefs.getBoolean("corner_chip_right", true)) "top_right" else "top_left") ?: "top_right"
        set(value) = prefs.edit().putString("corner_chip_corner", value).apply()

    var cornerChipDurationMs: Long
        get() = prefs.getLong("corner_chip_duration_ms", 1100L).coerceIn(400L, 4000L)
        set(value) = prefs.edit().putLong("corner_chip_duration_ms", value.coerceIn(400L, 4000L)).apply()

    var cornerChipBlurEnabled: Boolean
        get() = prefs.getBoolean("corner_chip_blur", false)
        set(value) = prefs.edit().putBoolean("corner_chip_blur", value).apply()

    var cornerChipCardStyle: String
        get() = prefs.getString("corner_chip_card_style", "filled") ?: "filled"
        set(value) = prefs.edit().putString("corner_chip_card_style", value).apply()

    var cornerChipAccentMode: String
        get() = prefs.getString("corner_chip_accent", "theme") ?: "theme"
        set(value) = prefs.edit().putString("corner_chip_accent", value).apply()

    var keyPulseRight: Boolean
        get() = prefs.getBoolean("key_pulse_right", true)
        set(value) = prefs.edit().putBoolean("key_pulse_right", value).apply()

    var keyPulsePosY: Int
        get() = prefs.getInt("key_pulse_pos_y", 41).coerceIn(10, 90)
        set(value) = prefs.edit().putInt("key_pulse_pos_y", value.coerceIn(10, 90)).apply()

    var keyPulseHeightDp: Int
        get() = prefs.getInt("key_pulse_height_dp", 68).coerceIn(28, 160)
        set(value) = prefs.edit().putInt("key_pulse_height_dp", value.coerceIn(28, 160)).apply()

    var keyPulseAccentMode: String
        get() = prefs.getString("key_pulse_accent", "theme") ?: "theme"
        set(value) = prefs.edit().putString("key_pulse_accent", value).apply()

    var keyPulseDurationMs: Long
        get() = prefs.getLong("key_pulse_duration_ms", 550L).coerceIn(250L, 2000L)
        set(value) = prefs.edit().putLong("key_pulse_duration_ms", value.coerceIn(250L, 2000L)).apply()

    var edgeGlowSide: String
        get() = prefs.getString("edge_glow_side", "both") ?: "both"
        set(value) = prefs.edit().putString("edge_glow_side", value).apply()

    var edgeGlowAccentMode: String
        get() = prefs.getString("edge_glow_accent", "theme") ?: "theme"
        set(value) = prefs.edit().putString("edge_glow_accent", value).apply()

    var edgeGlowThicknessDp: Int
        get() = prefs.getInt("edge_glow_thickness_dp", 24).coerceIn(8, 56)
        set(value) = prefs.edit().putInt("edge_glow_thickness_dp", value.coerceIn(8, 56)).apply()

    var edgeGlowDurationMs: Long
        get() = prefs.getLong("edge_glow_duration_ms", 650L).coerceIn(250L, 2500L)
        set(value) = prefs.edit().putLong("edge_glow_duration_ms", value.coerceIn(250L, 2500L)).apply()

    var hapticEnabled: Boolean
        get() = prefs.getBoolean("haptic_enabled", true)
        set(value) = prefs.edit().putBoolean("haptic_enabled", value).apply()

    var themeMode: AppThemeMode
        get() = AppThemeMode.fromId(prefs.getString("theme_mode", AppThemeMode.DARK.id))
        set(value) = prefs.edit().putString("theme_mode", value.id).apply()

    var themeAccent: ThemeAccent
        get() = ThemeAccent.fromId(prefs.getString("theme_accent", ThemeAccent.RED.id))
        set(value) = prefs.edit().putString("theme_accent", value.id).apply()

    var language: AppLanguage
        get() = AppLanguage.fromCode(prefs.getString("app_language", AppLanguage.SYSTEM.code))
        set(value) = prefs.edit().putString("app_language", value.code).apply()

    fun getBinding(gesture: GestureType): GestureBinding {
        val defaultAction = when (gesture) {
            GestureType.SINGLE -> ActionType.NONE
            GestureType.DOUBLE -> ActionType.FLASHLIGHT
            GestureType.TRIPLE -> ActionType.SCREENSHOT
            GestureType.LONG -> ActionType.CIRCLE_TO_SEARCH
        }
        val actionId = prefs.getString("action_${gesture.key}", defaultAction.id)
        val pkg = prefs.getString("pkg_${gesture.key}", "") ?: ""
        val cmd = prefs.getString("cmd_${gesture.key}", "") ?: ""
        val extra = prefs.getString("extra_${gesture.key}", "") ?: ""
        return GestureBinding(ActionType.fromId(actionId), pkg, cmd, extra)
    }

    fun setBinding(gesture: GestureType, binding: GestureBinding) {
        prefs.edit()
            .putString("action_${gesture.key}", binding.action.id)
            .putString("pkg_${gesture.key}", binding.appPackage)
            .putString("cmd_${gesture.key}", binding.shellCommand)
            .putString("extra_${gesture.key}", binding.extraData)
            .apply()
    }

    fun getBinding(buttonId: String, gesture: GestureType): GestureBinding {
        if (buttonId == DEFAULT_BUTTON_ID) return getBinding(gesture)
        val p = "btn_${buttonId}_"
        val actionId = prefs.getString("${p}action_${gesture.key}", ActionType.NONE.id)
        val pkg = prefs.getString("${p}pkg_${gesture.key}", "") ?: ""
        val cmd = prefs.getString("${p}cmd_${gesture.key}", "") ?: ""
        val extra = prefs.getString("${p}extra_${gesture.key}", "") ?: ""
        return GestureBinding(ActionType.fromId(actionId), pkg, cmd, extra)
    }

    fun setBinding(buttonId: String, gesture: GestureType, binding: GestureBinding) {
        if (buttonId == DEFAULT_BUTTON_ID) {
            setBinding(gesture, binding)
            return
        }
        val p = "btn_${buttonId}_"
        prefs.edit()
            .putString("${p}action_${gesture.key}", binding.action.id)
            .putString("${p}pkg_${gesture.key}", binding.appPackage)
            .putString("${p}cmd_${gesture.key}", binding.shellCommand)
            .putString("${p}extra_${gesture.key}", binding.extraData)
            .apply()
    }

    fun getButtonProfiles(): List<ButtonProfile> {
        val primaryName = formatButtonName(keyCode, scanCode)
        val result = mutableListOf(ButtonProfile(DEFAULT_BUTTON_ID, primaryName, keyCode, scanCode))
        val raw = prefs.getString("extra_buttons_json", null) ?: return result
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank() || id == DEFAULT_BUTTON_ID) continue
                val kc = obj.optInt("kc", -1)
                val sc = obj.optInt("sc", 0)
                val name = obj.optString("name").ifBlank { formatButtonName(kc, sc) }
                result.add(ButtonProfile(id, name, kc, sc))
            }
        } catch (_: Throwable) {
        }
        return result
    }

    fun addButtonProfile(keyCode: Int, scanCode: Int): ButtonProfile {
        val existing = getButtonProfiles().firstOrNull {
            (scanCode > 0 && it.scanCode == scanCode) || (keyCode > 0 && it.keyCode == keyCode)
        }
        if (existing != null) return existing
        val id = "b${System.currentTimeMillis()}"
        val name = formatButtonName(keyCode, scanCode)
        val profile = ButtonProfile(id, name, keyCode, scanCode)
        val extras = getButtonProfiles().filter { it.id != DEFAULT_BUTTON_ID } + profile
        saveExtraButtons(extras)
        return profile
    }

    fun removeButtonProfile(id: String) {
        if (id == DEFAULT_BUTTON_ID) return
        val extras = getButtonProfiles().filter { it.id != DEFAULT_BUTTON_ID && it.id != id }
        saveExtraButtons(extras)
        val ed = prefs.edit()
        val p = "btn_${id}_"
        GestureType.entries.forEach { g ->
            ed.remove("${p}action_${g.key}")
            ed.remove("${p}pkg_${g.key}")
            ed.remove("${p}cmd_${g.key}")
            ed.remove("${p}extra_${g.key}")
        }
        ed.apply()
    }

    private fun saveExtraButtons(extras: List<ButtonProfile>) {
        val arr = JSONArray()
        extras.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("name", b.name)
                put("kc", b.keyCode)
                put("sc", b.scanCode)
            })
        }
        prefs.edit().putString("extra_buttons_json", arr.toString()).apply()
    }

    fun getPerAppRules(): List<PerAppRule> {
        val raw = prefs.getString("per_app_rules_json", null) ?: return emptyList()
        val out = mutableListOf<PerAppRule>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pkg = o.optString("pkg")
                val gKey = o.optString("g")
                val gesture = GestureType.entries.firstOrNull { it.key == gKey } ?: continue
                if (pkg.isBlank()) continue
                val binding = GestureBinding(
                    action = ActionType.fromId(o.optString("act")),
                    appPackage = o.optString("app"),
                    shellCommand = o.optString("cmd"),
                    extraData = o.optString("ext")
                )
                out.add(PerAppRule(pkg, gesture, binding))
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun savePerAppRule(rule: PerAppRule) {
        val updated = getPerAppRules()
            .filterNot { it.pkg == rule.pkg && it.gesture == rule.gesture } + rule
        savePerAppRulesList(updated)
    }

    fun removePerAppRule(pkg: String, gesture: GestureType) {
        val updated = getPerAppRules().filterNot { it.pkg == pkg && it.gesture == gesture }
        savePerAppRulesList(updated)
    }

    fun findPerAppRule(pkg: String?, gesture: GestureType): GestureBinding? {
        if (pkg.isNullOrBlank()) return null
        return getPerAppRules().firstOrNull { it.pkg == pkg && it.gesture == gesture }?.binding
    }

    private fun savePerAppRulesList(rules: List<PerAppRule>) {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(JSONObject().apply {
                put("pkg", r.pkg)
                put("g", r.gesture.key)
                put("act", r.binding.action.id)
                put("app", r.binding.appPackage)
                put("cmd", r.binding.shellCommand)
                put("ext", r.binding.extraData)
            })
        }
        prefs.edit().putString("per_app_rules_json", arr.toString()).apply()
    }

    fun exportToJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        val entries = JSONObject()
        prefs.all.forEach { (k, v) ->
            val item = JSONObject()
            when (v) {
                is Boolean -> { item.put("t", "b"); item.put("v", v) }
                is Int -> { item.put("t", "i"); item.put("v", v) }
                is Long -> { item.put("t", "l"); item.put("v", v) }
                is Float -> { item.put("t", "f"); item.put("v", v.toDouble()) }
                is String -> { item.put("t", "s"); item.put("v", v) }
            }
            if (item.has("t")) entries.put(k, item)
        }
        root.put("entries", entries)
        return root.toString(2)
    }

    fun importFromJson(raw: String): Boolean {
        return try {
            val root = JSONObject(raw)
            val entries = root.optJSONObject("entries") ?: return false
            val ed = prefs.edit().clear()
            val keys = entries.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = entries.optJSONObject(k) ?: continue
                when (item.optString("t")) {
                    "b" -> ed.putBoolean(k, item.optBoolean("v"))
                    "i" -> ed.putInt(k, item.optInt("v"))
                    "l" -> ed.putLong(k, item.optLong("v"))
                    "f" -> ed.putFloat(k, item.optDouble("v").toFloat())
                    "s" -> ed.putString(k, item.optString("v"))
                }
            }
            ed.apply()
            true
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        const val DEFAULT_BUTTON_ID = "default"

        fun formatButtonName(keyCode: Int, scanCode: Int): String = when {
            keyCode > 0 -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
                .replace('_', ' ')
            scanCode == 250 -> "Essential Key"
            else -> "Key #$scanCode"
        }
    }
}
