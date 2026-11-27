package com.nothing.essentialremapper.model

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.LruCache
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Shared daemon IO thread pool and lightweight app metadata/icon cache
 * to avoid per-screen executor creation and repeated PackageManager queries.
 */
object AppExecutors {
    private val counter = AtomicInteger(1)

    val io: ExecutorService = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "EssentialIO-${counter.getAndIncrement()}").apply { isDaemon = true }
    }

    private val appMetaCache = LruCache<String, Pair<String, Drawable?>>(32)

    fun getAppMeta(context: Context, pkg: String): Pair<String, Drawable?> {
        if (pkg.isBlank()) return pkg to null
        appMetaCache.get(pkg)?.let { return it }
        val pm = context.packageManager
        val label = try {
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Throwable) {
            pkg
        }
        val icon = try {
            pm.getApplicationIcon(pkg)
        } catch (_: Throwable) {
            null
        }
        val meta = label to icon
        appMetaCache.put(pkg, meta)
        return meta
    }
}
