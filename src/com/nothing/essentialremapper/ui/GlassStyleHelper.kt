package com.nothing.essentialremapper.ui

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Xml
import com.nothing.essentialremapper.model.AppExecutors
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.privilege.PrivilegeManager
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Unified optical glass configuration and NothingLayer sync helper.
 * Mirrors NothingLayer's GlassStyleConfig perceptual curves (p^1.5 blur, p^1.6 opacity)
 * and tint blending (Neutral Nothing vs Material You accent).
 */
object GlassStyleHelper {

    const val TINT_NOTHING = "nothing"
    const val TINT_MATERIAL = "material"

    const val DEFAULT_BLUR_PCT = 58
    const val DEFAULT_OPACITY_PCT = 63
    const val DEFAULT_BORDER = false

    const val NOTHING_LAYER_PKG = "com.nothing.blurshortcuts"
    private const val NL_PREFS_URI = "content://com.nothing.blurshortcuts.prefs"
    private const val NL_METHOD_GET_PREFS = "get_prefs"

    data class GlassPreset(
        val id: String,
        val nameKey: String,
        val blurPct: Int,
        val opacityPct: Int
    )

    val BUILT_IN_PRESETS = listOf(
        GlassPreset("clear", "glass_preset_clear", 35, 25),
        GlassPreset("balanced", "glass_preset_balanced", 58, 58),
        GlassPreset("frosted", "glass_preset_frosted", 78, 75),
        GlassPreset("ultra", "glass_preset_ultra", 100, 90)
    )

    data class SyncedGlassValues(
        val tintMode: String,
        val blurPct: Int,
        val opacityPct: Int,
        val borderEnabled: Boolean
    )

    sealed class SyncResult {
        data class Success(val values: SyncedGlassValues) : SyncResult()
        object NotInstalled : SyncResult()
        object AccessDenied : SyncResult()
    }

    @Volatile
    private var cachedAccentDark = 0

    @Volatile
    private var cachedAccentLight = 0

    @Volatile
    private var accentCacheTs = 0L

    @Volatile
    private var lastAutoSyncTs = 0L

    /** Perceptual gamma (p^1.5) mapping 0..100% -> 0..64 dp (matches NothingLayer). */
    fun pctToDp(pct: Int): Int {
        val p = pct.coerceIn(0, 100)
        if (p == 0) return 0
        val norm = p / 100.0
        return (norm.pow(1.5) * 64.0).roundToInt().coerceIn(1, 64)
    }

    /** Perceptual gamma (p^1.6) mapping 0..100% opacity -> 0..2.1x alpha scale (matches NothingLayer). */
    fun opacityToScale(opacityPct: Int): Float {
        val p = opacityPct.coerceIn(0, 100)
        if (p == 0) return 0f
        val norm = p / 100.0
        return (norm.pow(1.6) * 2.1).toFloat()
    }

    /**
     * Adjusts a base frosted glass ARGB tint color using selected tint mode
     * (Neutral Nothing vs Material You wallpaper accent) and opacity slider (0..100%, 63 ~ 1.0x stock).
     */
    fun adjustTintColor(
        ctx: Context?,
        baseColor: Int,
        isDark: Boolean,
        tintMode: String,
        opacityPct: Int
    ): Int {
        var r = Color.red(baseColor)
        var g = Color.green(baseColor)
        var b = Color.blue(baseColor)
        val a = Color.alpha(baseColor)

        if (TINT_MATERIAL == tintMode && ctx != null && Build.VERSION.SDK_INT >= 31) {
            try {
                val now = SystemClock.uptimeMillis()
                var accent = if (isDark) cachedAccentDark else cachedAccentLight
                if (accent == 0 || (now - accentCacheTs) > 2000L) {
                    cachedAccentDark = ctx.getColor(android.R.color.system_accent1_700)
                    cachedAccentLight = ctx.getColor(android.R.color.system_accent1_300)
                    accentCacheTs = now
                    accent = if (isDark) cachedAccentDark else cachedAccentLight
                }
                val mix = if (isDark) 0.34f else 0.45f
                r = (r * (1f - mix) + Color.red(accent) * mix).roundToInt()
                g = (g * (1f - mix) + Color.green(accent) * mix).roundToInt()
                b = (b * (1f - mix) + Color.blue(accent) * mix).roundToInt()
            } catch (_: Throwable) {
            }
        }

        val scale = opacityToScale(opacityPct)
        val newA = (a * scale).roundToInt().coerceIn(0, 242)
        return Color.argb(
            newA,
            r.coerceIn(0, 255),
            g.coerceIn(0, 255),
            b.coerceIn(0, 255)
        )
    }

    fun isNothingLayerInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(NOTHING_LAYER_PKG, 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Reads NothingLayer's overlay glass preferences (tint, blur %, opacity %, border)
     * via ContentProvider first, then Root SharedPreferences XML fallback.
     * Must be called off the main thread.
     */
    fun readFromNothingLayer(context: Context): SyncResult {
        if (!isNothingLayerInstalled(context)) return SyncResult.NotInstalled

        // 1. Try NothingLayer's PrefsProvider directly (works when caller package is whitelisted)
        readViaContentProvider(context)?.let { return SyncResult.Success(it) }

        // 2. Try Root fallback (NothingLayer is an LSPosed module, so Root is typically available)
        if (PrivilegeManager.hasRoot()) {
            readViaRootContentCall()?.let { return SyncResult.Success(it) }
            readViaRootPrefsXml()?.let { return SyncResult.Success(it) }
        }

        return SyncResult.AccessDenied
    }

    /**
     * Synchronizes ConfigStore from NothingLayer and persists synced values.
     * Must be called off the main thread.
     */
    fun syncFromNothingLayer(context: Context): SyncResult {
        val result = readFromNothingLayer(context)
        if (result is SyncResult.Success) {
            val cfg = ConfigStore(context)
            cfg.glassTintMode = result.values.tintMode
            cfg.glassBlurPct = result.values.blurPct
            cfg.glassOpacityPct = result.values.opacityPct
            cfg.glassBorderEnabled = result.values.borderEnabled
            cfg.glassSyncNothingLayer = true
        }
        return result
    }

    /**
     * Lightweight throttled background sync when "Sync with NothingLayer" preset is active,
     * keeping HUD glass aligned if the user changes NothingLayer settings.
     */
    fun autoRefreshIfSyncedAsync(context: Context, onUpdated: (() -> Unit)? = null) {
        val cfg = ConfigStore(context)
        if (!cfg.glassSyncNothingLayer) return
        val now = SystemClock.uptimeMillis()
        if (now - lastAutoSyncTs < 8000L) return
        lastAutoSyncTs = now

        val appCtx = context.applicationContext
        AppExecutors.io.execute {
            val res = readFromNothingLayer(appCtx)
            if (res is SyncResult.Success) {
                val c = ConfigStore(appCtx)
                if (!c.glassSyncNothingLayer) return@execute
                val changed = c.glassTintMode != res.values.tintMode ||
                    c.glassBlurPct != res.values.blurPct ||
                    c.glassOpacityPct != res.values.opacityPct ||
                    c.glassBorderEnabled != res.values.borderEnabled
                if (changed) {
                    c.glassTintMode = res.values.tintMode
                    c.glassBlurPct = res.values.blurPct
                    c.glassOpacityPct = res.values.opacityPct
                    c.glassBorderEnabled = res.values.borderEnabled
                    onUpdated?.invoke()
                }
            }
        }
    }

    private fun readViaContentProvider(context: Context): SyncedGlassValues? {
        return try {
            val bundle: Bundle = context.contentResolver.call(
                Uri.parse(NL_PREFS_URI),
                NL_METHOD_GET_PREFS,
                null,
                null
            ) ?: return null
            val rawTint = bundle.getString("glass_tint_mode", TINT_NOTHING)
            val tint = if (rawTint == TINT_MATERIAL) TINT_MATERIAL else TINT_NOTHING
            val blur = when {
                bundle.containsKey("glass_overlay_blur") -> bundle.getInt("glass_overlay_blur", DEFAULT_BLUR_PCT)
                bundle.containsKey("glass_hun_blur") -> bundle.getInt("glass_hun_blur", DEFAULT_BLUR_PCT)
                else -> DEFAULT_BLUR_PCT
            }.coerceIn(0, 100)
            val opacity = when {
                bundle.containsKey("glass_overlay_opacity") -> bundle.getInt("glass_overlay_opacity", DEFAULT_OPACITY_PCT)
                bundle.containsKey("glass_hun_opacity") -> bundle.getInt("glass_hun_opacity", DEFAULT_OPACITY_PCT)
                else -> DEFAULT_OPACITY_PCT
            }.coerceIn(0, 100)
            val border = when {
                bundle.containsKey("glass_overlay_border") -> bundle.getBoolean("glass_overlay_border", DEFAULT_BORDER)
                bundle.containsKey("glass_hun_border") -> bundle.getBoolean("glass_hun_border", DEFAULT_BORDER)
                else -> DEFAULT_BORDER
            }
            SyncedGlassValues(tint, blur, opacity, border)
        } catch (_: Throwable) {
            null
        }
    }

    private fun readViaRootContentCall(): SyncedGlassValues? {
        val res = PrivilegeManager.runRootShell(
            "content call --uri $NL_PREFS_URI --method $NL_METHOD_GET_PREFS"
        )
        if (!res.ok || !res.output.contains("Bundle[{")) return null
        return parseContentCallBundle(res.output)
    }

    private fun parseContentCallBundle(output: String): SyncedGlassValues? {
        return try {
            val start = output.indexOf("Bundle[{")
            if (start < 0) return null
            val end = output.lastIndexOf("}]")
            if (end <= start + 8) return null
            val inner = output.substring(start + 8, end)
            val kv = mutableMapOf<String, String>()
            val regex = Regex("""([a-zA-Z0-9_]+)=([^,\]]*)""")
            for (m in regex.findAll(inner)) {
                kv[m.groupValues[1]] = m.groupValues[2].trim()
            }
            if (kv.isEmpty()) return null

            val rawTint = kv["glass_tint_mode"] ?: TINT_NOTHING
            val tint = if (rawTint == TINT_MATERIAL) TINT_MATERIAL else TINT_NOTHING
            val blur = (kv["glass_overlay_blur"]?.toIntOrNull()
                ?: kv["glass_hun_blur"]?.toIntOrNull()
                ?: DEFAULT_BLUR_PCT).coerceIn(0, 100)
            val opacity = (kv["glass_overlay_opacity"]?.toIntOrNull()
                ?: kv["glass_hun_opacity"]?.toIntOrNull()
                ?: DEFAULT_OPACITY_PCT).coerceIn(0, 100)
            val border = (kv["glass_overlay_border"] ?: kv["glass_hun_border"])
                ?.equals("true", ignoreCase = true) ?: DEFAULT_BORDER
            SyncedGlassValues(tint, blur, opacity, border)
        } catch (_: Throwable) {
            null
        }
    }

    private fun readViaRootPrefsXml(): SyncedGlassValues? {
        val cmd = "cat /data/misc/*/prefs/$NOTHING_LAYER_PKG/blur_prefs.xml " +
            "/data/user/0/$NOTHING_LAYER_PKG/shared_prefs/blur_prefs.xml " +
            "/data/user_de/0/$NOTHING_LAYER_PKG/shared_prefs/blur_prefs.xml 2>/dev/null"
        val res = PrivilegeManager.runRootShell(cmd)
        if (res.output.contains("<map")) {
            parseSharedPrefsXml(res.output)?.let { return it }
        }
        return null
    }

    private fun parseSharedPrefsXml(xmlText: String): SyncedGlassValues? {
        return try {
            val strings = mutableMapOf<String, String>()
            val ints = mutableMapOf<String, Int>()
            val bools = mutableMapOf<String, Boolean>()

            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xmlText))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name
                    val name = parser.getAttributeValue(null, "name")
                    if (name != null) {
                        when (tag) {
                            "int" -> parser.getAttributeValue(null, "value")?.toIntOrNull()?.let { ints[name] = it }
                            "boolean" -> parser.getAttributeValue(null, "value")?.let { bools[name] = (it == "true") }
                            "string" -> strings[name] = parser.nextText()
                        }
                    }
                }
                event = parser.next()
            }

            val rawTint = strings["glass_tint_mode"] ?: TINT_NOTHING
            val tint = if (rawTint == TINT_MATERIAL) TINT_MATERIAL else TINT_NOTHING
            val blur = (ints["glass_overlay_blur"] ?: ints["glass_hun_blur"] ?: DEFAULT_BLUR_PCT).coerceIn(0, 100)
            val opacity = (ints["glass_overlay_opacity"] ?: ints["glass_hun_opacity"] ?: DEFAULT_OPACITY_PCT).coerceIn(0, 100)
            val border = bools["glass_overlay_border"] ?: bools["glass_hun_border"] ?: DEFAULT_BORDER
            SyncedGlassValues(tint, blur, opacity, border)
        } catch (_: Throwable) {
            null
        }
    }
}
