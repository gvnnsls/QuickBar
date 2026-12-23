package dev.quickbar.search

import android.app.Activity
import android.app.Instrumentation
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.FrameLayout

/** Runs on the device without placing or moving anything on the home screen. */
class WidgetCheck : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        start()
    }

    private fun verifyPacks() {
        android.database.sqlite.SQLiteDatabase.create(null).use { db ->
            db.execSQL(WordImporter.SCHEMA)
            val tsv="café\tbebida\ncasa\tmoradia\n"
            check(WordImporter.replace(db,"pt",tsv.byteInputStream())==2)
            val malformed=runCatching { WordImporter.replace(db,"pt","invalid".byteInputStream()) }
            check(malformed.isFailure)
            db.rawQuery("SELECT definition FROM words WHERE lang='pt' AND key='cafe'",null).use {
                check(it.moveToFirst() && it.getString(0)=="bebida")
            }
            val zipped=java.io.ByteArrayOutputStream()
            java.util.zip.GZIPOutputStream(zipped).bufferedWriter().use {
                it.write("""{"word":"rio","lang_code":"pt","senses":[{"glosses":["curso de água"]}]}""")
            }
            check(WordImporter.replace(db,"pt",zipped.toByteArray().inputStream())==1)
            db.rawQuery("SELECT definition FROM words",null).use {
                check(it.count==1 && it.moveToFirst() && it.getString(0)=="curso de água")
            }
        }
    }

    private fun verifyMigration() {
        // Isolate fixtures from real preview settings, including repeated test runs.
        val isolated=object:android.content.ContextWrapper(targetContext) {
            override fun getSharedPreferences(name:String,mode:Int)=
                super.getSharedPreferences("fixture_"+name,mode)
            override fun getFilesDir()=java.io.File(cacheDir,"migration").apply { mkdirs() }
        }
        val prefs=isolated.getSharedPreferences("quickbar",0)
        val counts=isolated.getSharedPreferences("launch_counts",0)
        fun seed(file:String)=context.assets.open("legacy/"+file).use {
            java.io.File(isolated.filesDir,file).writeBytes(it.readBytes())
        }
        val data=LocalData(isolated)
        val pkg="org.example.calculator"
        val history=java.io.File(isolated.filesDir,"history.cfg")
        try {
            counts.edit().clear().commit()
            prefs.edit().clear().putString("options","""{"history":true}""").commit()
            seed("launches.cfg")
            history.writeText("entries=[invalid")
            data.importLegacy()
            check(data.rank(pkg)==11 && data.history().isEmpty())
            data.launched(pkg)
            seed("history.cfg")
            data.importLegacy()
            check(data.rank(pkg)==12 && data.history()==listOf("2+3 = 5","""10 "quoted" \ = 10"""))
            data.clear()
            seed("history.cfg")
            data.importLegacy()
            check(data.history().isEmpty())
            repeat(25) { data.remember("entry $it") }
            check(data.history().size==20 && data.history().first()=="entry 24")
            data.removeEntry("entry 24")
            check(data.history().first()=="entry 23")
            prefs.edit().clear().commit()
            data.importLegacy()
            check(data.history().isEmpty())
        } finally {
            prefs.edit().clear().commit()
            counts.edit().clear().commit()
            history.delete()
            java.io.File(isolated.filesDir,"launches.cfg").delete()
        }
    }

    // Use only the isolated preview. Exercise the same editor and result views
    // as real typing, without touching device settings or the system clipboard.
    private fun verifyPanel(activity:Activity) {
        lateinit var editor:android.widget.EditText
        lateinit var column:android.widget.LinearLayout
        runOnMainSync {
            val root=activity.findViewById<android.view.ViewGroup>(android.R.id.content)
            val panel=root.getChildAt(0) as SearchPanel
            column=panel.getChildAt(0) as android.widget.LinearLayout
            val bar=column.getChildAt(0) as android.view.ViewGroup
            val field=bar.getChildAt(0) as android.view.ViewGroup
            editor=field.getChildAt(0) as android.widget.EditText
        }
        fun expect(query:String,expected:String) {
            runOnMainSync { editor.setText(query) }
            repeat(50) {
                Thread.sleep(50)
                var matched=false
                runOnMainSync {
                    val first=column.getChildAt(2) as android.widget.TextView
                    matched=first.visibility==android.view.View.VISIBLE && expected in first.text
                }
                if(matched) return
            }
            error("Missing result for $query")
        }
        expect("49 min + 13 min","1 h 2 min")
        expect("1,5 kg em gramas","1.500 g")
        expect("2026-12-19 10 pm utc to brt","19:00")
        expect("def en computer","machine")
        runOnMainSync {
            editor.setText("15 brt to pst")
            editor.setText("2+3")
        }
        Thread.sleep(400)
        runOnMainSync {
            check((column.getChildAt(2) as android.widget.TextView).text.toString()=="=  5")
            editor.text.clear()
        }
        if(LocalData(activity).options().optInt("resetSeconds",20)==20) {
            runOnMainSync { editor.setText("12+34") }
            Thread.sleep(19000)
            runOnMainSync { check(editor.text.toString()=="12+34") { "Reset too early" } }
            Thread.sleep(1800)
            runOnMainSync { check(editor.length()==0) { "20-second reset did not clear" } }
        }
    }

    override fun onStart() {
        val outcome = runCatching {
            verifyMigration()
            verifyPacks()
            check(targetContext.assets.list("dictionaries")!!.filter { it.endsWith(".qbd") }==listOf("en.qbd"))
            targetContext.assets.openFd("dictionaries/en.qbd").use { asset ->
                asset.createInputStream().use { check(WordPack.lookup(it,"en","computer")!=null) }
            }
            val context = targetContext
            val provider = ComponentName(context, SearchWidget::class.java)
            check(AppWidgetManager.getInstance(context).installedProviders.any { it.provider == provider })
            val monitor = addMonitor(SearchActivity::class.java.name, null, false)
            runOnMainSync {
                val colors = mapOf("Default" to 0x69e9c7, "Grayscale" to 0xf5f5f5,
                    "Black and Red" to 0xff6565, "Black and Green" to 0x55f58a,
                    "Black and Orange" to 0xffa348)
                for ((scheme, color) in colors) for (width in listOf(132, 280, 480)) {
                    val widget = SearchWidget().themedViews(context,scheme).apply(context,FrameLayout(context))
                    val scale = context.resources.displayMetrics.density
                    widget.measure(android.view.View.MeasureSpec.makeMeasureSpec((width * scale).toInt(), android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec((48 * scale).toInt(), android.view.View.MeasureSpec.EXACTLY))
                    widget.layout(0,0,widget.measuredWidth,widget.measuredHeight)
                    val outline = widget.findViewById<android.widget.ImageView>(R.id.outline)
                    check(kotlin.math.abs(outline.height - 36*scale) <= 1)
                    check(widget.height > outline.height)
                    val bitmap = android.graphics.Bitmap.createBitmap(widget.width,widget.height,android.graphics.Bitmap.Config.ARGB_8888)
                    widget.draw(android.graphics.Canvas(bitmap))
                    val x = widget.width / 2
                    check(android.graphics.Color.alpha(bitmap.getPixel(x,0)) == 0)
                    val border = bitmap.getPixel(x,outline.top+1)
                    for (shift in listOf(0,8,16)) {
                        val diff = ((border shr shift) and 255) - ((color shr shift) and 255)
                        check(kotlin.math.abs(diff) <= 5) { "$scheme border mismatch" }
                    }
                    check(android.graphics.Color.alpha(bitmap.getPixel(widget.width-(10*scale).toInt(),widget.height/2)) in 24..28)
                    bitmap.recycle()
                }
                val widget = SearchWidget().views(context).apply(context, FrameLayout(context))
                check(widget.performClick())
            }
            val activity=checkNotNull(waitForMonitorWithTimeout(monitor,8000)) { "SearchActivity did not open" }
            verifyPanel(activity)
        }
        finish(if (outcome.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("widget", outcome.exceptionOrNull()?.toString() ?: "passed") })
    }
}
