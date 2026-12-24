package io.github.cliu1233399.hibileaf

import android.graphics.*
import android.graphics.Canvas as Paper
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*

import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.LocalDate
import kotlin.math.*

private class FolderPaint(val art:Stationery?, val t:JournalText) {
    private val p=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface=Typeface.create("serif",Typeface.NORMAL)
        textLocale=t.locale
    }
    private val tabShape=Path()
    private val texture=art?.texture(415f,128)
    private val tabTexture=art?.texture(386f,62)
    private val tagTexture=art?.texture(155f,100)
    private val shades=intArrayOf(0xBCC0A1,0xE7D7B7,0xC3C7A9,0xE1D1AE,0xD4D2BB,0xD2C6AB)
    private val dark=0xFF32351F.toInt()
    private val dateFormat=java.time.format.DateTimeFormatter.ofPattern("MM/dd",java.util.Locale.ROOT)
    private val monthFormat=java.time.format.DateTimeFormatter.ofPattern("yyyy/MM",java.util.Locale.ROOT)
    private val digits=Array(32){it.toString().padStart(2,'0')}

    // The tip of the paper tag is anchored to the moving thumb. Its width stays
    // constant within each level so dates do not cause the label to jitter.
    fun dateTag(c:Paper, date:LocalDate, level:Int, x:Float, y:Float, density:Float, visibility:Float) = with(c) {
        val w=when(level) { 0->111f; 1->95f; else->66f }
        save()
        translate(x-(13f-5f*(1-visibility))*density,y)
        scale(density,density)
        if(visibility<1f) saveLayerAlpha(-w-6f,-23f,5f,23f,(visibility*255).roundToInt())
        tabShape.rewind()
        tabShape.moveTo(-w+6f,-17f)
        tabShape.lineTo(-12f,-17f);tabShape.quadTo(-9f,-17f,-7f,-13f)
        tabShape.lineTo(-1f,-2f);tabShape.quadTo(0f,0f,-1f,2f)
        tabShape.lineTo(-7f,13f);tabShape.quadTo(-9f,17f,-12f,17f)
        tabShape.lineTo(-w+6f,17f);tabShape.quadTo(-w,17f,-w,11f)
        tabShape.lineTo(-w,-11f);tabShape.quadTo(-w,-17f,-w+6f,-17f)
        tabShape.close()
        p.color=0x1246371C
        for(i in 3 downTo 1) {
            save();translate(-i*.34f,i*.85f);drawPath(tabShape,p);restore()
        }
        p.color=0xFFFDF9EB.toInt();drawPath(tabShape,p)
        tagTexture?.let { drawPath(tabShape,it) }
        p.style=Paint.Style.STROKE;p.strokeWidth=.75f;p.color=0xAD9BA080.toInt()
        drawPath(tabShape,p);p.style=Paint.Style.FILL
        p.color=0xFF909774.toInt();drawCircle(-9f,0f,1.65f,p)
        if(level==2) {
            label(date.year.toString(),-w+10f,5.5f,16f)
        } else {
            label(date.year.toString(),-w+9f,4.2f,12f,0xFF66694D.toInt())
            rule(-w+43f,-7f,-w+43f,7f)
            val main=if(level==0)date.format(dateFormat) else t.month(date.monthValue)
            label(main,-w+50f,5.5f,15.8f,dark,w-64f)
        }
        if(visibility<1f) restore()
        restore()
    }

    private fun Paper.label(s:String,x:Float,y:Float,sz:Float,color:Int=dark,maxW:Float=340f,fit:Boolean=false) {
        p.color=color;p.textSize=sz
        val width=p.measureText(s)
        if(fit && width>maxW) p.textSize=sz*(maxW/width).coerceAtLeast(.82f)
        val line=if(width>maxW && (!fit || p.measureText(s)>maxW+.1f))
            TextUtils.ellipsize(s,p,maxW,TextUtils.TruncateAt.END).toString() else s
        drawText(line,x,y,p)
    }
    private fun Paper.rule(x:Float,y:Float,end:Float,bottom:Float=y){
        p.color=0x61474832;p.strokeWidth=.58f
        drawLine(x,y,end,bottom,p)
    }
    fun tab(c:Paper,date:LocalDate,level:Int,gap:Float,below:Boolean,alpha:Float,open:Float,slotHeight:Float) = with(c) {
        val slot=when(level){0->date.toEpochDay();1->date.monthValue.toLong();else->date.year.toLong()}
        val bg=shades[Math.floorMod(slot,shades.size.toLong()).toInt()]
        val text=when(level){0->date.format(dateFormat);1->date.format(monthFormat);else->date.year.toString()}
        val fold=1f-fadeIn(0f,.106f,open)
        val lip=gap*.54f*fold
        val width=if(level==1)131f else 108f
        tabShape.rewind()
        tabShape.moveTo(0f,12f);tabShape.quadTo(0f,0f,13f,0f)
        tabShape.lineTo(width-22,0f);tabShape.cubicTo(width-6,0f,width-9,lip,width+10,lip)
        tabShape.lineTo(328f,lip);tabShape.quadTo(340f,lip,340f,lip+12)
        val tail=slotHeight+17f*fold
        tabShape.lineTo(340f,tail);tabShape.lineTo(0f,tail);tabShape.close()
        c.save()
        if(below){translate(0f,slotHeight);scale(1f,-1f)}
        p.color=0x1E433921;translate(0f,-1.6f);drawPath(tabShape,p);translate(0f,1.6f)
        p.color=bg.opaque();drawPath(tabShape,p)
        tabTexture?.let {drawPath(tabShape,it)}
        p.style=Paint.Style.STROKE;p.strokeWidth=.9f;p.color=0x9AFFFDF0.toInt();drawPath(tabShape,p);p.style=Paint.Style.FILL
        p.color=0x144C3821;p.alpha=(20*fold).roundToInt();drawRoundRect(2f,slotHeight-6,338f,slotHeight+8,6f,6f,p)
        restore()
        val tabInk=1f-fadeIn(.006f,.062f,open)
        label(text,24f,(if(below)slotHeight-gap else 0f)+gap*.51f+5,min(18.7f,gap*.49f),Color.argb((tabInk*255).roundToInt(),50,53,31))
        if(alpha<1f){
            save();if(below){translate(0f,slotHeight);scale(1f,-1f)}
            p.color=0xFAF5E9.opaque();p.alpha=((1-alpha)*255).toInt()
            drawPath(tabShape,p);restore()
        }
    }

    private fun Paper.postmark(date:LocalDate,x:Float,y:Float,scale:Float) {
        save();translate(x,y);scale(scale,scale);rotate(-13f)
        p.style=Paint.Style.STROKE;p.color=0x48564625;p.strokeWidth=.85f
        p.pathEffect=DashPathEffect(floatArrayOf(3f,1.4f,6f,.7f),1f)
        drawCircle(0f,0f,28f,p);drawCircle(0f,0f,23f,p)
        p.pathEffect=null
        for(i in -1..1){
            val cy=i*5f
            tabShape.rewind();tabShape.moveTo(-79f,cy)
            tabShape.cubicTo(-63f,cy-10,-53f,cy+9,-38f,cy)
            tabShape.quadTo(-27f,cy-4,-21f,cy)
            drawPath(tabShape,p)
        }
        drawLine(-20f,-7f,20f,-7f,p);drawLine(-20f,7f,20f,7f,p)
        p.style=Paint.Style.FILL
        label(date.toString(),-20f,2.7f,7.2f,0x65564625)
        restore()
    }
    private fun Paper.weatherOrMood(type:Int,index:Int,x:Float,y:Float) {
        if(type==0 && index==1){
            p.color=dark;p.strokeWidth=.95f;p.style=Paint.Style.STROKE
            for(i in -1..1){
                val v=y+i*4
                tabShape.rewind();tabShape.moveTo(x,v)
                tabShape.cubicTo(x+7,v-5,x+12,v+5,x+19,v)
                drawPath(tabShape,p)
            }
            p.style=Paint.Style.FILL
        }else if(type==1 && index==0){
            save();translate(x+9,y)
            p.color=dark;p.strokeWidth=.95f;p.style=Paint.Style.STROKE
            drawCircle(0f,0f,5.2f,p)
            repeat(10){drawLine(0f,-7.2f,0f,-10f,p);rotate(36f)}
            p.style=Paint.Style.FILL;restore()
        }else art(type,index,x+9f,y,19f)
    }

    fun folder(c:Paper,date:LocalDate,level:Int,entry:Entry?,summary:Summary?,today:LocalDate,
               height:Float,photos:Map<String,Bitmap?>,inkAlpha:Float) = with(c) {
        val mood=entry?.mood ?: summary?.mood ?: -1
        val full=entry?.written==true || summary!=null
        val layout=PaperLayout(height)
        val y=layout.rim
        val h=layout.content
        val pad=30f
        // Warm contact shadows and two uneven layers of stock behind the front sheet.
        val lift=.22f+.78f*fadeIn(45f,330f,height)
        for(i in 5 downTo 1){
            p.color=0x12443317
            val spread=i*lift
            drawRoundRect(-spread*.85f,y+spread*.5f,340+spread*.85f,height+2.15f*spread,5f+spread,5f+spread,p)
        }
        p.color=0xFFD8CEB1.toInt();drawRoundRect(12f,0f,329f,height-6,6f,6f,p)
        p.color=0xFFFFFDF6.toInt();drawRoundRect(13f,1f,330f,height-4,5f,5f,p)
        p.color=0xFFCFC3A8.toInt();drawRoundRect(7f,5f,335f,height-4,5f,5f,p)
        p.color=0xFFFFF9ED.toInt();drawRoundRect(7f,6.2f,335f,height-4,5f,5f,p)
        p.color=0xFFCCBFA2.toInt();drawRoundRect(0f,y-.8f,340f,height+1.5f,5f,5f,p)
        p.color=0xFFFFFCF5.toInt();drawRoundRect(0f,y,340f,height,5f,5f,p)
        if(mood>=0){
            p.color=moodColors[mood].opaque();p.alpha=(24*inkAlpha).roundToInt();drawRoundRect(0f,y,340f,height,5f,5f,p)
        }
        texture?.let {drawRoundRect(0f,y,340f,height,5f,5f,it)}
        p.style=Paint.Style.STROKE;p.color=0xBEFFFEF6.toInt();p.strokeWidth=1.05f
        drawRoundRect(.6f,y+.5f,339.4f,height-.8f,5f,5f,p);p.style=Paint.Style.FILL
        val clip=fadeIn(130f,295f,h)
        if(clip>0f)art?.item(c,1,299f,y+11f,49f+16*clip,(clip*255).roundToInt())
        if(inkAlpha<=0f)return@with
        if(inkAlpha<1f)saveLayerAlpha(-8f,0f,350f,height+16f,(inkAlpha*255).roundToInt())
        val big=when(level){0->digits[date.dayOfMonth];1->digits[date.monthValue];else->date.year.toString()}
        val fontH=min(layout.title*.546f,80f)
        val fontW=if(level==2)min(145f,fontH*2.76f) else min(105f,fontH*1.56f)
        val cy=layout.titleMid
        p.color=dark
        val numberHeight=if(level==2)min(52f,fontH) else fontH
        FolioNumbers.draw(c,big,pad,cy-numberHeight/2,fontW,numberHeight,p)
        val divider=pad+fontW+17f
        rule(divider,cy-fontH*.41f,divider,cy+fontH*.41f)
        val info=when(level){0->t.period(date.coverPeriod(1));1->t.year(date.year);else->t[R.string.year_recap]}
        val ix=divider+17f
        val typeScale=(layout.title/74f).coerceIn(.61f,1f)
        label(info,ix,cy-5f*typeScale,(if(t.english)15f else 17.6f)*typeScale,dark,320-ix,fit=true)
        val subtitle=if(level==0)t.weekday(date,today,compact=true) else t.recordedDays(summary?.count ?: 0)
        label(subtitle,ix,cy+min(25f,layout.title*.28f)*typeScale,(if(t.english)13.7f else 17f)*typeScale,dark,320-ix,fit=true)
        if(layout.sentenceAlpha>0f){
            val a=layout.sentenceAlpha
            if(a<1f)saveLayerAlpha(0f,layout.rule1-2,340f,layout.rule2+2,(a*255).roundToInt())
            rule(pad,layout.rule1,340-pad)
            val line=entry?.preview ?: summary?.line.orEmpty()
            label(line.ifBlank { if(full) t[R.string.memory] else if(level>0) t[R.string.blank_period] else if(date==today) t[R.string.blank_today] else t[R.string.blank_day] },
                pad,layout.rule1+layout.sentence*.5f+6f,18f,dark,340-pad*2)
            if(a<1f)restore()
        }
        if(layout.detailsAlpha<=0f){
            if(inkAlpha<1f)restore()
            return@with
        }
        if(layout.detailsAlpha<1f)saveLayerAlpha(-2f,layout.rule2-3,342f,height+2,(255*layout.detailsAlpha).roundToInt())
        rule(pad,layout.rule2,340-pad)
        val by=layout.rule2+max(16f,layout.footer*.237f)
        if(mood>=0){
            weatherOrMood(0,mood,pad,by);label(t.moods[mood],pad+24,by+5,if(t.english)12f else 14f,dark,if(level==0)59f else 53f)
        }
        if(entry!=null && entry.sky>=0){
            if(mood>=0)rule(pad+89,by-7,pad+89,by+7)
            val x=if(mood>=0) pad+98 else pad
            weatherOrMood(1,entry.sky,x,by);label(t.skies[entry.sky],x+24,by+5,if(t.english)12f else 14f,dark,65f)
        }
        if(!full && level==0) label(t[R.string.tap_write],pad,by+5,14f,0xFF696B50.toInt())
        val pictures=summary?.photos.orEmpty()
        if(pictures.isEmpty()){
            val seal=if(!full)0 else entry?.seal ?: summary?.seal ?: 0
            val size=layout.stampSize
            val markScale=min(1f,layout.footer/133f)
            postmark(date,299f-97f*markScale,layout.rule2+layout.footer*.604f,markScale)
            val sx=340-size*.55f-8;val sy=height-size*.516f
            val bot=when(seal){0->0;3->3;7->2;else->-1}
            if(art!=null && bot>=0)art.item(c,bot,sx,sy,size)
            else {
                save();translate(sx,sy);rotate(-9f)
                art(2,seal,0f,0f,size*.72f);restore()
            }
        } else pictures.forEachIndexed { i,name ->
            val photoSize=min(65f,layout.footer*.62f)
            save();translate(306f-photoSize*.25f-(pictures.size-1-i)*photoSize*.6f,layout.rule2+layout.footer*.56f)
            rotate(if(i%2==0) -7f else 8f)
            cutout(Cutout(photo=name),photos[name],photoSize);restore()
        }
        if(layout.detailsAlpha<1f)restore()
        if(inkAlpha<1f)restore()
    }
}

private fun resist(x:Float,last:Float):Float {
    val bound=x.coerceIn(0f,last)
    val overflow=x-bound
    return bound+overflow/(1+abs(overflow)*3.7f)
}

@Composable internal fun Archive(
    vm:ArchiveState, book:Journal, today:LocalDate, open:()->Unit, feedback:()->Unit,
    search:()->Unit, settings:()->Unit, backdrop:MutableFloatState?=null,
    editCover:(CoverPeriod)->Unit={}
) {
    val t=journalText()
    val level=vm.level
    val ctx=LocalContext.current
    val first=remember(book,today){book.first(today)}
    val line=remember(first,today,level){Timeline(first,today,level)}
    val scope=rememberCoroutineScope()
    var pos by remember(line){mutableFloatStateOf(line.index(vm.selected).toFloat())}
    var rail by remember(line){mutableStateOf(false)}
    var motion by remember(line){mutableStateOf<Job?>(null)}
    var trip by remember(line){mutableStateOf<ReturnTrip?>(null)}
    var returning by remember(first,today){mutableStateOf(false)}
    var destination by remember(line){mutableIntStateOf(level)}
    var change by remember(line){mutableFloatStateOf(0f)}
    var switching by remember(line){mutableStateOf(false)}
    val nearest by remember(line){derivedStateOf { pos.roundToInt().coerceIn(0,line.last) }}
    fun realIndex(i:Int)=trip?.index(i) ?: i
    fun anchor()=line.date(realIndex(nearest),vm.selected)

    // Only the surrounding tabs go out of focus. Both levels use the same centre sheet.
    val frame=remember(change){LevelFrame(change)}
    SideEffect { backdrop?.floatValue=frame.soft }
    DisposableEffect(backdrop) { onDispose { backdrop?.floatValue=0f } }
    val shownLevel=if(frame.incoming) destination else level
    val shownLine=remember(first,today,shownLevel){Timeline(first,today,shownLevel)}
    val current=anchor()
    val incomingIndex=shownLine.index(current)
    val groups=remember(book.entries,book.covers,shownLevel,today) {
        book.summaries(shownLevel,today)
    }
    val materials=LocalPaper.current
    val painter=remember(materials,t) { FolderPaint(materials,t) }
    val thumbs=remember(groups){mutableStateMapOf<String,Bitmap?>()}
    LaunchedEffect(shownLine,incomingIndex,groups){
        if(shownLevel==0)return@LaunchedEffect
        delay(35)
        val names=listOf(incomingIndex,incomingIndex+1,incomingIndex-1).filter { it in 0..shownLine.last }
            .flatMap { groups[shownLine.date(it).period(shownLevel)]?.photos.orEmpty() }
        thumbs.keys.toList().filterNot { it in names }.forEach { thumbs.remove(it) }
        names.forEach { if(!thumbs.containsKey(it)) thumbs[it]=withContext(Dispatchers.IO){loadPhoto(ctx.media(it),260)} }
    }
    DisposableEffect(line){onDispose { motion?.cancel() }}
    LaunchedEffect(vm.selected,line) {
        if(motion?.isActive!=true && line.index(vm.selected)!=nearest) pos=line.index(vm.selected).toFloat()
    }
    fun stopScroll() {
        motion?.cancel()
        trip?.let {
            // Keep the day under the finger if a return is interrupted.
            pos=it.interrupt(pos)
            trip=null
        }
    }
    fun snap(target:Int, speed:Float=0f) {
        if(switching)return
        stopScroll()
        motion=scope.launch {
            val goal=target.coerceIn(0,line.last).toFloat()
            val from=pos
            val travel=goal-from
            val duration=if(speed==0f) 390 else (410+abs(travel)*54).toInt().coerceIn(410,1050)
            val slope=if(abs(travel)<.02f) 0f else (speed*duration/1000/travel).coerceIn(0f,3f)
            animate(0f,1f,animationSpec=tween(duration,easing=LinearEasing)) { t,_ ->
                pos=from+travel*(t*t*(3-2*t)+slope*t*(1-t)*(1-t))
            }
            pos=goal
            vm.selected=line.date(goal.toInt(),vm.selected)
            if(abs(travel)>.03f || speed!=0f) feedback()
        }
    }
    fun rollHome() {
        if(trip!=null)return
        stopScroll()
        val path=ReturnTrip(pos.coerceIn(0f,line.last.toFloat()))
        trip=path
        pos=path.start
        motion=scope.launch {
            if(path.start>0f) {
                animate(path.start,0f,animationSpec=tween(path.duration,easing=FastOutSlowInEasing)) { value,_ ->
                    pos=value
                }
            }
            pos=0f
            trip=null
            vm.selected=today
            feedback()
        }
    }
    LaunchedEffect(line) {
        if(level==0 && returning) {
            returning=false
            rollHome()
        }
    }
    fun switch(to:Int) {
        if(switching || rail)return
        val target=to.coerceIn(0,2)
        if(target==level && change==0f) {
            if(abs(pos-nearest)>.001f) snap(nearest)
            return
        }
        stopScroll()
        val selected=anchor()
        val commit=target!=level
        if(commit) destination=target
        switching=true
        motion=scope.launch {
            val duration=if(commit) (680*(1f-change)).roundToInt().coerceAtLeast(310) else 245
            animate(change,if(commit)1f else 0f,animationSpec=tween(duration,easing=FastOutSlowInEasing)) { value,_ ->
                change=value
            }
            if(commit) {
                vm.selected=selected
                vm.level=target
                if(!returning)feedback()
            } else {
                switching=false
                destination=level
                if(abs(pos-nearest)>.001f) snap(nearest)
            }
        }
    }
    val go by rememberUpdatedState<(Int,Float)->Unit> { n,v->snap(n,v) }
    val zoom by rememberUpdatedState<(Int)->Unit> { switch(it) }
    val hit by rememberUpdatedState { open() }
    val d=LocalDensity.current.density
    val tagAlpha by animateFloatAsState(if(rail)1f else 0f,tween(if(rail)125 else 175),label="日期纸签")
    ArchiveHeader(level+(destination-level)*fadeIn(.06f,.8f,change),{
        if(change==0f) switch(it)
    },search,settings)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w=constraints.maxWidth.toFloat();val h=constraints.maxHeight.toFloat()
        val card=min(h*.528f,min(498*d,w*1.065f))
        val gap=min(46*d,(h-card)*.116f)
        val geometry=remember(card,gap){DrawerMotion(card,gap)}
        val origin=(h-card)/2
        val step=(gap+(card-gap)*.44f)
        val width=min(w-46*d,min(460*d,card*1.15f)).coerceAtLeast(1f)
        val centerX=w/2-3*d
        val sy=width/340f
        val railTop=20*d
        val railH=max(h-railTop-68*d,1f)
        val drawPos=if(frame.incoming) incomingIndex.toFloat() else pos+(nearest-pos)*frame.settle
        val last=shownLine.last-(trip?.skipped ?: 0)
        val bounded=drawPos.coerceIn(0f,last.toFloat())
        val bounce=(drawPos-bounded)*step*.72f
        val base=bounded.toInt()
        val oldest=min(last,base+4)
        val newest=max(0,base-3)
        val blur=frame.soft*5.5f*d
        val effect=remember(blur) {
            if(blur>.1f && Build.VERSION.SDK_INT>=31) BlurEffect(blur,blur,TileMode.Decal) else null
        }
        // On older devices use a filtered, low-resolution copy of just the tabs.
        val softTabs=remember(w,h) {
            if(Build.VERSION.SDK_INT<31) Bitmap.createBitmap(max(1,(w/d/7).roundToInt()),
                max(1,(h/d/7).roundToInt()),Bitmap.Config.ARGB_8888) else null
        }
        val filter=remember { Paint(Paint.FILTER_BITMAP_FLAG) }
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            renderEffect=effect
            alpha=frame.tabs
        }) {
            if(frame.tabs==0f)return@Canvas
            val canvas=drawContext.canvas.nativeCanvas
            fun drawTabs(c:Paper) {
                for(side in -1..1 step 2){
                    val indices=if(side<0) oldest downTo (base+1) else newest..base
                    for(i in indices) {
                        val delta=bounded-i
                        val distance=abs(delta)
                        val open=geometry.opening(delta)
                        if(open>=.14f || distance>=4f)continue
                        val top=geometry.top(delta)
                        val slotHeight=(geometry.bottom(delta)-top)/sy
                        val shrink=geometry.widthScale(delta)
                        val opacity=(1f-fadeIn(3f,4f,distance))*(1f-fadeIn(.094f,.14f,open))
                        val fade=1f-distance*.105f
                        c.save()
                        val tucked=if(side<0) gap*.4f else card-gap*1.4f
                        c.translate(centerX-width*shrink/2,origin+top+(tucked-top)*frame.gather+bounce)
                        c.scale(sy*shrink,sy)
                        if(opacity<1f)c.saveLayerAlpha(-4f,-25f,344f,slotHeight+25f,(opacity*255).roundToInt())
                        painter.tab(c,shownLine.date(realIndex(i)),shownLevel,gap/sy,side>0,fade,open,slotHeight)
                        if(opacity<1f)c.restore()
                        c.restore()
                    }
                }
            }
            if(softTabs==null || frame.soft<1f)drawTabs(canvas)
            if(softTabs!=null && frame.soft>0f) {
                softTabs.eraseColor(Color.TRANSPARENT)
                val small=Paper(softTabs)
                small.scale(softTabs.width/w,softTabs.height/h)
                drawTabs(small)
                filter.alpha=(255*frame.soft).roundToInt()
                canvas.drawBitmap(softTabs,null,RectF(0f,0f,w,h),filter)
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { clip=true }
            .semantics {
                contentDescription=when(shownLevel) {
                    0 -> t.date(current)+" · "+book.entries[current]?.preview.orEmpty()
                    else -> listOfNotNull(t.period(current.coverPeriod(shownLevel)),
                        groups[current.period(shownLevel)]?.line?.takeIf { it.isNotBlank() }).joinToString(" · ")
                }
                onClick(t[R.string.open]){
                    if(switching) return@onClick false
                    stopScroll()
                    if(level==0) {vm.selected=anchor();open()} else switch(level-1)
                    true
                }
                customActions=listOf(CustomAccessibilityAction(t[R.string.previous]){snap(realIndex(nearest)+1);true},
                    CustomAccessibilityAction(t[R.string.next]){snap(realIndex(nearest)-1);true})
            }.pointerInput(line,w,h) {
                awaitEachGesture {
                    val down=awaitFirstDown();down.consume()
                    if(switching)return@awaitEachGesture
                    stopScroll()
                    val start=pos
                    val velocity=VelocityTracker().apply {addPosition(down.uptimeMillis,down.position)}
                    var raw=start
                    var moved=false;var multi=false;var pinch=1f
                    var dragStart=0f
                    rail=down.position.x>w-23*d && line.last>0
                    if(rail) pos=((down.position.y-railTop)/railH).coerceIn(0f,1f).let { (1f-it)*line.last }
                    var lastY=down.position.y
                    do {
                        val event=awaitPointerEvent()
                        val pt=event.changes.first()
                        if(event.changes.size>=2) {
                            if(!multi && rail)pos=start
                            multi=true;rail=false
                            pinch=(pinch*event.calculateZoom()).coerceIn(.55f,1.65f)
                            val amount=pinchProgress(pinch,level)
                            destination=level+amount.sign.toInt()
                            change=abs(amount)
                        } else if(!multi) {
                            velocity.addPosition(pt.uptimeMillis,pt.position)
                            val dist=pt.position-down.position
                            if(!moved && abs(dist.y)>viewConfiguration.touchSlop) {
                                dragStart=sign(dist.y)*viewConfiguration.touchSlop
                                moved=true
                            }
                            if(rail) {
                                val sensitivity=when {
                                    pt.position.x>w-55*d -> line.last.toFloat()
                                    pt.position.x>w-130*d -> min(line.last.toFloat(),if(level==0)365f else 24f)
                                    else -> min(line.last.toFloat(),if(level==0)31f else 8f)
                                }
                                pos=(pos-(pt.position.y-lastY)/railH*sensitivity).coerceIn(0f,line.last.toFloat())
                                lastY=pt.position.y
                            } else if(moved) {
                                raw=start+(dist.y-dragStart)/step
                                pos=resist(raw,line.last.toFloat())
                            }
                        }
                        event.changes.forEach { it.consume() }
                    } while(event.changes.any { it.pressed })
                    when {
                        multi -> {
                            if(change>=COMMIT_PINCH) zoom(destination)
                            else if(change>0f) zoom(level)
                            else go(nearest,0f)
                        }
                        rail -> {rail=false;go(nearest,0f)}
                        moved -> {
                            val v=(velocity.calculateVelocity().y/step).coerceIn(-21f,21f)
                            val target=if(raw !in 0f..line.last.toFloat()) nearest else (pos+v*.27f).roundToInt()
                            go(target,v)
                        }
                        else -> {
                            val y=down.position.y-origin
                            val index=(min(line.last,nearest+3) downTo max(0,nearest-3)).lastOrNull {
                                val delta=pos-it
                                y in geometry.top(delta)..geometry.bottom(delta)
                            }
                            when {
                                index==null -> go(nearest,0f)
                                index!=nearest || abs(pos-nearest)>.06f -> go(index,0f)
                                level>0 -> zoom(level-1)
                                else -> { vm.selected=line.date(index); hit() }
                            }
                        }
                    }
                }
            }) {
            val c=drawContext.canvas.nativeCanvas
            // Keep the front sheet full-resolution while the tabs behind it merge.
            if(frame.soft>0f)drawRect(milk.copy(alpha=.22f*frame.soft))
            for(i in min(base+1,last) downTo base) {
                val delta=bounded-i
                val open=geometry.opening(delta)
                val opacity=fadeIn(.013f,.094f,open)
                if(opacity<=0f)continue
                val top=geometry.top(delta)
                val height=(geometry.bottom(delta)-top)/sy
                val shrink=geometry.widthScale(delta)
                val date=shownLine.date(realIndex(i),current)
                c.save()
                val lift=1f-.032f*frame.gather
                c.scale(lift,lift,centerX,h/2)
                c.translate(centerX-width*shrink/2,origin+top+bounce)
                c.scale(sy*shrink,sy)
                if(opacity<1f)c.saveLayerAlpha(-12f,-25f,352f,height+20,(255*opacity).roundToInt())
                painter.folder(c,date,shownLevel,if(shownLevel==0)book.entries[date] else null,
                    groups[date.period(shownLevel)],today,height,thumbs,frame.ink)
                if(opacity<1f)c.restore()
                c.restore()
            }
            if(shownLine.last>0){
                val rx=w-13*d
                val position=trip?.position(bounded) ?: bounded
                val ry=railTop+railH*(1-position/shownLine.last)
                val strength=frame.tabs
                drawLine(moss.copy(alpha=(.48f+.25f*tagAlpha)*strength),Offset(rx,railTop),Offset(rx,railTop+railH),(.77f+.38f*tagAlpha)*d)
                if(tagAlpha>0f){
                    drawCircle(moss.copy(alpha=.14f*tagAlpha),11*d,Offset(rx,ry))
                    drawCircle(milk,6.4f*d*tagAlpha,Offset(rx,ry))
                    painter.dateTag(c,current,shownLevel,rx,ry,d,tagAlpha*strength)
                }
                drawCircle(moss.copy(alpha=strength),(4.2f+.75f*tagAlpha)*d,Offset(rx,ry))
            }
        }
        if(!rail) Box(Modifier.align(Alignment.BottomCenter).padding(bottom=10.dp)
            .graphicsLayer {alpha=frame.tabs},contentAlignment=Alignment.Center) {
            if(shownLevel==0) Text(t[R.string.archive_hint],color=faint,fontSize=13.sp,
                fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,letterSpacing=if(t.english)0.sp else 2.sp,
                modifier=Modifier.graphicsLayer {
                    alpha=1f-fadeIn(.04f,.43f,drawPos)
                    translationY=(1-alpha)*5*d
                })
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
                if(shownLevel>0) Surface(onClick={
                    if(!switching && level==shownLevel && change==0f && trip==null) {
                        stopScroll()
                        val selected=anchor()
                        pos=nearest.toFloat()
                        vm.selected=selected
                        editCover(selected.coverPeriod(level))
                    }
                },shape=androidx.compose.foundation.shape.RoundedCornerShape(22.dp),color=moss,shadowElevation=3.dp) {
                    Text(if(shownLevel==1)t[R.string.edit_month_cover] else t[R.string.edit_year_cover],color=milk,fontSize=15.sp,letterSpacing=if(t.english)0.sp else 1.sp,
                        fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,
                        modifier=Modifier.padding(horizontal=18.dp,vertical=8.dp))
                }
                if(drawPos>.5f || shownLevel!=0) Surface(onClick={
                    if(!switching && change==0f && trip==null) {
                        if(level==0) rollHome()
                        else { returning=true;switch(0) }
                    }
                },modifier=Modifier.graphicsLayer {
                    alpha=if(shownLevel==0) fadeIn(.5f,.94f,drawPos) else 1f
                    translationY=(1-alpha)*6*d
                },shape=androidx.compose.foundation.shape.RoundedCornerShape(22.dp),color=milk,shadowElevation=3.dp) {
                    Text(t[R.string.go_today],color=ink,fontSize=15.sp,letterSpacing=if(t.english)0.sp else 1.sp,
                        fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,
                        modifier=Modifier.paperSurface(160).padding(horizontal=21.dp,vertical=8.dp))
                }
            }
        }
    }
}
