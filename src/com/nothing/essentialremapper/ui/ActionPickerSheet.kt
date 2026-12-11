package com.nothing.essentialremapper.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.nothing.essentialremapper.R
import com.nothing.essentialremapper.model.ActionType
import com.nothing.essentialremapper.model.AppStrings
import com.nothing.essentialremapper.model.GestureBinding
import com.nothing.essentialremapper.model.GestureType
import java.util.concurrent.Executors

/**
 * In-sheet multi-page action picker modeled after buttonoo's bottom sheet.
 * Preloads apps/shortcuts off the main thread and filters pre-built views via visibility
 * for 0ms instant search + smooth 120fps appearance.
 */
object ActionPickerSheet {

    const val REQ_CREATE_SHORTCUT = 4091
    var pendingShortcutGesture: GestureType? = null
    var pendingShortcutCallback: ((GestureBinding) -> Unit)? = null

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val iconCache = android.util.LruCache<String, Drawable>(64)

    private fun bindAppIcon(
        pm: PackageManager,
        key: String?,
        resolveInfo: android.content.pm.ResolveInfo?,
        iv: ImageView
    ) {
        if (key == null || resolveInfo == null) {
            iv.tag = null
            iv.setImageDrawable(null)
            return
        }
        val cached = iconCache.get(key)
        if (cached != null) {
            iv.tag = key
            iv.setImageDrawable(cached)
            return
        }
        iv.tag = key
        iv.setImageDrawable(null)
        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val loaded = try { resolveInfo.loadIcon(pm) } catch (_: Throwable) { null }
            if (loaded != null) {
                iconCache.put(key, loaded)
                mainHandler.post {
                    if (iv.tag == key) {
                        iv.setImageDrawable(loaded)
                    }
                }
            }
        }
    }

    private enum class Page {
        MAIN,
        APPS_COLUMN,
        LAUNCH_APP,
        APP_SHORTCUT,
        SPECIFIC_APP,
        SPECIFIC_ACTIVITY,
        SHELL_INPUT
    }

    private data class AppItem(
        val name: String,
        val nameLower: String,
        val pkg: String,
        val pkgLower: String,
        val resolveInfo: android.content.pm.ResolveInfo
    )

    private data class ActionEntry(
        val title: String,
        val subtitle: String?,
        val action: ActionType,
        val searchBlob: String
    )

    private data class FilterableRow(
        val view: View,
        val searchText: String,
        val showOnlyWhenQuerying: Boolean = false
    )

    fun iconForAction(action: ActionType): Int = when (action) {
        ActionType.CIRCLE_TO_SEARCH -> R.drawable.ic_act_search
        ActionType.FLASHLIGHT -> R.drawable.ic_act_flashlight
        ActionType.CAMERA -> R.drawable.ic_act_camera
        ActionType.SCREENSHOT -> R.drawable.ic_act_screenshot
        ActionType.VOLUME_UP -> R.drawable.ic_act_vol_up
        ActionType.VOLUME_DOWN -> R.drawable.ic_act_vol_down
        ActionType.VOLUME_MUTE -> R.drawable.ic_act_vol_mute
        ActionType.VOLUME_PANEL -> R.drawable.ic_act_vol_panel
        ActionType.BRIGHTNESS_UP -> R.drawable.ic_act_bright_up
        ActionType.BRIGHTNESS_DOWN -> R.drawable.ic_act_bright_down
        ActionType.RINGER_CYCLE -> R.drawable.ic_act_ringer
        ActionType.DND_TOGGLE -> R.drawable.ic_act_dnd
        ActionType.VOICE_ASSISTANT -> R.drawable.ic_act_assistant
        ActionType.MEDIA_PLAY_PAUSE -> R.drawable.ic_act_play_pause
        ActionType.MEDIA_NEXT -> R.drawable.ic_act_next
        ActionType.MEDIA_PREV -> R.drawable.ic_act_prev
        ActionType.SHELL_COMMAND -> R.drawable.ic_act_shell
        ActionType.APPS_COLUMN -> R.drawable.ic_act_apps_col
        ActionType.LAUNCH_APP -> R.drawable.ic_act_launch_app
        ActionType.APP_SHORTCUT -> R.drawable.ic_act_shortcut
        ActionType.SPECIFIC_ACTIVITY -> R.drawable.ic_act_activity
        ActionType.LOCK_SCREEN -> R.drawable.ic_act_lock
        ActionType.NOTIFICATIONS -> R.drawable.ic_act_notif
        ActionType.QUICK_SETTINGS -> R.drawable.ic_act_qs
        ActionType.NAV_BACK -> R.drawable.ic_act_back
        ActionType.NAV_HOME -> R.drawable.ic_act_home
        ActionType.NAV_RECENTS -> R.drawable.ic_act_recents
        ActionType.SPLIT_SCREEN -> R.drawable.ic_act_split
        ActionType.HAPP_VPN -> R.drawable.ic_act_vpn
        ActionType.NONE -> R.drawable.ic_act_clear
    }

    fun show(
        activity: Activity,
        gesture: GestureType,
        current: GestureBinding,
        onSelected: (GestureBinding) -> Unit
    ) {
        NothingTheme.initFonts(activity)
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

        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), 0)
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
        var statusBarTop = 0
        var navBarBottom = 0

        var isDismissing = false
        fun dismissAnimated(onDone: (() -> Unit)? = null) {
            if (isDismissing) return
            isDismissing = true
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(520).toFloat()
            scrim.animate()
                .alpha(0f)
                .setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .start()
            sheet.animate()
                .translationY(h)
                .withLayer()
                .setDuration(200L)
                .setInterpolator(PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction {
                    dialog.dismiss()
                    onDone?.invoke()
                }
                .start()
        }

        scrim.setOnClickListener { dismissAnimated() }
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                dismissAnimated()
                true
            } else {
                false
            }
        }

        // Top draggable zone (handle bar + header)
        val dragZone = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
        }
        dragZone.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(2)
                bottomMargin = dp(12)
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
            setPadding(0, 0, 0, dp(10))
        }
        val backBtn = TextView(activity).apply {
            text = "‹"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = NothingTheme.ntypeRegular
            setPadding(dp(2), 0, dp(14), 0)
            visibility = View.GONE
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val eyebrowView = TextView(activity).apply {
            text = gesture.label.uppercase()
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.08f
        }
        val headingView = TextView(activity).apply {
            text = "ВЫБЕРИТЕ ДЕЙСТВИЕ"
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = NothingTheme.ndot
            letterSpacing = 0.04f
            setPadding(0, dp(2), 0, 0)
        }
        titleCol.addView(eyebrowView)
        titleCol.addView(headingView)
        headerRow.addView(backBtn)
        headerRow.addView(titleCol)
        dragZone.addView(headerRow)
        sheet.addView(dragZone)

        val searchInput = EditText(activity).apply {
            hint = AppStrings.str("picker_search_all")
            setHintTextColor(NothingTheme.textSecondaryInt)
            setTextColor(NothingTheme.textPrimaryInt)
            highlightColor = Color.argb(
                95,
                Color.red(NothingTheme.accentInt),
                Color.green(NothingTheme.accentInt),
                Color.blue(NothingTheme.accentInt)
            )
            textCursorDrawable?.let { setTextCursorDrawable(it.mutate().apply { setTint(NothingTheme.accentInt) }) }
            textSelectHandle?.let { setTextSelectHandle(it.mutate().apply { setTint(NothingTheme.accentInt) }) }
            textSelectHandleLeft?.let { setTextSelectHandleLeft(it.mutate().apply { setTint(NothingTheme.accentInt) }) }
            textSelectHandleRight?.let { setTextSelectHandleRight(it.mutate().apply { setTint(NothingTheme.accentInt) }) }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = NothingTheme.ntypeRegular
            isSingleLine = true
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(NothingTheme.surfaceInt)
                setStroke(dp(1), NothingTheme.borderInt)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        sheet.addView(searchInput)

        val collapsedListHeight = (activity.resources.displayMetrics.heightPixels * 0.54f).toInt()
        val listScroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                collapsedListHeight
            )
        }
        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(18))
        }
        listScroll.addView(listContainer)

        val recycledListView = ListView(activity).apply {
            divider = null
            dividerHeight = 0
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setSelector(android.R.color.transparent)
            setPadding(0, 0, 0, dp(18))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                collapsedListHeight
            )
        }

        sheet.addView(listScroll)
        sheet.addView(recycledListView)

        rootContainer.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            statusBarTop = bars.top
            navBarBottom = bars.bottom
            sheet.setPadding(dp(18), dp(16), dp(18), 0)
            listContainer.setPadding(0, 0, 0, dp(18) + navBarBottom)
            recycledListView.setPadding(0, 0, 0, dp(18) + navBarBottom)
            insets
        }

        val footerBtn = Button(activity).apply {
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = NothingTheme.ndot
            background = NothingTheme.rippleBg(activity, NothingTheme.accentInt, 18)
            clipToOutline = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(18)
            }
        }
        sheet.addView(footerBtn)

        val pm = activity.packageManager
        var cachedApps: List<AppItem>? = null
        var cachedShortcuts: List<AppItem>? = null
        val activitiesCache = mutableMapOf<String, List<Pair<String, Boolean>>>()

        var currentPage = Page.MAIN
        var selectedActivityPkg = ""
        var mainBuilt = false
        var lastMainQuery = ""
        var specificAppPos = 0
        var specificAppTop = 0
        val activeRows = mutableListOf<FilterableRow>()
        var mainExtraAppsAppended = false

        data class ListRowData(
            val title: String,
            val subtitle: String,
            val icon: Drawable? = null,
            val selected: Boolean,
            val hasArrow: Boolean,
            val searchKey: String,
            val iconKey: String? = null,
            val resolveInfo: android.content.pm.ResolveInfo? = null,
            val onClick: () -> Unit
        )

        var allListData: List<ListRowData> = emptyList()
        var filteredListData: List<ListRowData> = emptyList()

        val listAdapter = object : BaseAdapter() {
            override fun getCount(): Int = filteredListData.size
            override fun getItem(position: Int): ListRowData = filteredListData[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val item = filteredListData[position]
                val holder: Triple<LinearLayout, ImageView, Pair<TextView, TextView>>
                val wrapper: FrameLayout
                if (convertView is FrameLayout && convertView.tag is Triple<*, *, *>) {
                    wrapper = convertView
                    @Suppress("UNCHECKED_CAST")
                    holder = convertView.tag as Triple<LinearLayout, ImageView, Pair<TextView, TextView>>
                } else {
                    wrapper = FrameLayout(activity).apply {
                        layoutParams = AbsListView.LayoutParams(
                            AbsListView.LayoutParams.MATCH_PARENT,
                            AbsListView.LayoutParams.WRAP_CONTENT
                        )
                        setPadding(0, 0, 0, dp(8))
                    }
                    val card = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(12), dp(16), dp(12))
                        clipToOutline = true
                    }
                    val iv = ImageView(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(12) }
                    }
                    val col = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val t1 = TextView(activity).apply {
                        setTextColor(NothingTheme.textPrimaryInt)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = NothingTheme.ntypeRegular
                        maxLines = 1
                    }
                    val t2 = TextView(activity).apply {
                        setTextColor(NothingTheme.textSecondaryInt)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        typeface = NothingTheme.ntypeRegular
                        setPadding(0, dp(2), 0, 0)
                        maxLines = 1
                    }
                    val rightDot = View(activity).apply {
                        val size = dp(10)
                        layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(8) }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(NothingTheme.accentInt)
                        }
                    }
                    val rightArrow = TextView(activity).apply {
                        text = "›"
                        setTextColor(NothingTheme.textSecondaryInt)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        typeface = NothingTheme.ntypeRegular
                        setPadding(dp(8), 0, 0, 0)
                    }
                    col.addView(t1)
                    col.addView(t2)
                    card.addView(iv)
                    card.addView(col)
                    card.addView(rightArrow)
                    card.addView(rightDot)
                    wrapper.addView(card)
                    holder = Triple(card, iv, t1 to t2)
                    wrapper.tag = holder
                }

                val (card, iv, texts) = holder
                texts.first.text = item.title
                texts.second.text = item.subtitle
                if (item.resolveInfo != null) {
                    iv.visibility = View.VISIBLE
                    bindAppIcon(pm, item.iconKey, item.resolveInfo, iv)
                } else if (item.icon != null) {
                    iv.tag = null
                    iv.visibility = View.VISIBLE
                    iv.setImageDrawable(item.icon)
                } else {
                    iv.tag = null
                    iv.visibility = View.GONE
                }
                card.background = NothingTheme.rippleBg(
                    activity,
                    if (item.selected) NothingTheme.selectedCardInt else NothingTheme.surfaceInt,
                    18
                )
                val rightArrow = card.getChildAt(2)
                val rightDot = card.getChildAt(3)
                rightArrow.visibility = if (item.hasArrow) View.VISIBLE else View.GONE
                rightDot.visibility = if (!item.hasArrow && item.selected) View.VISIBLE else View.GONE
                card.setOnClickListener { item.onClick() }
                return wrapper
            }
        }
        recycledListView.adapter = listAdapter

        val appsColSelection = if (current.action == ActionType.APPS_COLUMN) {
            current.extraData.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        } else {
            mutableSetOf()
        }

        fun loadAppsSync(): List<AppItem> {
            cachedApps?.let { return it }
            val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(launchIntent, 0)
                .map {
                    val name = it.loadLabel(pm).toString()
                    val pkg = it.activityInfo.packageName
                    AppItem(name, name.lowercase(), pkg, pkg.lowercase(), it)
                }
                .distinctBy { it.pkg }
                .sortedBy { it.nameLower }
            cachedApps = list
            return list
        }

        fun loadShortcutsSync(): List<AppItem> {
            cachedShortcuts?.let { return it }
            val list = pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
                .map {
                    val name = it.loadLabel(pm).toString()
                    val pkg = "${it.activityInfo.packageName}/${it.activityInfo.name}"
                    AppItem(name, name.lowercase(), pkg, pkg.lowercase(), it)
                }
                .sortedBy { it.nameLower }
            cachedShortcuts = list
            return list
        }

        fun getActivitiesFor(pkg: String): List<Pair<String, Boolean>> =
            activitiesCache.getOrPut(pkg) {
                try {
                    val info = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                    info.activities?.map { it.name to it.exported }?.sortedBy { it.first } ?: emptyList()
                } catch (_: Throwable) {
                    emptyList()
                }
            }

        val builtInActions = listOf(
            ActionEntry(AppStrings.actionLabel(ActionType.CIRCLE_TO_SEARCH), AppStrings.str("picker_sub_cts"), ActionType.CIRCLE_TO_SEARCH, "circle to search cts поиск экран гугл"),
            ActionEntry(AppStrings.actionLabel(ActionType.FLASHLIGHT), AppStrings.str("picker_sub_flashlight"), ActionType.FLASHLIGHT, "toggle flashlight torch свет фонарь"),
            ActionEntry(AppStrings.actionLabel(ActionType.CAMERA), AppStrings.str("picker_sub_camera"), ActionType.CAMERA, "open camera фото видео"),
            ActionEntry(AppStrings.actionLabel(ActionType.SCREENSHOT), AppStrings.str("picker_sub_screenshot"), ActionType.SCREENSHOT, "screenshot снимок экрана"),
            ActionEntry(AppStrings.actionLabel(ActionType.VOLUME_UP), AppStrings.str("picker_sub_vol_up"), ActionType.VOLUME_UP, "volume up громче звук"),
            ActionEntry(AppStrings.actionLabel(ActionType.VOLUME_DOWN), AppStrings.str("picker_sub_vol_down"), ActionType.VOLUME_DOWN, "volume down тише звук"),
            ActionEntry(AppStrings.actionLabel(ActionType.VOLUME_MUTE), AppStrings.str("picker_sub_vol_mute"), ActionType.VOLUME_MUTE, "toggle mute без звука тишина"),
            ActionEntry(AppStrings.actionLabel(ActionType.VOLUME_PANEL), AppStrings.str("picker_sub_vol_panel"), ActionType.VOLUME_PANEL, "volume control panel панель громкости"),
            ActionEntry(AppStrings.actionLabel(ActionType.BRIGHTNESS_UP), AppStrings.str("picker_sub_bright_up"), ActionType.BRIGHTNESS_UP, "increase brightness ярче экран"),
            ActionEntry(AppStrings.actionLabel(ActionType.BRIGHTNESS_DOWN), AppStrings.str("picker_sub_bright_down"), ActionType.BRIGHTNESS_DOWN, "decrease brightness темнее экран"),
            ActionEntry(AppStrings.actionLabel(ActionType.RINGER_CYCLE), AppStrings.str("picker_sub_ringer"), ActionType.RINGER_CYCLE, "cycle ringer mode звонок вибро без звука"),
            ActionEntry(AppStrings.actionLabel(ActionType.DND_TOGGLE), AppStrings.str("picker_sub_dnd"), ActionType.DND_TOGGLE, "do not disturb dnd не беспокоить"),
            ActionEntry(AppStrings.actionLabel(ActionType.VOICE_ASSISTANT), AppStrings.str("picker_sub_assistant"), ActionType.VOICE_ASSISTANT, "voice assistant gemini google голосовой помощник"),
            ActionEntry(AppStrings.actionLabel(ActionType.MEDIA_PLAY_PAUSE), AppStrings.str("picker_sub_play_pause"), ActionType.MEDIA_PLAY_PAUSE, "media play pause музыка пауза"),
            ActionEntry(AppStrings.actionLabel(ActionType.MEDIA_NEXT), AppStrings.str("picker_sub_next"), ActionType.MEDIA_NEXT, "media next track следующий трек"),
            ActionEntry(AppStrings.actionLabel(ActionType.MEDIA_PREV), AppStrings.str("picker_sub_prev"), ActionType.MEDIA_PREV, "media previous track предыдущий трек"),
            ActionEntry(AppStrings.actionLabel(ActionType.LOCK_SCREEN), AppStrings.str("picker_sub_lock"), ActionType.LOCK_SCREEN, "lock screen блокировка экран выключить"),
            ActionEntry(AppStrings.actionLabel(ActionType.NOTIFICATIONS), AppStrings.str("picker_sub_notif"), ActionType.NOTIFICATIONS, "notifications shade шторка уведомления"),
            ActionEntry(AppStrings.actionLabel(ActionType.QUICK_SETTINGS), AppStrings.str("picker_sub_qs"), ActionType.QUICK_SETTINGS, "quick settings быстрые настройки плитки"),
            ActionEntry(AppStrings.actionLabel(ActionType.NAV_BACK), AppStrings.str("picker_sub_back"), ActionType.NAV_BACK, "back navigation назад"),
            ActionEntry(AppStrings.actionLabel(ActionType.NAV_HOME), AppStrings.str("picker_sub_home"), ActionType.NAV_HOME, "home screen домой главный"),
            ActionEntry(AppStrings.actionLabel(ActionType.NAV_RECENTS), AppStrings.str("picker_sub_recents"), ActionType.NAV_RECENTS, "recent apps недавние задачи"),
            ActionEntry(AppStrings.actionLabel(ActionType.SPLIT_SCREEN), AppStrings.str("picker_sub_split"), ActionType.SPLIT_SCREEN, "split screen разделенный экран два окна"),
            ActionEntry(AppStrings.actionLabel(ActionType.HAPP_VPN), AppStrings.str("picker_sub_happ_vpn"), ActionType.HAPP_VPN, "happ vpn proxy впн переключить toggle"),
            ActionEntry(AppStrings.actionLabel(ActionType.SHELL_COMMAND), null, ActionType.SHELL_COMMAND, "shell command root shizuku терминал команда")
        )

        val appToolsEntries = listOf(
            ActionEntry(AppStrings.actionLabel(ActionType.APPS_COLUMN), AppStrings.str("picker_sub_apps_col"), ActionType.APPS_COLUMN, "apps column колонка док"),
            ActionEntry(AppStrings.actionLabel(ActionType.LAUNCH_APP), AppStrings.str("picker_sub_launch"), ActionType.LAUNCH_APP, "launch an app запуск приложения открыть"),
            ActionEntry(AppStrings.actionLabel(ActionType.APP_SHORTCUT), AppStrings.str("picker_sub_shortcut"), ActionType.APP_SHORTCUT, "app shortcut ярлык"),
            ActionEntry(AppStrings.actionLabel(ActionType.SPECIFIC_ACTIVITY), AppStrings.str("picker_sub_activity"), ActionType.SPECIFIC_ACTIVITY, "specific activity экран компонент"),
            ActionEntry(AppStrings.actionLabel(ActionType.NONE), AppStrings.str("picker_sub_none"), ActionType.NONE, "clear this gesture очистить сброс заглушка")
        )

        fun launchShortcutCreator(sc: AppItem) {
            val pkg = sc.pkg.substringBefore('/')
            val cls = sc.pkg.substringAfter('/')
            dismissAnimated {
                val createIntent = Intent(Intent.ACTION_CREATE_SHORTCUT).apply {
                    setClassName(pkg, cls)
                }
                pendingShortcutGesture = gesture
                pendingShortcutCallback = onSelected
                try {
                    activity.startActivityForResult(createIntent, REQ_CREATE_SHORTCUT)
                } catch (_: Throwable) {
                    Toast.makeText(activity, "Не удалось открыть настройку ярлыка", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val filterInterp = PathInterpolator(0.2f, 0f, 0f, 1f)
        fun applyFilter(query: String, animateChanges: Boolean) {
            val q = query.trim().lowercase()
            if (currentPage != Page.MAIN && currentPage != Page.SHELL_INPUT) {
                filteredListData = if (q.isEmpty()) allListData else allListData.filter { it.searchKey.contains(q) }
                listAdapter.notifyDataSetChanged()
                recycledListView.setSelection(0)
                return
            }
            if (q == lastMainQuery && !animateChanges) return
            val queryChanged = q != lastMainQuery
            lastMainQuery = q
            var animIdx = 0
            for (row in activeRows) {
                val shouldShow = if (q.isEmpty()) {
                    !row.showOnlyWhenQuerying
                } else {
                    row.searchText.contains(q)
                }
                val wasVisible = row.view.visibility == View.VISIBLE
                if (shouldShow) {
                    if (!wasVisible) {
                        row.view.visibility = View.VISIBLE
                        if (animateChanges && animIdx < 10) {
                            row.view.alpha = 0f
                            row.view.translationY = dp(8).toFloat()
                            row.view.animate()
                                .alpha(1f)
                                .translationY(0f)
                                .withLayer()
                                .setStartDelay(animIdx * 12L)
                                .setDuration(140L)
                                .setInterpolator(filterInterp)
                                .start()
                            animIdx++
                        } else {
                            row.view.alpha = 1f
                            row.view.translationY = 0f
                        }
                    }
                } else if (wasVisible) {
                    row.view.animate().cancel()
                    row.view.visibility = View.GONE
                }
            }
            if (queryChanged) {
                listScroll.scrollTo(0, 0)
            }
        }

        fun appendMainAppsAndShortcuts(apps: List<AppItem>, shortcuts: List<AppItem>) {
            if (currentPage != Page.MAIN || mainExtraAppsAppended) return
            mainExtraAppsAppended = true
            apps.forEach { app ->
                val selected = current.action == ActionType.LAUNCH_APP && current.appPackage == app.pkg
                val card = appRowCard(activity, app.name, app.pkg, null, selected, iconKey = app.pkg, resolveInfo = app.resolveInfo) {
                    dismissAnimated {
                        onSelected(GestureBinding(ActionType.LAUNCH_APP, appPackage = app.pkg))
                    }
                }
                card.visibility = View.GONE
                listContainer.addView(card)
                activeRows.add(FilterableRow(card, "${app.nameLower} ${app.pkgLower}", showOnlyWhenQuerying = true))
            }
            shortcuts.forEach { sc ->
                val pkg = sc.pkg.substringBefore('/')
                val card = appRowCard(activity, sc.name, "$pkg • ярлык", null, false, iconKey = sc.pkg, resolveInfo = sc.resolveInfo) {
                    launchShortcutCreator(sc)
                }
                card.visibility = View.GONE
                listContainer.addView(card)
                activeRows.add(FilterableRow(card, "${sc.nameLower} ${sc.pkgLower} ярлык shortcut", showOnlyWhenQuerying = true))
            }
            val q = searchInput.text?.toString() ?: ""
            if (q.isNotBlank()) {
                applyFilter(q, animateChanges = true)
            }
        }

        fun animatePageTransition(targetView: View, direction: Int) {
            if (direction == 0) return
            val dx = dp(28) * direction.toFloat()
            targetView.alpha = 0f
            targetView.translationX = dx
            targetView.animate()
                .alpha(1f)
                .translationX(0f)
                .withLayer()
                .setDuration(190L)
                .setInterpolator(filterInterp)
                .start()

            headingView.alpha = 0f
            headingView.translationX = dx * 0.5f
            headingView.animate()
                .alpha(1f)
                .translationX(0f)
                .withLayer()
                .setDuration(190L)
                .setInterpolator(filterInterp)
                .start()
        }

        fun buildPage(page: Page, direction: Int = 0) {
            if (currentPage == Page.SPECIFIC_APP && page == Page.SPECIFIC_ACTIVITY) {
                specificAppPos = recycledListView.firstVisiblePosition
                specificAppTop = recycledListView.getChildAt(0)?.top ?: 0
            }
            currentPage = page
            footerBtn.visibility = View.GONE
            searchInput.visibility = View.VISIBLE
            backBtn.visibility = if (page == Page.MAIN) View.GONE else View.VISIBLE

            val useRecycledList = page != Page.MAIN && page != Page.SHELL_INPUT
            listScroll.visibility = if (useRecycledList) View.GONE else View.VISIBLE
            recycledListView.visibility = if (useRecycledList) View.VISIBLE else View.GONE

            when (page) {
                Page.MAIN -> {
                    eyebrowView.text = AppStrings.gestureLabel(gesture).uppercase()
                    headingView.text = AppStrings.str("picker_choose_action")
                    searchInput.hint = AppStrings.str("picker_search_all")

                    if (!mainBuilt) {
                        mainBuilt = true
                        activeRows.clear()
                        mainExtraAppsAppended = false
                        listContainer.removeAllViews()
                        listScroll.scrollTo(0, 0)

                        builtInActions.forEach { entry ->
                            val selected = current.action == entry.action
                            val card = rowCard(
                                activity,
                                entry.title,
                                entry.subtitle,
                                selected,
                                hasArrow = entry.action == ActionType.SHELL_COMMAND,
                                iconRes = iconForAction(entry.action)
                            ) {
                                if (entry.action == ActionType.SHELL_COMMAND) {
                                    if (searchInput.text?.isNotEmpty() == true) searchInput.setText("")
                                    buildPage(Page.SHELL_INPUT, direction = 1)
                                } else {
                                    dismissAnimated {
                                        onSelected(GestureBinding(entry.action))
                                    }
                                }
                            }
                            listContainer.addView(card)
                            activeRows.add(FilterableRow(card, "${entry.title.lowercase()} ${entry.searchBlob}"))
                        }

                        val secHeader = NothingTheme.sectionHeader(activity, AppStrings.str("picker_sec_apps"))
                        listContainer.addView(secHeader)
                        activeRows.add(FilterableRow(secHeader, "приложения управление apps column launch shortcut activity clear"))

                        appToolsEntries.forEach { entry ->
                            val selected = current.action == entry.action && entry.action != ActionType.NONE
                            val hasSub = entry.action != ActionType.NONE
                            val card = rowCard(
                                activity,
                                entry.title,
                                entry.subtitle,
                                selected,
                                hasArrow = hasSub,
                                iconRes = iconForAction(entry.action)
                            ) {
                                when (entry.action) {
                                    ActionType.APPS_COLUMN -> {
                                        if (searchInput.text?.isNotEmpty() == true) searchInput.setText("")
                                        buildPage(Page.APPS_COLUMN, direction = 1)
                                    }
                                    ActionType.LAUNCH_APP -> {
                                        if (searchInput.text?.isNotEmpty() == true) searchInput.setText("")
                                        buildPage(Page.LAUNCH_APP, direction = 1)
                                    }
                                    ActionType.APP_SHORTCUT -> {
                                        if (searchInput.text?.isNotEmpty() == true) searchInput.setText("")
                                        buildPage(Page.APP_SHORTCUT, direction = 1)
                                    }
                                    ActionType.SPECIFIC_ACTIVITY -> {
                                        if (searchInput.text?.isNotEmpty() == true) searchInput.setText("")
                                        buildPage(Page.SPECIFIC_APP, direction = 1)
                                    }
                                    else -> {
                                        dismissAnimated {
                                            onSelected(GestureBinding(ActionType.NONE))
                                        }
                                    }
                                }
                            }
                            listContainer.addView(card)
                            activeRows.add(FilterableRow(card, "${entry.title.lowercase()} ${entry.searchBlob}"))
                        }

                        val apps = cachedApps
                        val shortcuts = cachedShortcuts
                        if (apps != null && shortcuts != null) {
                            appendMainAppsAndShortcuts(apps, shortcuts)
                        }
                    } else if (lastMainQuery.isNotEmpty()) {
                        applyFilter("", animateChanges = false)
                    }
                }

                Page.APPS_COLUMN -> {
                    eyebrowView.text = AppStrings.str("picker_apps_col_eyebrow")
                    headingView.text = AppStrings.actionLabel(ActionType.APPS_COLUMN).uppercase()
                    searchInput.hint = AppStrings.str("picker_search_apps")
                    footerBtn.visibility = View.VISIBLE
                    footerBtn.text = AppStrings.str("save_count", appsColSelection.size)
                    footerBtn.setOnClickListener {
                        dismissAnimated {
                            onSelected(
                                GestureBinding(
                                    ActionType.APPS_COLUMN,
                                    extraData = appsColSelection.joinToString(",")
                                )
                            )
                        }
                    }

                    fun refreshAppsColData() {
                        allListData = loadAppsSync().map { app ->
                            val isPicked = appsColSelection.contains(app.pkg)
                            ListRowData(
                                title = app.name,
                                subtitle = app.pkg,
                                selected = isPicked,
                                hasArrow = false,
                                searchKey = "${app.nameLower} ${app.pkgLower}",
                                iconKey = app.pkg,
                                resolveInfo = app.resolveInfo
                            ) {
                                if (appsColSelection.contains(app.pkg)) {
                                    appsColSelection.remove(app.pkg)
                                } else {
                                    appsColSelection.add(app.pkg)
                                }
                                footerBtn.text = AppStrings.str("save_count", appsColSelection.size)
                                refreshAppsColData()
                                val q = searchInput.text?.toString()?.trim()?.lowercase() ?: ""
                                filteredListData = if (q.isEmpty()) allListData else allListData.filter { it.searchKey.contains(q) }
                                listAdapter.notifyDataSetChanged()
                            }
                        }
                    }
                    refreshAppsColData()
                    filteredListData = allListData
                    listAdapter.notifyDataSetChanged()
                    if (direction < 0) {
                        recycledListView.setSelectionFromTop(specificAppPos, specificAppTop)
                    } else {
                        recycledListView.setSelection(0)
                    }
                }

                Page.LAUNCH_APP -> {
                    eyebrowView.text = AppStrings.str("picker_launch_eyebrow")
                    headingView.text = AppStrings.actionLabel(ActionType.LAUNCH_APP).uppercase()
                    searchInput.hint = AppStrings.str("picker_search_apps")
                    allListData = loadAppsSync().map { app ->
                        val selected = current.action == ActionType.LAUNCH_APP && current.appPackage == app.pkg
                        ListRowData(
                            title = app.name,
                            subtitle = app.pkg,
                            selected = selected,
                            hasArrow = false,
                            searchKey = "${app.nameLower} ${app.pkgLower}",
                            iconKey = app.pkg,
                            resolveInfo = app.resolveInfo
                        ) {
                            dismissAnimated {
                                onSelected(GestureBinding(ActionType.LAUNCH_APP, appPackage = app.pkg))
                            }
                        }
                    }
                    filteredListData = allListData
                    listAdapter.notifyDataSetChanged()
                    if (direction < 0) {
                        recycledListView.setSelectionFromTop(specificAppPos, specificAppTop)
                    } else {
                        recycledListView.setSelection(0)
                    }
                }

                Page.APP_SHORTCUT -> {
                    eyebrowView.text = "ЯРЛЫК ПРИЛОЖЕНИЯ"
                    headingView.text = "APP SHORTCUT"
                    searchInput.hint = "Поиск ярлыков..."
                    allListData = loadShortcutsSync().map { sc ->
                        val pkg = sc.pkg.substringBefore('/')
                        ListRowData(
                            title = sc.name,
                            subtitle = pkg,
                            selected = false,
                            hasArrow = false,
                            searchKey = "${sc.nameLower} ${sc.pkgLower}",
                            iconKey = sc.pkg,
                            resolveInfo = sc.resolveInfo
                        ) {
                            launchShortcutCreator(sc)
                        }
                    }
                    filteredListData = allListData
                    listAdapter.notifyDataSetChanged()
                    if (direction < 0) {
                        recycledListView.setSelectionFromTop(specificAppPos, specificAppTop)
                    } else {
                        recycledListView.setSelection(0)
                    }
                }

                Page.SPECIFIC_APP -> {
                    eyebrowView.text = "КОНКРЕТНАЯ ACTIVITY • ШАГ 1"
                    headingView.text = "ВЫБЕРИТЕ ПРИЛОЖЕНИЕ"
                    searchInput.hint = "Поиск приложений..."
                    allListData = loadAppsSync().map { app ->
                        ListRowData(
                            title = app.name,
                            subtitle = app.pkg,
                            selected = false,
                            hasArrow = true,
                            searchKey = "${app.nameLower} ${app.pkgLower}",
                            iconKey = app.pkg,
                            resolveInfo = app.resolveInfo
                        ) {
                            selectedActivityPkg = app.pkg
                            searchInput.setText("")
                            buildPage(Page.SPECIFIC_ACTIVITY, direction = 1)
                        }
                    }
                    filteredListData = allListData
                    listAdapter.notifyDataSetChanged()
                    if (direction < 0) {
                        recycledListView.setSelectionFromTop(specificAppPos, specificAppTop)
                    } else {
                        recycledListView.setSelection(0)
                    }
                }

                Page.SPECIFIC_ACTIVITY -> {
                    eyebrowView.text = selectedActivityPkg
                    headingView.text = "ВЫБЕРИТЕ ACTIVITY"
                    searchInput.hint = "Поиск Activity..."
                    allListData = getActivitiesFor(selectedActivityPkg).map { (cls, exported) ->
                        val shortName = cls.removePrefix(selectedActivityPkg)
                        val sub = if (exported) cls else "$cls • Root/Shizuku"
                        val full = "$selectedActivityPkg/$cls"
                        val selected = current.action == ActionType.SPECIFIC_ACTIVITY && current.extraData == full
                        ListRowData(
                            title = shortName,
                            subtitle = sub,
                            icon = null,
                            selected = selected,
                            hasArrow = false,
                            searchKey = cls.lowercase()
                        ) {
                            dismissAnimated {
                                onSelected(
                                    GestureBinding(
                                        ActionType.SPECIFIC_ACTIVITY,
                                        appPackage = selectedActivityPkg,
                                        extraData = full
                                    )
                                )
                            }
                        }
                    }
                    filteredListData = allListData
                    listAdapter.notifyDataSetChanged()
                    if (direction < 0) {
                        recycledListView.setSelectionFromTop(specificAppPos, specificAppTop)
                    } else {
                        recycledListView.setSelection(0)
                    }
                }

                Page.SHELL_INPUT -> {
                    mainBuilt = false
                    eyebrowView.text = gesture.label.uppercase()
                    headingView.text = "SHELL-КОМАНДА"
                    searchInput.visibility = View.GONE
                    listContainer.removeAllViews()
                    listScroll.scrollTo(0, 0)
                    val cmdInput = EditText(activity).apply {
                        setText(current.shellCommand)
                        hint = "Например: input keyevent 26"
                        setHintTextColor(Color.parseColor("#6E6E74"))
                        setTextColor(Color.parseColor(NothingTheme.TEXT_PRIMARY))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = NothingTheme.ndot
                        setPadding(dp(16), dp(14), dp(16), dp(14))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(18).toFloat()
                            setColor(Color.parseColor("#1C1C20"))
                            setStroke(dp(1), Color.parseColor("#2C2C32"))
                        }
                    }
                    listContainer.addView(cmdInput)
                    footerBtn.visibility = View.VISIBLE
                    footerBtn.text = "СОХРАНИТЬ КОМАНДУ"
                    footerBtn.setOnClickListener {
                        dismissAnimated {
                            onSelected(
                                GestureBinding(
                                    ActionType.SHELL_COMMAND,
                                    shellCommand = cmdInput.text.toString()
                                )
                            )
                        }
                    }
                }
            }

            animatePageTransition(if (useRecycledList) recycledListView else listContainer, direction)
        }

        backBtn.setOnClickListener {
            if (searchInput.text?.isNotEmpty() == true) {
                searchInput.setText("")
            }
            val prev = if (currentPage == Page.SPECIFIC_ACTIVITY) Page.SPECIFIC_APP else Page.MAIN
            buildPage(prev, direction = -1)
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (currentPage != Page.SHELL_INPUT) {
                    applyFilter(s?.toString() ?: "", animateChanges = true)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Interactive drag-to-expand (up to status bar) & drag-to-dismiss on the top handle/header zone
        var dragStartY = 0f
        var startTranslationY = 0f
        var startListH = collapsedListHeight
        var heightAnimator: ValueAnimator? = null
        var velocityTracker: VelocityTracker? = null

        fun getActiveListView(): View =
            if (currentPage != Page.MAIN && currentPage != Page.SHELL_INPUT) recycledListView else listScroll

        fun getMaxListHeight(): Int {
            val containerH = if (rootContainer.height > 0) rootContainer.height else activity.resources.displayMetrics.heightPixels
            val curH = getActiveListView().height.coerceAtLeast(collapsedListHeight)
            val chromeH = (sheet.height - curH).coerceAtLeast(dp(160))
            return (containerH - statusBarTop - chromeH - dp(8)).coerceAtLeast(collapsedListHeight)
        }

        fun setActiveListHeight(h: Int) {
            listScroll.layoutParams.height = h
            recycledListView.layoutParams.height = h
            getActiveListView().requestLayout()
        }

        fun animateListHeightTo(targetH: Int) {
            heightAnimator?.cancel()
            val curH = getActiveListView().layoutParams.height
            if (curH == targetH) return
            heightAnimator = ValueAnimator.ofInt(curH, targetH).apply {
                duration = 240L
                interpolator = PathInterpolator(0f, 0f, 0.2f, 1f)
                addUpdateListener { anim ->
                    setActiveListHeight(anim.animatedValue as Int)
                }
                start()
            }
        }

        dragZone.setOnTouchListener { _, ev ->
            if (isDismissing) return@setOnTouchListener true
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sheet.animate().cancel()
                    scrim.animate().cancel()
                    heightAnimator?.cancel()
                    dragStartY = ev.rawY
                    startTranslationY = sheet.translationY
                    startListH = getActiveListView().layoutParams.height
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(ev)
                    val delta = ev.rawY - dragStartY
                    val maxListH = getMaxListHeight()

                    // Virtual offset: positive = dragged down from collapsed, negative = stretched up
                    val startVirtual = if (startTranslationY > 0f) startTranslationY else -(startListH - collapsedListHeight).toFloat()
                    val virtual = startVirtual + delta

                    if (virtual <= 0f) {
                        sheet.translationY = 0f
                        scrim.alpha = 1f
                        val targetListH = (collapsedListHeight + (-virtual).toInt()).coerceIn(collapsedListHeight, maxListH)
                        if (getActiveListView().layoutParams.height != targetListH) {
                            setActiveListHeight(targetListH)
                        }
                    } else {
                        if (getActiveListView().layoutParams.height != collapsedListHeight) {
                            setActiveListHeight(collapsedListHeight)
                        }
                        sheet.translationY = virtual
                        val h = sheet.height.coerceAtLeast(1).toFloat()
                        scrim.alpha = (1f - (virtual / h)).coerceIn(0f, 1f)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    velocityTracker?.addMovement(ev)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null

                    val maxListH = getMaxListHeight()
                    val curListH = getActiveListView().layoutParams.height
                    val h = sheet.height.coerceAtLeast(dp(400)).toFloat()

                    if (sheet.translationY > h * 0.25f || (sheet.translationY > dp(16) && vy > 1100f)) {
                        dismissAnimated()
                    } else if (curListH > collapsedListHeight + (maxListH - collapsedListHeight) * 0.35f ||
                        (sheet.translationY == 0f && vy < -900f && maxListH > collapsedListHeight)
                    ) {
                        scrim.animate().alpha(1f).setDuration(180L).start()
                        sheet.animate().translationY(0f).setDuration(180L).start()
                        animateListHeightTo(maxListH)
                    } else {
                        scrim.animate()
                            .alpha(1f)
                            .setDuration(200L)
                            .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                            .start()
                        sheet.animate()
                            .translationY(0f)
                            .withLayer()
                            .setDuration(220L)
                            .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                            .start()
                        animateListHeightTo(collapsedListHeight)
                    }
                    true
                }
                else -> false
            }
        }

        buildPage(Page.MAIN, direction = 0)

        sheet.visibility = View.INVISIBLE
        dialog.setContentView(rootContainer)
        NothingTheme.applySheetDialogWindow(dialog.window)
        dialog.show()
        sheet.post {
            val h = if (sheet.height > 0) sheet.height.toFloat() else dp(520).toFloat()
            sheet.translationY = h
            sheet.visibility = View.VISIBLE
            scrim.animate()
                .alpha(1f)
                .setDuration(250L)
                .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                .start()
            sheet.animate()
                .translationY(0f)
                .withLayer()
                .setDuration(250L)
                .setInterpolator(PathInterpolator(0f, 0f, 0.2f, 1f))
                .start()
        }

        // Preload apps & shortcuts in background so first keystroke is instant (0ms)
        com.nothing.essentialremapper.model.AppExecutors.io.execute {
            val apps = loadAppsSync()
            val shortcuts = loadShortcutsSync()
            activity.runOnUiThread {
                if (dialog.isShowing && !isDismissing) {
                    appendMainAppsAndShortcuts(apps, shortcuts)
                }
            }
        }
    }

    private fun rowCard(
        activity: Activity,
        title: String,
        subtitle: String?,
        selected: Boolean,
        hasArrow: Boolean = false,
        iconRes: Int = 0,
        onClick: () -> Unit
    ): LinearLayout {
        val dp = { v: Int -> NothingTheme.dp(activity, v) }
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = NothingTheme.rippleBg(
                activity,
                if (selected) NothingTheme.selectedCardInt else NothingTheme.surfaceInt,
                18
            )
            clipToOutline = true
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val tintColor = if (selected) NothingTheme.accentInt else NothingTheme.textSecondaryInt
        if (iconRes != 0) {
            card.addView(ImageView(activity).apply {
                val size = dp(20)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
                setImageResource(iconRes)
                setColorFilter(tintColor)
            })
        } else {
            card.addView(View(activity).apply {
                val size = dp(8)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = dp(14) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (selected) NothingTheme.accentInt else NothingTheme.borderInt)
                }
            })
        }

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(activity).apply {
            text = title
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = NothingTheme.ntypeRegular
        })
        if (!subtitle.isNullOrBlank()) {
            col.addView(TextView(activity).apply {
                text = subtitle
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = NothingTheme.ntypeRegular
                setPadding(0, dp(2), 0, 0)
            })
        }
        card.addView(col)

        if (hasArrow) {
            card.addView(TextView(activity).apply {
                text = "›"
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = NothingTheme.ntypeRegular
                setPadding(dp(8), 0, 0, 0)
            })
        }
        return card
    }

    private fun appRowCard(
        activity: Activity,
        title: String,
        subtitle: String,
        icon: Drawable?,
        selected: Boolean,
        hasArrow: Boolean = false,
        iconKey: String? = null,
        resolveInfo: android.content.pm.ResolveInfo? = null,
        onClick: () -> Unit
    ): LinearLayout {
        val dp = { v: Int -> NothingTheme.dp(activity, v) }
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(16), dp(12))
            background = NothingTheme.rippleBg(
                activity,
                if (selected) NothingTheme.selectedCardInt else NothingTheme.surfaceInt,
                18
            )
            clipToOutline = true
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        if (resolveInfo != null) {
            val iv = ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(12) }
            }
            bindAppIcon(activity.packageManager, iconKey, resolveInfo, iv)
            card.addView(iv)
        } else if (icon != null) {
            card.addView(ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(12) }
                setImageDrawable(icon)
            })
        }

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(activity).apply {
            text = title
            setTextColor(NothingTheme.textPrimaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = NothingTheme.ntypeRegular
        })
        col.addView(TextView(activity).apply {
            text = subtitle
            setTextColor(NothingTheme.textSecondaryInt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = NothingTheme.ntypeRegular
            setPadding(0, dp(2), 0, 0)
        })
        card.addView(col)

        if (hasArrow) {
            card.addView(TextView(activity).apply {
                text = "›"
                setTextColor(NothingTheme.textSecondaryInt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = NothingTheme.ntypeRegular
                setPadding(dp(8), 0, 0, 0)
            })
        } else if (selected) {
            card.addView(View(activity).apply {
                val size = dp(10)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = dp(8) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(NothingTheme.accentInt)
                }
            })
        }
        return card
    }
}
