package io.github.cliu1233399.hibileaf

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.LocalDate
import kotlin.math.*

@Composable fun Options(title:String, names:List<String>, group:Int=-1, current:Int=-1,
                        dismiss:()->Unit, choose:(Int)->Unit) {
    val t=journalText()
    AlertDialog(onDismissRequest=dismiss,title={ Text(title) },text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            names.chunked(3).forEachIndexed { row,list ->
                Row(Modifier.fillMaxWidth()){
                    list.forEachIndexed { j,name ->
                        val i=row*3+j
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if(i==current) Color(0xFFE9DFCB) else Color.Transparent)
                            .clickable { choose(i);dismiss() }.padding(vertical=12.dp),
                            horizontalAlignment=Alignment.CenterHorizontally){
                            if(group>=0) Mark(group,i,36)
                            Text(name,fontSize=14.sp)
                        }
                    }
                    repeat(3-list.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    },confirmButton={TextButton(onClick=dismiss){Text(t[R.string.cancel])}},
        dismissButton={ if(group>=0 && current>=0) TextButton(onClick={choose(-1);dismiss()}){Text(t[R.string.clear])} })
}

@Composable fun Confirm(title:String, description:String, action:String, dismiss:()->Unit, confirm:()->Unit) {
    val t=journalText()
    AlertDialog(onDismissRequest=dismiss,title={Text(title)},text={Text(description)},
        confirmButton={TextButton(onClick={dismiss();confirm()}){Text(action)}},
        dismissButton={TextButton(onClick=dismiss){Text(t[R.string.cancel])}})
}

@Composable private fun Scrap(a:Cutout,page:Float,edit:Boolean,selected:Boolean,select:()->Unit,update:(Cutout)->Unit){
    val ctx=LocalContext.current
    val bmp by produceState<Bitmap?>(null,a.photo) {
        if(a.photo.isNotEmpty()) value=withContext(Dispatchers.IO){loadPhoto(ctx.media(a.photo),960)}
    }
    val live by rememberUpdatedState(a)
    val move by rememberUpdatedState(update)
    val pick by rememberUpdatedState(select)
    val density=LocalDensity.current
    // Keep the input plane unrotated and convert screen deltas to paper coordinates.
    val size=a.size*page
    Canvas(Modifier.offset { IntOffset((a.x*page-size/2).roundToInt(),(a.y*page-size/2).roundToInt()) }
        .size(with(density){size.toDp()})
        .then(if(!edit)Modifier else Modifier.pointerInput(a.id,page){
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false)
                down.consume();pick()
                var item=live
                do {
                    val event=awaitPointerEvent(PointerEventPass.Main)
                    if(event.changes.any { it.pressed }) {
                        val pan=event.calculatePan()
                        val newSize=(item.size*event.calculateZoom()).coerceIn(.12f,.94f)
                        val angle=(item.degrees+event.calculateRotation())%360
                        item=item.copy(x=(item.x+pan.x/page).coerceIn(.06f,.94f),
                            y=(item.y+pan.y/page).coerceIn(.06f,9999f),size=newSize,degrees=angle)
                        if(item!=live) move(item)
                    }
                    event.changes.forEach { it.consume() }
                }while(event.changes.any { it.pressed })
            }
        })) {
        val c=drawContext.canvas.nativeCanvas
        c.save();c.translate(center.x,center.y);c.rotate(a.degrees);c.cutout(a,bmp,this.size.width)
        if(selected) {
            val p=android.graphics.Paint(1).apply {style=android.graphics.Paint.Style.STROKE
                color=0xFF936341.toInt();strokeWidth=1.5.dp.toPx()
                pathEffect=android.graphics.DashPathEffect(floatArrayOf(12f,7f),0f)}
            val r=this.size.width/2;c.drawRect(-r,-r,r,r,p)
        }
        c.restore()
    }
}

@Composable fun Letter(vm:DiaryModel,date:LocalDate,sample:Entry?,pull:(Float)->Unit,release:()->Unit,close:()->Unit) {
    val t=journalText()
    val book=vm.book ?: return
    var showSample by remember(date){mutableStateOf(sample!=null)}
    val isSample=showSample && sample!=null && date !in book.entries
    val entry=book.entries[date] ?: (if(isSample) sample else null) ?: Entry(date)
    val current by rememberUpdatedState(entry)
    var editing by remember(date){mutableStateOf(!entry.written)}
    var active by remember(date){mutableStateOf<String?>(null)}
    var dialog by remember {mutableStateOf("")}
    val focus=LocalFocusManager.current
    val requester=remember { FocusRequester() }
    val scope=rememberCoroutineScope()
    val ctx=LocalContext.current
    val scroll=rememberScrollState()
    var bodyTop by remember {mutableIntStateOf(0)}
    var pageWidth by remember {mutableIntStateOf(1)}
    val chosen=entry.items.firstOrNull { it.id==active }
    fun save(e:Entry) { if(!isSample) vm.change(vm.book!!.save(e)) }
    fun update(item:Cutout) {
        val e=vm.book!!.entries[date] ?: return
        save(e.copy(items=e.items.map { if(it.id==item.id)item else it }))
    }
    fun add(item:Cutout) {
        val placed=item.copy(y=max(0,scroll.value-bodyTop)/pageWidth.toFloat()+.29f)
        val e=vm.book!!.entries[date] ?: Entry(date)
        save(e.copy(items=e.items+placed));active=item.id
        scope.launch { scroll.animateScrollTo(max(0,max(scroll.value,bodyTop-pageWidth/4))) }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null) vm.work(R.string.error_photo,{ctx.importPhoto(uri)}) {
            add(Cutout(photo=it));dialog="frame"
        }
    }
    val onPull by rememberUpdatedState(pull)
    val stop by rememberUpdatedState(release)
    val connection=remember {
        object:NestedScrollConnection {
            var amount=0f
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset {
                if(amount<=0f || available.y>=0f) return Offset.Zero
                val d=max(-amount,available.y)
                amount+=d;onPull(amount)
                return Offset(0f,d)
            }
            override fun onPostScroll(consumed:Offset,available:Offset,source:NestedScrollSource):Offset {
                if(available.y<=0 || source!=NestedScrollSource.UserInput || scroll.value!=0)return Offset.Zero
                amount+=available.y
                onPull(amount)
                return available
            }
            override suspend fun onPreFling(available:Velocity):Velocity {
                if(amount<=0)return Velocity.Zero
                amount=0f;stop()
                return available
            }
        }
    }
    val color=Color(paperColors[entry.paper].opaque())
    Column(Modifier.fillMaxSize().background(color).paperSurface(if(entry.paper==0)80 else 46).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick=close){Text(t[R.string.fold])}
            Text(if(isSample) t[R.string.sample_entry] else if(vm.saved) if(entry.written)t[R.string.saved] else "" else t[R.string.saving],fontSize=12.sp,color=faint,
                modifier=Modifier.weight(1f),maxLines=1,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            TextButton(onClick={
                focus.clearFocus();active=null;showSample=false;editing=!editing;vm.flush()
            }){Text(if(isSample)t[R.string.write_own] else if(editing)t[R.string.done] else t[R.string.edit])}
            if(!isSample) TextButton(onClick={dialog="more"}){Text(t[R.string.more])}
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().nestedScroll(connection)){
            Column(Modifier.fillMaxSize().verticalScroll(scroll,overscrollEffect=null)){
                Column(Modifier.padding(horizontal=26.dp).onSizeChanged {bodyTop=it.height}){
                    Spacer(Modifier.height(20.dp))
                    Text(t.date(date),fontSize=29.sp,fontFamily=FontFamily.Serif,color=ink)
                    Text(t.weekday(date),fontSize=14.sp,letterSpacing=2.sp,color=faint)
                    Row(Modifier.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                        listOf(entry.mood,entry.sky,entry.stamp).forEachIndexed { i,n->
                            val title=listOf(t[R.string.mood],t[R.string.weather],t[R.string.seal])[i]
                            Row(Modifier.weight(1f).clickable(enabled=editing){dialog=listOf("mood","weather","seal")[i]}
                                .heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically) {
                                if(n>=0 || i==2) Mark(i,if(i==2)entry.seal else n,26)
                                val name=listOf(t.moods,t.skies,t.stamps)[i].getOrNull(n)
                                Text(name ?: if(i==2) t[R.string.seal] else if(editing)"＋$title" else if(i==0)t[R.string.no_mood] else t[R.string.no_weather],
                                    fontSize=13.sp,color=faint,maxLines=2,modifier=Modifier.padding(start=3.dp))
                            }
                        }
                    }
                    if(editing || entry.caption.isNotBlank()) {
                        BasicTextField(entry.caption,{save(current.copy(caption=it.take(80)))},readOnly=!editing,
                            singleLine=true,modifier=Modifier.fillMaxWidth().padding(bottom=15.dp),
                            textStyle=TextStyle(color=rust,fontSize=15.sp),decorationBox={inner->
                                Box{if(entry.caption.isEmpty())Text(t[R.string.caption_hint],color=faint,fontSize=13.sp);inner()}
                            })
                    }
                    HorizontalDivider(color=ink.copy(alpha=.14f))
                    Spacer(Modifier.height(10.dp))
                }
                BoxWithConstraints(Modifier.fillMaxWidth().onSizeChanged {pageWidth=it.width}){
                    val page=constraints.maxWidth.toFloat()
                    val reach=entry.items.maxOfOrNull { it.y+it.size*.72f+.14f } ?: 0f
                    val minHeight=maxOf(480.dp,maxWidth*reach)
                    val pad=26.dp
                    Box(Modifier.fillMaxWidth().heightIn(min=minHeight).drawBehind {
                        if(entry.paper==1 || entry.paper==2) {
                            val step=if(entry.paper==1)34.sp.toPx() else 17.sp.toPx()
                            val margin=pad.toPx()
                            var at=step
                            while(at<size.height){
                                drawLine(ink.copy(alpha=.10f),Offset(margin,at),Offset(size.width-margin,at),1f);at+=step
                            }
                            if(entry.paper==2){
                                at=margin
                                while(at<size.width-margin) {
                                    drawLine(ink.copy(alpha=.09f),Offset(at,0f),Offset(at,size.height),1f);at+=step
                                }
                            }
                        } else if(entry.paper==3){
                            val r=java.util.Random(39)
                            repeat((size.height/2).toInt().coerceAtMost(6000)){
                                drawCircle(rust.copy(alpha=.08f),1.4f,Offset(r.nextFloat()*size.width,r.nextFloat()*size.height))
                            }
                        }
                    }){
                        val style=TextStyle(fontSize=18.sp,lineHeight=34.sp,color=ink,fontFamily=FontFamily.Serif)
                        if(editing) BasicTextField(entry.body,{save(current.copy(body=it))},
                            modifier=Modifier.fillMaxWidth().padding(horizontal=pad).heightIn(min=minHeight)
                                .focusRequester(requester).padding(bottom=100.dp),
                            textStyle=style,cursorBrush=SolidColor(rust),decorationBox={inner->
                                Box { if(entry.body.isEmpty() && entry.items.isEmpty()) Text(t[R.string.entry_hint],style=style,color=faint.copy(alpha=.65f));inner() }
                            })
                        else Text(entry.body,Modifier.padding(horizontal=pad).padding(bottom=100.dp),style=style)
                        entry.items.forEach { a ->
                            key(a.id){Scrap(a,page,editing,editing && a.id==active,
                                {focus.clearFocus();active=a.id},::update)}
                        }
                    }
                }
            }
        }
        if(editing) {
            HorizontalDivider(color=ink.copy(alpha=.11f))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
                horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                if(chosen==null) {
                    TextButton(onClick={requester.requestFocus()}){Text(t[R.string.text_tool])}
                    TextButton(onClick={focus.clearFocus();picker.launch("image/*")}){Text(t[R.string.photo_tool])}
                    TextButton(onClick={focus.clearFocus();dialog="sticker"}){Text(t[R.string.sticker_tool])}
                    TextButton(onClick={dialog="paper"}){Text(t[R.string.paper_tool])}
                } else {
                    TextButton(onClick={active=null}){Text(t[R.string.finish_item])}
                    if(chosen.photo!="")TextButton(onClick={dialog="frame"}){Text(t[R.string.frame_tool])}
                    TextButton(onClick={save(entry.copy(items=entry.items-chosen+chosen))}){Text(t[R.string.bring_front])}
                    TextButton(onClick={save(entry.copy(items=listOf(chosen)+(entry.items-chosen)))}){Text(t[R.string.send_back])}
                    TextButton(onClick={dialog="remove"}){Text(t[R.string.remove])}
                }
            }
        }
    }
    val dismiss={dialog=""}
    when(dialog){
        "mood" -> Options(t[R.string.mood],t.moods,0,entry.mood,dismiss){save(entry.copy(mood=it))}
        "weather" -> Options(t[R.string.weather],t.skies,1,entry.sky,dismiss){save(entry.copy(sky=it))}
        "seal" -> Options(t[R.string.choose_seal],t.stamps,2,entry.stamp,dismiss){save(entry.copy(stamp=it))}
        "sticker" -> Options(t[R.string.choose_sticker],t.stamps,2,-1,dismiss){add(Cutout(stamp=it,size=.24f))}
        "frame" -> if(chosen!=null)Options(t[R.string.choose_frame],t.frames,-1,chosen.frame,dismiss){update(chosen.copy(frame=it))}
        "paper" -> Options(t[R.string.choose_paper],t.papers,-1,entry.paper,dismiss){save(entry.copy(paper=it))}
        "more" -> AlertDialog(onDismissRequest=dismiss,title={Text(t[R.string.this_day])},text={
            Column {
                Text(t[R.string.editor_help])
                if(entry.written)TextButton(onClick={dialog="trash"}) { Text(t[R.string.move_to_trash],color=rust) }
            }
        },confirmButton={TextButton(onClick=dismiss){Text(t[R.string.got_it])}})
        "trash" -> Confirm(t[R.string.move_prompt],t[R.string.move_note],t[R.string.move_confirm],dismiss){
            vm.change(book.remove(date,System.currentTimeMillis()),true);close()
        }
        "remove" -> Confirm(t[R.string.remove_prompt],t[R.string.remove_note],t[R.string.remove],dismiss){
            if (!isSample) vm.purge(book.save(entry.copy(items=entry.items-chosen!!)))
            active=null
        }
    }
}
