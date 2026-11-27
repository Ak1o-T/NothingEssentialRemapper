package com.nothing.essentialremapper.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.nothing.essentialremapper.model.AppStrings

/**
 * Centered floating app dock ("Apps Column") in Nothing OS styling.
 * Tapping outside dismisses it; tapping an app launches it immediately.
 */
class AppsColumnOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var rootView: View? = null

    fun show(packages: List<String>) {
        if (packages.isEmpty() || !Settings.canDrawOverlays(context)) return
        handler.post {
            dismissImmediate()
            NothingTheme.initFonts(context)
            AppStrings.sync(context)
            val dp = { v: Int -> NothingTheme.dp(context, v) }
            val pm = context.packageManager

            val resolvedApps = packages.mapNotNull { pkg ->
                try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    Triple(pkg, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info))
                } catch (_: Throwable) {
                    null
                }
            }
            if (resolvedApps.isEmpty()) return@post

            val backdrop = FrameLayout(context).apply {
                setBackgroundColor(Color.parseColor("#88000000"))
                alpha = 0f
                setOnTouchListener { _, event ->
                    if (event.action == MotionEvent.ACTION_DOWN) {
                        dismiss()
                        true
                    } else {
                        false
                    }
                }
            }

            val displayHeight = context.resources.displayMetrics.heightPixels
            val cardWidth = dp(276).coerceAtMost(context.resources.displayMetrics.widthPixels - dp(48))
            val maxListHeight = (displayHeight * 0.56f).toInt()

            val columnCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(28).toFloat()
                    setColor(NothingTheme.bgInt)
                    setStroke(dp(1), NothingTheme.dividerInt)
                }
                elevation = dp(20).toFloat()
                isClickable = true
                isFocusable = true
                layoutParams = FrameLayout.LayoutParams(
                    cardWidth,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }

            // Header row: accent dot + title + count
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(2), dp(4), dp(12))
            }
            headerRow.addView(View(context).apply {
                val size = dp(8)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(10) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(NothingTheme.accentInt)
                }
            })
            headerRow.addView(TextView(context).apply {
                text = AppStrings.str("apps_column_header")
                setTextColor(NothingTheme.textPrimaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = NothingTheme.ndot
                letterSpacing = 0.06f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            })
            headerRow.addView(TextView(context).apply {
                text = resolvedApps.size.toString()
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = NothingTheme.ndot
            })
            columnCard.addView(headerRow)

            // Scrollable app cards list capped at maxListHeight
            val scroll = object : ScrollView(context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    val cappedSpec = MeasureSpec.makeMeasureSpec(maxListHeight, MeasureSpec.AT_MOST)
                    super.onMeasure(widthMeasureSpec, cappedSpec)
                }
            }.apply {
                isVerticalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val list = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }

            resolvedApps.forEachIndexed { idx, (pkg, label, icon) ->
                val item = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(14), dp(10))
                    background = NothingTheme.rippleBg(context, NothingTheme.surfaceInt, 18)
                    clipToOutline = true
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx < resolvedApps.lastIndex) bottomMargin = dp(8)
                    }
                    setOnClickListener {
                        dismissImmediate()
                        pm.getLaunchIntentForPackage(pkg)?.let { launch ->
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launch)
                        }
                    }
                }
                item.addView(ImageView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) }
                    setImageDrawable(icon)
                })
                item.addView(TextView(context).apply {
                    text = label
                    setTextColor(NothingTheme.textPrimaryInt)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = NothingTheme.ntypeRegular
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                item.addView(TextView(context).apply {
                    text = "›"
                    setTextColor(NothingTheme.textSecondaryInt)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    typeface = NothingTheme.ntypeRegular
                    setPadding(dp(6), 0, 0, 0)
                })
                list.addView(item)
            }

            scroll.addView(list)
            columnCard.addView(scroll)
            backdrop.addView(columnCard)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            columnCard.alpha = 0f
            columnCard.scaleX = 0.92f
            columnCard.scaleY = 0.92f
            try {
                windowManager.addView(backdrop, params)
                rootView = backdrop
                backdrop.animate()
                    .alpha(1f)
                    .setDuration(180L)
                    .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
                    .start()
                columnCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .withLayer()
                    .setDuration(200L)
                    .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
                    .start()
            } catch (_: Throwable) {
                rootView = null
            }
        }
    }

    private fun dismiss() {
        val view = rootView ?: return
        view.animate()
            .alpha(0f)
            .withLayer()
            .setDuration(130L)
            .withEndAction { dismissImmediate() }
            .start()
    }

    private fun dismissImmediate() {
        rootView?.let { v ->
            try {
                windowManager.removeViewImmediate(v)
            } catch (_: Throwable) {
            }
        }
        rootView = null
    }
}
