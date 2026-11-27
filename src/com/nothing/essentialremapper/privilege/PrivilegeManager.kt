package com.nothing.essentialremapper.privilege

import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.PrivilegeMode
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ShellResult(val ok: Boolean, val output: String)

/**
 * Unified privilege abstraction supporting Root (KernelSU/Magisk), Shizuku, and ADB fallback.
 */
object PrivilegeManager {
    val ESSENTIAL_PACKAGES = listOf(
        "com.nothing.ntessentialspace",
        "com.nothing.ntessentialrecorder"
    )

    @Volatile
    private var cachedRoot: Boolean? = null

    fun hasRoot(forceRefresh: Boolean = false): Boolean {
        if (!forceRefresh) cachedRoot?.let { return it }
        val ok = try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val out = BufferedReader(InputStreamReader(p.inputStream)).readText()
            p.waitFor(2, TimeUnit.SECONDS)
            p.exitValue() == 0 && out.contains("uid=0")
        } catch (_: Throwable) {
            false
        }
        cachedRoot = ok
        return ok
    }

    fun isShizukuInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun isShizukuRunning(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasShizukuPermission(): Boolean = try {
        isShizukuRunning() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestShizukuPermission(requestCode: Int = 1001) {
        try {
            if (isShizukuRunning() && !hasShizukuPermission()) {
                Shizuku.requestPermission(requestCode)
            }
        } catch (_: Throwable) {
        }
    }

    fun resolveEffectiveMode(config: ConfigStore): PrivilegeMode {
        return when (config.privilegeMode) {
            PrivilegeMode.ROOT -> if (hasRoot()) PrivilegeMode.ROOT else PrivilegeMode.ADB
            PrivilegeMode.SHIZUKU -> if (hasShizukuPermission()) PrivilegeMode.SHIZUKU else PrivilegeMode.ADB
            PrivilegeMode.ADB -> PrivilegeMode.ADB
            PrivilegeMode.AUTO -> when {
                hasRoot() -> PrivilegeMode.ROOT
                hasShizukuPermission() -> PrivilegeMode.SHIZUKU
                else -> PrivilegeMode.ADB
            }
        }
    }

    fun runPrivilegedShell(config: ConfigStore, command: String): ShellResult {
        return when (resolveEffectiveMode(config)) {
            PrivilegeMode.ROOT -> runRootShell(command)
            PrivilegeMode.SHIZUKU -> runShizukuShell(command)
            PrivilegeMode.ADB, PrivilegeMode.AUTO -> ShellResult(false, "Требуется Root или Shizuku")
        }
    }

    fun runRootShell(command: String): ShellResult {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            val out = BufferedReader(InputStreamReader(p.inputStream)).readText().trim()
            val err = BufferedReader(InputStreamReader(p.errorStream)).readText().trim()
            p.waitFor(5, TimeUnit.SECONDS)
            val ok = p.exitValue() == 0
            ShellResult(ok, if (out.isNotEmpty()) out else err)
        } catch (t: Throwable) {
            ShellResult(false, t.message ?: "Root error")
        }
    }

    fun runShizukuShell(command: String): ShellResult {
        if (!hasShizukuPermission()) return ShellResult(false, "Нет прав Shizuku")
        return try {
            val binder = Shizuku.getBinder() ?: return ShellResult(false, "Shizuku binder null")
            val service = IShizukuService.Stub.asInterface(binder)
            val proc = service.newProcess(arrayOf("sh", "-c", command), null, null)
            val out = BufferedReader(
                InputStreamReader(android.os.ParcelFileDescriptor.AutoCloseInputStream(proc.inputStream))
            ).readText().trim()
            val err = BufferedReader(
                InputStreamReader(android.os.ParcelFileDescriptor.AutoCloseInputStream(proc.errorStream))
            ).readText().trim()
            val code = proc.waitFor()
            proc.destroy()
            ShellResult(code == 0, if (out.isNotEmpty()) out else err)
        } catch (t: Throwable) {
            ShellResult(false, t.message ?: "Shizuku error")
        }
    }

    fun setEssentialPackagesEnabled(config: ConfigStore, enabled: Boolean): ShellResult {
        val action = if (enabled) "enable" else "disable-user --user 0"
        val cmd = ESSENTIAL_PACKAGES.joinToString(" && ") { pkg ->
            "pm $action $pkg"
        }
        return runPrivilegedShell(config, cmd)
    }

    fun areEssentialPackagesDisabled(context: Context): Boolean {
        val pm = context.packageManager
        return ESSENTIAL_PACKAGES.all { pkg ->
            try {
                val state = pm.getApplicationEnabledSetting(pkg)
                state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                    state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            } catch (_: Throwable) {
                true
            }
        }
    }

    /**
     * Triggers Google Circle to Search directly via Android's contextual_search system service,
     * working even when the system Navigation Bar / gesture pill is completely hidden.
     */
    fun triggerCircleToSearch(config: ConfigStore): ShellResult {
        val txCode = if (android.os.Build.VERSION.SDK_INT >= 36) 3 else 1
        val mode = resolveEffectiveMode(config)
        if (mode == PrivilegeMode.SHIZUKU) {
            // Fast path: direct Binder transaction through ShizukuBinderWrapper (<5ms)
            if (transactContextualSearchViaShizuku(txCode)) {
                return ShellResult(true, "CtS (Shizuku Binder)")
            }
            return runShizukuShell("service call contextual_search $txCode i32 1")
        }
        if (mode == PrivilegeMode.ROOT) {
            return runRootShell("service call contextual_search $txCode i32 1")
        }
        return ShellResult(false, "Для Circle to Search нужен Root или Shizuku")
    }

    private fun transactContextualSearchViaShizuku(txCode: Int): Boolean {
        return try {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            val rawBinder = getService.invoke(null, "contextual_search") as? IBinder ?: return false
            val wrapped = ShizukuBinderWrapper(rawBinder)
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken("android.app.contextualsearch.IContextualSearchManager")
                data.writeInt(1) // ENTRYPOINT_LONG_PRESS_NAV_HANDLE
                val ok = wrapped.transact(txCode, data, reply, IBinder.FLAG_ONEWAY)
                ok
            } finally {
                data.recycle()
                reply.recycle()
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun buildAdbDisableCommands(): String {
        return ESSENTIAL_PACKAGES.joinToString("\n") {
            "adb shell pm disable-user --user 0 $it"
        }
    }
}
