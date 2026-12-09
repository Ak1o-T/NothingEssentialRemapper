package com.nothing.essentialremapper.ui

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.nothing.essentialremapper.model.ActionType
import com.nothing.essentialremapper.model.AppExecutors
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.GestureBinding
import com.nothing.essentialremapper.model.GestureType
import com.nothing.essentialremapper.model.PerAppRule

/**
 * Nothing OS bottom-sheet for managing Per-App button gesture overrides.
 */
object PerAppSheet {

    fun show(activity: Activity, onChanged: (() -> Unit)? = null) {
        NothingTheme.initFonts(activity)
        val config = ConfigStore(activity)
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dp = { v: Int -> NothingTheme.dp(activity, v) }

        val rootContainer = FrameLayout(activity)
        val scrim = View(activity).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(scrim)

        val maxSheetHeight = (activity.resources.displayMetrics.heightPixels * 0.82f).toInt()
        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(NothingTheme.bgInt)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootContainer.addView(sheet)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            sheet.setPadding(dp(18), dp(16), dp(18), dp(18) + bars.bottom)
            insets
        }

        var isDismissing = false
        fun dismissAnimated() {
            if (isDismissing) return
            isDismissing = true
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(500).toFloat()
            scrim.animate().alpha(0f).setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f)).start()
            sheet.animate().translationY(h).withLayer().setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction { dialog.dismiss() }.start()
        }

        scrim.setOnClickListener { dismissAnimated() }

        val dragZone = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(2)
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(3).toFloat()
                setColor(Color.parseColor("#52525A"))
            }
        })

        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(12))
        }
        val titleView = TextView(activity).apply {
            text = AppStrings.str("per_app_title").uppercase()
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val countBadge = TextView(activity).apply {
            setTextColor(NothingTheme.accentInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = NothingTheme.ndot
        }
        headerRow.addView(titleView)
        headerRow.addView(countBadge)
        dragZone.addView(headerRow)
        sheet.addView(dragZone)

        val searchInput = EditText(activity).apply {
            hint = AppStrings.str("picker_search_apps")
            setHintTextColor(NothingTheme.textSecondaryInt)
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = NothingTheme.ntypeRegular
            setSingleLine(true)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(NothingTheme.surfaceInt)
                setStroke(dp(1), NothingTheme.dividerInt)
            }
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        sheet.addView(searchInput)

        val scrollView = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (maxSheetHeight * 0.56f).toInt()
            )
        }
        val contentBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(contentBox)
        sheet.addView(scrollView)

        val bottomBtn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = NothingTheme.rippleBg(activity, NothingTheme.accentInt, 18)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val bottomBtnLabel = TextView(activity).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.06f
        }
        bottomBtn.addView(bottomBtnLabel)
        sheet.addView(bottomBtn)

        var mode = 0 // 0 = rules list, 1 = pick app, 2 = pick gesture
        var pickedAppPkg = ""
        var cachedApps: List<Pair<String, String>> = emptyList()

        fun renderRules() {
            mode = 0
            searchInput.visibility = View.GONE
            searchInput.setText("")
            titleView.text = AppStrings.str("per_app_title").uppercase()
            val rules = config.getPerAppRules()
            countBadge.text = rules.size.toString()
            contentBox.removeAllViews()

            if (rules.isEmpty()) {
                contentBox.addView(TextView(activity).apply {
                    text = AppStrings.str("per_app_empty")
                    setTextColor(NothingTheme.textSecondaryInt)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = NothingTheme.ntypeRegular
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(36), dp(16), dp(36))
                })
            } else {
                rules.forEach { rule ->
                    val (appName, icon) = AppExecutors.getAppMeta(activity, rule.pkg)
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(12), dp(12), dp(12))
                        background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
                        clipToOutline = true
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(8) }
                    }
                    if (icon != null) {
                        row.addView(ImageView(activity).apply {
                            setImageDrawable(icon)
                            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(12) }
                        })
                    }
                    val col = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val gShort = when (rule.gesture) {
                        GestureType.SINGLE -> "1×"
                        GestureType.DOUBLE -> "2×"
                        GestureType.TRIPLE -> "3×"
                        GestureType.LONG -> "HOLD"
                    }
                    col.addView(TextView(activity).apply {
                        text = "$appName • $gShort"
                        setTextColor(NothingTheme.textPrimaryInt)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                        typeface = NothingTheme.ntypeRegular
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    col.addView(TextView(activity).apply {
                        text = AppStrings.actionLabel(rule.binding.action)
                        setTextColor(NothingTheme.textSecondaryInt)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = NothingTheme.ntypeRegular
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(2), 0, 0)
                    })
                    row.addView(col)
                    row.addView(TextView(activity).apply {
                        text = "✕"
                        setTextColor(NothingTheme.textSecondaryInt)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        setPadding(dp(12), dp(6), dp(8), dp(6))
                        setOnClickListener {
                            config.removePerAppRule(rule.pkg, rule.gesture)
                            onChanged?.invoke()
                            renderRules()
                        }
                    })
                    contentBox.addView(row)
                }
            }
            bottomBtn.background = NothingTheme.rippleBg(activity, NothingTheme.accentInt, 18)
            bottomBtnLabel.setTextColor(Color.WHITE)
            bottomBtnLabel.text = "+  ${AppStrings.str("per_app_add")}"
            bottomBtn.setOnClickListener {
                mode = 1
                searchInput.visibility = View.VISIBLE
                titleView.text = AppStrings.str("per_app_pick_app").uppercase()
                bottomBtn.background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 18)
                bottomBtnLabel.setTextColor(NothingTheme.textPrimaryInt)
                bottomBtnLabel.text = AppStrings.str("back")
                bottomBtn.setOnClickListener { renderRules() }
                contentBox.removeAllViews()
                contentBox.addView(TextView(activity).apply {
                    text = "…"
                    setTextColor(NothingTheme.textSecondaryInt)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(24), 0, dp(24))
                })

                fun showApps(filter: String) {
                    val q = filter.trim().lowercase()
                    contentBox.removeAllViews()
                    val filtered = if (q.isEmpty()) cachedApps else cachedApps.filter {
                        it.first.lowercase().contains(q) || it.second.lowercase().contains(q)
                    }
                    filtered.take(80).forEach { (name, pkg) ->
                        val row = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(14), dp(12), dp(14), dp(12))
                            background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 16)
                            clipToOutline = true
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(8) }
                            setOnClickListener {
                                pickedAppPkg = pkg
                                mode = 2
                                searchInput.visibility = View.GONE
                                titleView.text = name.uppercase()
                                contentBox.removeAllViews()
                                GestureType.entries.forEach { g ->
                                    val gRow = LinearLayout(activity).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                        setPadding(dp(16), dp(15), dp(16), dp(15))
                                        background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 16)
                                        clipToOutline = true
                                        layoutParams = LinearLayout.LayoutParams(
                                            LinearLayout.LayoutParams.MATCH_PARENT,
                                            LinearLayout.LayoutParams.WRAP_CONTENT
                                        ).apply { bottomMargin = dp(8) }
                                        setOnClickListener {
                                            val cur = config.findPerAppRule(pickedAppPkg, g) ?: GestureBinding(ActionType.NONE)
                                            ActionPickerSheet.show(activity, g, cur) { binding ->
                                                if (binding.action == ActionType.NONE) {
                                                    config.removePerAppRule(pickedAppPkg, g)
                                                } else {
                                                    config.savePerAppRule(PerAppRule(pickedAppPkg, g, binding))
                                                }
                                                onChanged?.invoke()
                                                renderRules()
                                            }
                                        }
                                    }
                                    gRow.addView(TextView(activity).apply {
                                        text = AppStrings.gestureLabel(g)
                                        setTextColor(NothingTheme.textPrimaryInt)
                                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                                        typeface = NothingTheme.ntypeRegular
                                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    })
                                    gRow.addView(TextView(activity).apply {
                                        text = "›"
                                        setTextColor(NothingTheme.textSecondaryInt)
                                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                                    })
                                    contentBox.addView(gRow)
                                }
                            }
                        }
                        val col = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        col.addView(TextView(activity).apply {
                            text = name
                            setTextColor(NothingTheme.textPrimaryInt)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                            typeface = NothingTheme.ntypeRegular
                        })
                        col.addView(TextView(activity).apply {
                            text = pkg
                            setTextColor(NothingTheme.textSecondaryInt)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                            typeface = NothingTheme.ntypeRegular
                        })
                        row.addView(col)
                        contentBox.addView(row)
                    }
                }

                if (cachedApps.isNotEmpty()) {
                    showApps(searchInput.text?.toString() ?: "")
                } else {
                    AppExecutors.io.execute {
                        val pm = activity.packageManager
                        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        val loaded = pm.queryIntentActivities(launch, 0)
                            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
                            .distinctBy { it.second }
                            .sortedBy { it.first.lowercase() }
                        cachedApps = loaded
                        activity.runOnUiThread {
                            if (dialog.isShowing && mode == 1) {
                                showApps(searchInput.text?.toString() ?: "")
                            }
                        }
                    }
                }
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (mode == 1 && cachedApps.isNotEmpty()) {
                    val q = s?.toString()?.trim()?.lowercase() ?: ""
                    contentBox.removeAllViews()
                    val filtered = if (q.isEmpty()) cachedApps else cachedApps.filter {
                        it.first.lowercase().contains(q) || it.second.lowercase().contains(q)
                    }
                    filtered.take(80).forEach { (name, pkg) ->
                        val row = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(14), dp(12), dp(14), dp(12))
                            background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 16)
                            clipToOutline = true
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(8) }
                            setOnClickListener {
                                pickedAppPkg = pkg
                                mode = 2
                                searchInput.visibility = View.GONE
                                titleView.text = name.uppercase()
                                contentBox.removeAllViews()
                                GestureType.entries.forEach { g ->
                                    val gRow = LinearLayout(activity).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                        setPadding(dp(16), dp(15), dp(16), dp(15))
                                        background = NothingTheme.rippleBg(activity, NothingTheme.surfaceInt, 16)
                                        clipToOutline = true
                                        layoutParams = LinearLayout.LayoutParams(
                                            LinearLayout.LayoutParams.MATCH_PARENT,
                                            LinearLayout.LayoutParams.WRAP_CONTENT
                                        ).apply { bottomMargin = dp(8) }
                                        setOnClickListener {
                                            val cur = config.findPerAppRule(pickedAppPkg, g) ?: GestureBinding(ActionType.NONE)
                                            ActionPickerSheet.show(activity, g, cur) { binding ->
                                                if (binding.action == ActionType.NONE) {
                                                    config.removePerAppRule(pickedAppPkg, g)
                                                } else {
                                                    config.savePerAppRule(PerAppRule(pickedAppPkg, g, binding))
                                                }
                                                onChanged?.invoke()
                                                renderRules()
                                            }
                                        }
                                    }
                                    gRow.addView(TextView(activity).apply {
                                        text = AppStrings.gestureLabel(g)
                                        setTextColor(NothingTheme.textPrimaryInt)
                                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                                        typeface = NothingTheme.ntypeRegular
                                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    })
                                    gRow.addView(TextView(activity).apply {
                                        text = "›"
                                        setTextColor(NothingTheme.textSecondaryInt)
                                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                                    })
                                    contentBox.addView(gRow)
                                }
                            }
                        }
                        val col = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        col.addView(TextView(activity).apply {
                            text = name
                            setTextColor(NothingTheme.textPrimaryInt)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                            typeface = NothingTheme.ntypeRegular
                        })
                        col.addView(TextView(activity).apply {
                            text = pkg
                            setTextColor(NothingTheme.textSecondaryInt)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                            typeface = NothingTheme.ntypeRegular
                        })
                        row.addView(col)
                        contentBox.addView(row)
                    }
                }
            }
        })

        renderRules()

        var dragStartY = 0f
        var startTranslationY = 0f
        var velocityTracker: VelocityTracker? = null
        dragZone.setOnTouchListener { _, ev ->
            if (isDismissing) return@setOnTouchListener true
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartY = ev.rawY
                    startTranslationY = sheet.translationY
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(ev)
                    val dy = (ev.rawY - dragStartY).coerceAtLeast(0f)
                    sheet.translationY = startTranslationY + dy
                    val h = sheet.height.coerceAtLeast(1).toFloat()
                    scrim.alpha = (1f - (dy / h)).coerceIn(0f, 1f)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.addMovement(ev)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null
                    val h = sheet.height.coerceAtLeast(1).toFloat()
                    if (sheet.translationY > h * 0.25f || vy > 1200f) {
                        dismissAnimated()
                    } else {
                        sheet.animate().translationY(0f).setDuration(220L)
                            .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.2f, 1f)).start()
                        scrim.animate().alpha(1f).setDuration(220L).start()
                    }
                    true
                }
                else -> false
            }
        }

        sheet.visibility = View.INVISIBLE
        dialog.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dialog.window)
        dialog.show()

        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(500).toFloat()
            sheet.translationY = h
            sheet.visibility = View.VISIBLE
            scrim.animate().alpha(1f).setDuration(240L)
                .setInterpolator(PathInterpolator(0.2f, 0f, 0f, 1f)).start()
            sheet.animate().translationY(0f).withLayer().setDuration(280L)
                .setInterpolator(PathInterpolator(0.18f, 0.9f, 0.2f, 1f)).start()
        }
    }
}
