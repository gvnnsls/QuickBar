package dev.quickbar.search

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.graphics.Rect
import android.os.Build
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.RemoteViews
import kotlin.math.roundToInt
import android.app.Activity

class SearchActivity : Activity() {
    private lateinit var search: SearchPanel

    fun packsChanged() = search.refreshDefinitions()
    private var pendingLanguage:String?=null

    @Suppress("DEPRECATION")
    fun pickDictionary(language:String) {
        pendingLanguage=language
        val intent=Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true)
        try { startActivityForResult(intent,71) }
        catch (_:android.content.ActivityNotFoundException) {
            pendingLanguage=null
            android.widget.Toast.makeText(this,"File picker unavailable",android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Framework activity result callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode!=71) return
        val language=pendingLanguage ?: return
        pendingLanguage=null
        if(resultCode==RESULT_OK) data?.data?.let { search.dictionaries.importFile(language,it) }
    }

    private var resize: ValueAnimator? = null
    private var floating: Boolean? = null
    private val visible = Rect()
    private val frame = Rect()
    private var contentHeight = 398
    private var fieldOffset = 42

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val decor = window.decorView
        decor.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 24f * view.width / 390f)
            }
        }
        decor.viewTreeObserver.addOnGlobalLayoutListener {
            decor.getWindowVisibleDisplayFrame(frame)
            if (!frame.isEmpty && frame != visible) {
                visible.set(frame)
                positionWindow()
            }
        }
        val options = getSharedPreferences("quickbar",0).getString("options","{}")
        fitWindow(org.json.JSONObject(options ?: "{}").optBoolean("floating"), contentHeight, fieldOffset)
        search = SearchPanel(this)
        setContentView(search)
    }

    override fun onResume() {
        super.onResume()
        search.activate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::search.isInitialized) search.focusInput()

    }

    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        super.onConfigurationChanged(config)
        positionWindow()
    }

    fun fitWindow(enabled: Boolean, height: Int, offset: Int) {
        // Layout changes can trigger another measurement. Don't restart a transition
        // unless the actual content target changed.
        if (floating == enabled && height == contentHeight && offset == fieldOffset) return
        val animate = enabled && floating == true && window.decorView.isLaidOut
        if (floating != enabled) {
            if (Build.VERSION.SDK_INT >= 30 && (floating != null || !enabled)) {
                setTranslucent(enabled)
            }
            floating = enabled
            window.decorView.clipToOutline = enabled
            setFinishOnTouchOutside(enabled)
            @Suppress("DEPRECATION")
            getSystemService(ActivityManager::class.java).appTasks
                .firstOrNull { it.taskInfo.id == taskId }?.setExcludeFromRecents(enabled)
        }
        contentHeight = height
        fieldOffset = offset
        positionWindow(animate)
    }

    override fun onDestroy() {
        resize?.cancel()
        if (::search.isInitialized) search.close()
        super.onDestroy()
    }

    private fun positionWindow(animate: Boolean = false) {
        resize?.cancel()
        resize = null
        val params = window.attributes
        val gravity: Int
        val width: Int
        val height: Int
        val y: Int
        if (floating == true) {
            val metrics = resources.displayMetrics
            val screenHeight = if (Build.VERSION.SDK_INT >= 30) {
                windowManager.currentWindowMetrics.bounds.height()
            } else metrics.heightPixels
            val available = if (visible.isEmpty) screenHeight else visible.height()
            val gap = (metrics.density * 6).roundToInt()
            val panel = fitPanel(metrics.widthPixels, screenHeight / 2 - visible.top,
                available, gap, contentHeight, fieldOffset)
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            width = panel.width
            height = panel.height
            y = panel.y
        } else {
            gravity = Gravity.CENTER
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            y = 0
        }
        if (params.width == width && params.height == height && params.gravity == gravity && params.y == y) return
        fun applyBounds(w: Int, h: Int, top: Int) {
            val current = window.attributes
            current.gravity = gravity
            current.width = w
            current.height = h
            current.y = top
            window.attributes = current
        }
        if (!animate || params.width <= 0 || params.height <= 0) {
            applyBounds(width, height, y)
            return
        }
        // Retarget from the last displayed frame if another keystroke arrives.
        val startWidth = params.width
        val startHeight = params.height
        val startY = params.y
        resize = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 170L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedFraction
                fun blend(a: Int, b: Int) = (a + (b - a) * t).roundToInt()
                applyBounds(blend(startWidth, width), blend(startHeight, height), blend(startY, y))
            }
            start()
        }
    }
}

internal fun Context.searchIntent() = Intent(this, SearchActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

internal fun Context.searchAction(): PendingIntent =
    PendingIntent.getActivity(this, 0, searchIntent(), PendingIntent.FLAG_IMMUTABLE)

class SearchTile : TileService() {
    override fun onClick() {
        if (isLocked) unlockAndRun { openSearch() } else openSearch()
    }

    // The PendingIntent overload requires API 34. Older phones need the Intent overload.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openSearch() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(searchAction())
        else startActivityAndCollapse(searchIntent())
    }
}

class SearchWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
    }

    fun views(context: Context): RemoteViews {
        val options = context.getSharedPreferences("quickbar",0).getString("options","{}")
        return themedViews(context, org.json.JSONObject(options ?: "{}").optString("scheme"))
    }

    fun themedViews(context: Context, scheme: String): RemoteViews {
        val outline = when (scheme) {
            "Grayscale" -> R.drawable.widget_gray
            "Black and Red" -> R.drawable.widget_red
            "Black and Green" -> R.drawable.widget_green
            "Black and Orange" -> R.drawable.widget_orange
            else -> R.drawable.widget_bg
        }
        val views = RemoteViews(context.packageName, R.layout.widget)
        views.setImageViewResource(R.id.outline, outline)
        views.setOnClickPendingIntent(R.id.search, context.searchAction())
        return views
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val provider = android.content.ComponentName(context, SearchWidget::class.java)
            val ids = manager.getAppWidgetIds(provider)
            if (ids.isNotEmpty()) SearchWidget().onUpdate(context, manager, ids)
        }
    }
}
