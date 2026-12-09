package com.nothing.essentialremapper.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import com.nothing.essentialremapper.action.ActionExecutor
import com.nothing.essentialremapper.gesture.EssentialGestureDetector
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.privilege.PrivilegeManager
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Optional Root foreground service that monitors /dev/input/event* directly via getevent,
 * guaranteeing Essential Key gestures work even when the display is off / in deep sleep.
 */
class RootInputService : Service() {

    private lateinit var config: ConfigStore
    private lateinit var executor: ActionExecutor
    private val detectors = mutableMapOf<String, EssentialGestureDetector>()
    private lateinit var powerManager: PowerManager
    private val wakeLock: PowerManager.WakeLock by lazy {
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EssentialRemapper:Key").apply {
            setReferenceCounted(false)
        }
    }

    @Volatile
    private var running = false
    private var rootProcess: Process? = null

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
    }

    override fun onCreate() {
        super.onCreate()
        config = ConfigStore(this)
        executor = ActionExecutor(this)
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        startForegroundNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running && PrivilegeManager.hasRoot()) {
            running = true
            Thread(::readInputLoop, "EssentialRootInput").start()
        }
        return START_STICKY
    }

    private fun readInputLoop() {
        val device = config.inputDevice.ifBlank { "/dev/input/event0" }
        while (running) {
            try {
                val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "getevent $device"))
                rootProcess = proc
                val reader = BufferedReader(InputStreamReader(proc.inputStream))
                while (running) {
                    val line = reader.readLine() ?: break
                    val parts = line.trim().split(WHITESPACE_REGEX)
                    if (parts.size < 3) continue
                    val type = parts[0].toIntOrNull(16) ?: continue
                    val code = parts[1].toIntOrNull(16) ?: continue
                    val value = parts[2].toIntOrNull(16) ?: continue
                    if (type != 1) continue // EV_KEY

                    val profile = config.getButtonProfiles().firstOrNull { it.scanCode > 0 && it.scanCode == code }
                        ?: continue

                    // When screen is interactive and AccessibilityService is alive, let Accessibility handle it
                    // so events aren't double-processed. When screen is OFF, RootInputService takes over.
                    val accessibilityActive = EssentialAccessibilityService.instance != null
                    if (powerManager.isInteractive && accessibilityActive) continue

                    val det = synchronized(detectors) {
                        detectors.getOrPut(profile.id) {
                            EssentialGestureDetector(config, profile.id) { gesture ->
                                executor.execute(gesture, profile.id, profile.keyCode)
                            }
                        }
                    }

                    if (value == 1) {
                        acquireShortWakeLock()
                        det.onKeyDown()
                    } else if (value == 0) {
                        det.onKeyUp()
                    }
                }
                proc.waitFor()
            } catch (_: Throwable) {
            }
            if (running) {
                try {
                    Thread.sleep(1500)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun acquireShortWakeLock() {
        try {
            wakeLock.acquire(1500L)
        } catch (_: Throwable) {
        }
    }

    private fun startForegroundNotification() {
        val channelId = "essential_root_listener"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Essential Root Listener", NotificationManager.IMPORTANCE_MIN)
        )
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("Essential Remapper (Root)")
            .setContentText("Мониторинг кнопки при выключенном экране")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()
        startForeground(101, notif)
    }

    override fun onDestroy() {
        running = false
        rootProcess?.destroy()
        synchronized(detectors) {
            detectors.values.forEach { it.reset() }
            detectors.clear()
        }
        executor.shutdown()
        try {
            if (wakeLock.isHeld) wakeLock.release()
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
