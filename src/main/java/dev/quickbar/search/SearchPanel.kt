package dev.quickbar.search

import android.content.*
import android.content.ClipboardManager
import android.graphics.*
import android.graphics.drawable.*
import android.text.*
import android.text.style.*
import android.util.LruCache
import android.util.TypedValue
import android.view.*
import android.view.inputmethod.*
import android.widget.*
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

internal class SearchPanel(context:Context):FrameLayout(context) {
    private val host=context as SearchActivity
    private val chat=ChatUi(host)
    val dictionaries=Dictionaries(host)
    private var wordTask:java.util.concurrent.Future<*>?=null
    private val data=LocalData(host)
    private var options=data.options()
    private val pt=Locale.getDefault().language=="pt"
    private fun t(en:String,br:String)=if(pt) br else en
    private val worker=Executors.newSingleThreadExecutor()
    private val timeWorker=Executors.newSingleThreadExecutor()
    private var pendingTime:java.util.concurrent.Future<*>?=null
    private var generation=0L
    private val index=AppIndex()
    private val catalog=Catalog()
    private var snapshot:AppIndex.Snapshot?=null
    private val icons=LruCache<String,Drawable.ConstantState>(40)
    private val loading=mutableSetOf<String>()
    private val rates=Rates(host){render()}
    private val engine=SearchEngine(rates)
    private val column=LinearLayout(host).apply { orientation=LinearLayout.VERTICAL }
    private val bar=LinearLayout(host)
    private val input=EditText(host)
    private val clear=TextView(host)
    private val settings=TextView(host)
    private val note=TextView(host)
    private val rows=List(5){ TextView(host) }
    private var count=0
    private var action:(()->Unit)?=null
    private var floating=false
    private var accent=0
    private var fg=0
    private var base=0
    private var line=0
    private var font=17
    private var icon=32
    private var rowHeight=54
    private var scale=1f
    private var closed=false
    private var editedAt=0L
    private val reset=Runnable { scheduleReset() }
    private fun scheduleReset() {
        removeCallbacks(reset)
        if(closed || input.length()==0) return
        val wait=IdleReset.remaining(options.optInt("resetSeconds",20),
            android.os.SystemClock.elapsedRealtime()-editedAt) ?: return
        if(wait==0L) input.text.clear() else postDelayed(reset,wait)
    }
    override fun dispatchTouchEvent(event:MotionEvent):Boolean {
        if(event.actionMasked==MotionEvent.ACTION_DOWN) {
            editedAt=android.os.SystemClock.elapsedRealtime()
            scheduleReset()
        }
        return super.dispatchTouchEvent(event)
    }
    private var indexFailed=false
    private fun px(n:Int)=(scale*n).roundToInt()
    private fun TextView.size(n:Int)=setTextSize(TypedValue.COMPLEX_UNIT_PX,px(n)*resources.configuration.fontScale)
    private fun params(w:Int=-1,h:Int=-2,top:Int=0)=LinearLayout.LayoutParams(w,h).apply { topMargin=px(top) }
    private fun box(color:Int,edge:Int,radius:Int=14,stroke:Int=1)=GradientDrawable().apply {
        setColor(color)
        cornerRadius=px(radius).toFloat()
        setStroke(px(stroke),edge)
    }
    private fun buttonBackground()=RippleDrawable(android.content.res.ColorStateList.valueOf((accent and 0xffffff) or 0x33000000),
        box(base,line),null)

    init {
        data.importLegacy()
        addView(column,LayoutParams(-1,-2))
        column.addView(bar)
        val field=LinearLayout(host).apply { gravity=Gravity.CENTER_VERTICAL }
        bar.addView(field,LinearLayout.LayoutParams(0,-1,1f))
        field.addView(input,LinearLayout.LayoutParams(0,-1,1f))
        field.addView(clear)
        bar.addView(settings)
        column.addView(note)
        rows.forEach { column.addView(it) }
        clear.text="×"
        clear.contentDescription=t("Clear","Limpar")
        clear.setOnClickListener { restore("") }
        settings.text="⋯"
        settings.contentDescription=t("QuickBar settings","Ajustes do QuickBar")
        settings.setOnClickListener {
            host.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(input.windowToken,0)
            Preferences(host,::option).show(snapshot?.labels.orEmpty(),CODES)
        }
        input.apply {
            hint=t("Search or calculate","Buscar ou calcular")
            isSingleLine=true
            background=null
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions=EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            filters=arrayOf(InputFilter.LengthFilter(128))
            setOnEditorActionListener { _,id,event ->
                if(id==EditorInfo.IME_ACTION_DONE || event?.keyCode==KeyEvent.KEYCODE_ENTER) {
                    if(event==null || event.action==KeyEvent.ACTION_UP) action?.invoke()
                    true
                } else false
            }
            addTextChangedListener(object:TextWatcher {
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {}
                override fun afterTextChanged(s:Editable?) {
                    editedAt=android.os.SystemClock.elapsedRealtime()
                    scheduleReset()
                    render()
                }
            })
        }
        style()
        render()
    }

    private fun style() {
        floating=options.optBoolean("floating")
        scale=resources.displayMetrics.widthPixels*(if(floating) .92f else 1f)/390f
        val scheme=options.optString("scheme","Default")
        val normal=scheme=="Default"
        val gray=scheme=="Grayscale"
        val bg=Color.parseColor(if(normal) "#0c111a" else if(gray) "#111111" else "#000000")
        base=Color.parseColor(if(normal) "#161f2e" else if(gray) "#242424" else "#101010")
        line=Color.parseColor(if(normal) "#202c40" else "#393939")
        fg=if(normal) Color.rgb(241,245,249) else Color.WHITE
        accent=Color.parseColor(when(scheme) {
            "Black and Red"->"#ff6565"; "Black and Green"->"#55f58a"; "Black and Orange"->"#ffa348"
            "Grayscale"->"#f5f5f5"; else->"#69e9c7"
        })
        val sizes=when(options.optString("size")) {
            "Compact"->listOf(15,24,48); "Large"->listOf(21,42,66); else->listOf(17,32,54)
        }
        font=sizes[0]; icon=sizes[1]; rowHeight=sizes[2]
        val outline=Color.rgb((Color.red(accent)*.62).toInt(),(Color.green(accent)*.62).toInt(),(Color.blue(accent)*.62).toInt())
        background=if(floating) box(bg,outline,24,2) else ColorDrawable(bg)
        val side=px(if(floating) 12 else 20)
        column.setPadding(side,px(12),side,px(12))
        bar.layoutParams=params(-1,px(60))
        val field=bar.getChildAt(0)
        val shade=Color.rgb((Color.red(base)*9+Color.red(accent))/10,
            (Color.green(base)*9+Color.green(accent))/10,(Color.blue(base)*9+Color.blue(accent))/10)
        field.background=box(shade,accent)
        input.setPadding(px(16),0,px(6),0)
        input.setTextColor(fg)
        input.setHintTextColor(Color.rgb(185,193,204))
        input.highlightColor=(accent and 0xffffff) or 0x55000000
        input.size(19)
        for(view in listOf(clear,settings)) {
            view.setTextColor(fg)
            view.gravity=Gravity.CENTER
            view.size(if(view===clear) 24 else 20)
        }
        clear.layoutParams=params(px(48),-1)
        settings.layoutParams=params(px(54),-1).apply { leftMargin=px(8) }
        settings.background=buttonBackground()
        note.setTextColor(accent)
        note.size(14)
        note.layoutParams=params(top=10)
        rows.forEach {
            it.background=buttonBackground()
            it.gravity=Gravity.CENTER_VERTICAL
            it.setPadding(px(16),px(5),px(16),px(5))
            it.minimumHeight=px(rowHeight)
            it.compoundDrawablePadding=px(12)
            it.isFocusable=true
        }
    }

    fun activate() {
        scheduleReset()
        focusInput()
        worker.execute {
            val next=runCatching { index.scan(host.applicationContext) }.getOrNull()
            host.runOnUiThread {
                if(!closed && (next==null || snapshot!==next)) {
                    indexFailed=next==null
                    snapshot=next
                    icons.evictAll()
                    rebuild()
                    render()
                }
            }
        }
    }

    fun focusInput() {
        input.requestFocus()
        input.post {
            if(!closed && host.hasWindowFocus()) host.getSystemService(InputMethodManager::class.java)
                .showSoftInput(input,InputMethodManager.SHOW_IMPLICIT)
        }
    }
    private fun rebuild() {
        val aliases=options.optJSONObject("aliases")
        val tags=options.optJSONObject("tags")
        catalog.replace(snapshot?.labels.orEmpty(),{aliases?.optString(it).orEmpty()},data::rank,
            {tags?.optString(it).orEmpty()})
    }
    private fun restore(text:String) {
        input.setText(text)
        input.setSelection(input.length())
        focusInput()
    }
    private fun option(event:String) {
        if(event.startsWith("restore:")) { restore(event.removePrefix("restore:")); return }
        when(event) {
            "history","favorites" -> { restore(event); return }
            "dictionaries" -> { dictionaries.settings { restore("def $it ") }; return }
            "chat" -> { chat.settings(); return }
            "reset" -> data.reset()
            "clear" -> data.clear()
            "preferences" -> { options=data.options(); style(); scheduleReset() }
        }
        rebuild()
        render()
    }

    private fun message(raw:String) {
        note.text=if(!pt) raw else when(raw) {
            "Cannot divide by zero"->"Não é possível dividir por zero"
            "Number out of range"->"Número fora do intervalo"
            "Rate unavailable"->"Cotação indisponível"
            "Time skipped by DST"->"Hora inexistente no horário de verão"
            else->raw.replace("Stale · ","Desatualizada · ").replace("· daily","· diária").replace("· bid","· compra")
        }
        note.visibility=if(raw.isEmpty()) GONE else VISIBLE
    }
    private fun row(text:CharSequence,primary:Boolean=true,answer:Boolean=false,click:()->Unit):TextView {
        val view=rows[count]
        view.layoutParams=params(top=if(count==0) 12 else 8)
        count++
        view.visibility=VISIBLE
        view.tag=null
        view.setCompoundDrawables(null,null,null,null)
        view.text=text
        view.setTextColor(if(answer) accent else fg)
        view.size(if(answer && text.length<18) font+9 else font)
        view.maxLines=if(answer || text is Spanned) 5 else 1
        view.ellipsize=TextUtils.TruncateAt.END
        view.tooltipText=text
        view.setOnClickListener { click() }
        if(primary && action==null) action=click
        return view
    }

    private fun zoneLine(raw:String):CharSequence {
        val s=SpannableStringBuilder(raw.replace(" · ","\n"))
        val first=s.indexOf(' ')+1
        val end=s.toString().substringBefore('\n').lastIndexOf(' ')
        if(end>first) {
            s.setSpan(StyleSpan(Typeface.BOLD),first,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(accent),first,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(RelativeSizeSpan(1.13f),first,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return s
    }

    fun refreshDefinitions()=render()

    private fun definitions(query:Pair<String,List<String>>,version:Long) {
        val (word,languages)=query
        val lang=languages.singleOrNull()
        if(lang!=null && !dictionaries.available(lang)) {
            val name=Locale.forLanguageTag(lang).displayLanguage
            row(t("Import dictionary","Importar dicionário")+" · "+name) { dictionaries.importDialog(lang) }
            return
        }
        message("…")
        wordTask=dictionaries.lookup(word,languages) { found ->
            if(closed || version!=generation) return@lookup
            message(if(found.isEmpty()) t("No matches","Sem resultados") else "")
            for(entry in found) {
                val label=entry.language.uppercase()+" · "+entry.word
                val preview=SpannableStringBuilder(label).append("\n").append(entry.definition.take(180))
                preview.setSpan(ForegroundColorSpan(accent),0,label.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                row(preview){ dictionaries.details(entry) }.maxLines=if(found.size<=2) 3 else 2
            }
            resizePanel()
        }
    }

    private fun appRow(item:Catalog.Item,matches:List<Catalog.Item>,stars:org.json.JSONObject?,primary:Boolean) {
        val pkg=item.id.substringBefore('/')
        val name=(if(stars?.has(item.id)==true) "★  " else "") + item.label +
            (if(matches.any{it!==item && it.key==item.key}) "  ·  $pkg" else "")
        val view=row(name,primary=primary) {
            val component=snapshot?.entries?.get(item.id)
            if(component!=null && open(Intent.makeMainActivity(component).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))) {
                data.launched(pkg)
                rebuild()
                input.text.clear()
            }
        }
        view.tag=item.id
        bindIcon(view,item.id)
    }

    private fun render(timeResult:String?=null) {
        if(closed) return
        val version=++generation
        wordTask?.cancel(false)
        wordTask=null
        pendingTime?.cancel(false)
        pendingTime=null
        action=null
        count=0
        val raw=input.text.toString().trim()
        val q=raw.lowercase()
        clear.visibility=if(input.length()==0) GONE else VISIBLE
        message("")
        val history=options.optBoolean("history") && q in listOf("history","histórico","historico")
        val favorites=q in listOf("favorites","favoritos","★")
        val dictionary=if(' ' in q) WordPack.request(q,dictionaries.active()) else null
        if(q.startsWith("ai ")) {
            val prompt=raw.substringAfter(' ').trim()
            row(t("Send to ChatGPT","Enviar ao ChatGPT")) { chat.submit(prompt) }
        } else if(dictionary!=null) {
            definitions(dictionary,version)
        } else if(history) {
            data.history().take(5).forEach { entry->row(entry){restore(entry.substringBefore(" = "))} }
        } else {
            val stars=options.optJSONObject("favorites")
            val matches=if(favorites) catalog.find(q){stars?.has(it)==true} else catalog.find(q)
            val (tagged,ordinary)=catalog.taggedFirst(q,matches)
            for(item in tagged) appRow(item,matches,stars,true)
            if(count<5) engine.command(raw,options)?.let { (label,intent)->row(label){ open(intent) } }
            val answer=engine.resolve(q,options,timeResult)
            if(answer==null && timeResult==null && TimeQueries.isConversion(q)) {
                val zone=options.optString("zone")
                val dayFirst=options.optString("dateFormat")=="DD-MM-YY"
                val twelve=options.optString("timeFormat")=="12 h am/pm"
                pendingTime=timeWorker.submit {
                    val result=TimeQueries.evaluate(q,zone,dayFirst=dayFirst,twelveHour=twelve)
                    host.runOnUiThread { if(!closed && generation==version) render(result) }
                }
            }
            if(answer!=null) {
                message(answer.note)
                if(answer.value.isNotEmpty()) for(line in answer.value.lines()) {
                    if(count==5) break
                    row(if(answer.zone) zoneLine(line) else "=  $line",answer=!answer.zone) {
                        host.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("QuickBar",line))
                        if(options.optBoolean("history")) data.remember("$raw = $line")
                        answer.number?.let {engine.calculator.previous=it}
                        if(android.os.Build.VERSION.SDK_INT<33) Toast.makeText(host,t("Copied","Copiado"),Toast.LENGTH_SHORT).show()
                    }
                }
            }
            for(item in ordinary) {
                if(count==5) break
                appRow(item,matches,stars,q.isNotEmpty() && answer==null && pendingTime==null)
            }
        }
        if(pendingTime==null && count==0 && note.visibility==GONE && snapshot!=null && q.isNotEmpty()) {
            if(q.length>=3 && q.all { it.isLetter() || it=='-' }) definitions(q to dictionaries.active(),version)
            else message(t("No matches","Sem resultados"))
        }
        if(count==0 && indexFailed) message(t("App search unavailable","Busca indisponível"))
        for(i in count until rows.size) {
            rows[i].visibility=GONE
            rows[i].tag=null
        }
        resizePanel()
    }

    private fun open(intent:Intent):Boolean = try {
        host.startActivity(intent)
        true
    } catch(e:RuntimeException) {
        if(e !is ActivityNotFoundException && e !is SecurityException) throw e
        message(t("App no longer available","App indisponível"))
        resizePanel()
        false
    }

    private fun bindIcon(view:TextView,id:String) {
        val cached=icons.get(id)
        val image=cached?.newDrawable(resources) ?: ColorDrawable(Color.TRANSPARENT)
        image.setBounds(0,0,px(icon),px(icon))
        view.setCompoundDrawables(image,null,null,null)
        if(cached!=null || !loading.add(id)) return
        val component=snapshot?.entries?.get(id) ?: return
        worker.execute {
            val state=runCatching { host.packageManager.getActivityIcon(component).constantState }.getOrNull()
            host.runOnUiThread {
                loading.remove(id)
                if(!closed && state!=null) {
                    icons.put(id,state)
                    rows.firstOrNull{it.tag==id}?.let {bindIcon(it,id)}
                }
            }
        }
    }

    private fun resizePanel() {
        // Measure with unconstrained height so wrapped answers survive a short window.
        val width=px(390)
        column.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
        val minimum=60+24+12+2*rowHeight+8
        val height=maxOf(minimum,kotlin.math.ceil(column.measuredHeight/scale).toInt())
        host.fitWindow(floating,height,42)
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
        // Measure once at the design width, then fit the entire column into
        // the actual window. Avoid feedback while the IME or panel animates.
        column.measure(MeasureSpec.makeMeasureSpec(px(390),MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
    }

    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
        super.onLayout(changed,l,t,r,b)
        val factor=minOf(1f,width.toFloat()/column.measuredWidth.coerceAtLeast(1),
            height.toFloat()/column.measuredHeight.coerceAtLeast(1))
        column.pivotX=0f
        column.pivotY=0f
        column.scaleX=factor
        column.scaleY=factor
        column.translationX=(width-column.measuredWidth*factor)/2f
        column.translationY=if(floating) 0f else minOf(height/2f-px(42)*factor,
            height-column.measuredHeight*factor).coerceAtLeast(0f)
    }

    override fun onConfigurationChanged(newConfig:android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        style()
        render()
    }
    fun close() {
        closed=true
        removeCallbacks(reset)
        worker.shutdownNow()
        timeWorker.shutdownNow()
        wordTask?.cancel(false)
        dictionaries.close()
        chat.close()
        rates.close()
    }
}
