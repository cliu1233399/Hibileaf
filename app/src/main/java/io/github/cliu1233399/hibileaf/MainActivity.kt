package io.github.cliu1233399.hibileaf

import android.media.*
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.*
import java.time.*
import kotlin.math.*

class MainActivity : AppCompatActivity() {
    private val model by lazy { ViewModelProvider(this)[DiaryModel::class.java] }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme=lightColorScheme(primary=moss,onPrimary=milk,secondary=rust,
                surface=milk,background=milk,onSurface=ink,onBackground=ink,surfaceContainerHigh=Color(0xFFFAF3E5),
                secondaryContainer=Color(0xFFE7E1CD),onSecondaryContainer=ink)) {
                Study { Diary(model) }
            }
        }
    }
    override fun onPause() { model.flush();super.onPause() }
}

private fun rustle() {
    runCatching {
        val count=10584
        val random=java.util.Random()
        var last=0.0
        val data=ShortArray(count){ i ->
            val t=i.toDouble()/count
            val noise=random.nextGaussian()
            val value=(noise-last*.73)*sin(PI*t)*sin(PI*t)*750
            last=noise
            value.toInt().toShort()
        }
        val track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(count*2).build()
        try {track.write(data,0,count);track.play();Thread.sleep(350)} finally {track.release()}
    }
}

@Composable private fun Diary(vm:DiaryModel){
    val ctx=LocalContext.current
    val t=journalText()
    val prefs=remember(ctx) { ctx.getSharedPreferences("onboarding",0) }
    var pickedLanguage by rememberSaveable { mutableStateOf(prefs.getBoolean("pickedLanguage",false)) }
    val view=LocalView.current
    val scope=rememberCoroutineScope()
    var today by remember {mutableStateOf(LocalDate.now())}
    LaunchedEffect(Unit){
        while(true) {
            delay(15000)
            val now=LocalDate.now()
            if(now!=today){
                if(vm.selected==today && vm.opened==null) vm.selected=now
                today=now
                vm.book?.let { if(!vm.busy && vm.coverDraft==null)vm.purge(it.expire(System.currentTimeMillis())) }
            }
        }
    }
    val book=vm.book
    val hasDemo=remember { ctx.assets.list("")?.contains("preview_months")==true }
    var demo by rememberSaveable { mutableStateOf(false) }
    fun toggleDemo(){
        vm.selected=today
        vm.level=0
        demo=!demo
    }
    var section by rememberSaveable { mutableStateOf("") }
    val focus=LocalFocusManager.current
    val progress=remember { Animatable(if(vm.opened==null)0f else 1f) }
    val drop=remember { Animatable(0f) }
    var pull by remember {mutableFloatStateOf(0f)}
    var closing by remember {mutableStateOf(false)}
    fun tick(){ if(vm.book?.feedback==true)view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    fun pageSound(){ if(vm.book?.sound==true)scope.launch(Dispatchers.IO){rustle()} }
    fun close(){
        if(closing || vm.busy)return
        closing=true;focus.clearFocus();vm.flush();pageSound()
        scope.launch{
            val amount=pull
            drop.snapTo(amount);pull=0f
            launch { drop.animateTo(0f,tween(390,easing=FastOutSlowInEasing)) }
            progress.animateTo(0f,tween(420,easing=FastOutSlowInEasing))
            vm.opened=null;closing=false;tick()
        }
    }
    fun closeSection() {
        focus.clearFocus(force=true)
        section=""
    }
    BackHandler(vm.busy || section!="" || vm.opened!=null) {
        if(!vm.busy) { if(section!="") closeSection() else close() }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFAF9F1),Color(0xFFF1F1E7))))) {
        val softness=remember { mutableFloatStateOf(0f) }
        Box(Modifier.matchParentSize().graphicsLayer {
            val radius=6.dp.toPx()*softness.floatValue
            if(android.os.Build.VERSION.SDK_INT>=31) {
                renderEffect=if(radius>.1f) BlurEffect(radius,radius,TileMode.Clamp) else null
            } else alpha=1f-softness.floatValue*.65f
        }) { StudyBackdrop() }
        val height=constraints.maxHeight.toFloat()
        if(book!=null) {
            val drawer=remember(book,today,demo,t) {
                if(hasDemo && demo) book.previewMonths(today,t.samples()) else book
            }
            if(book.start==null && !pickedLanguage) {
                LanguagePicker(t.language,firstRun=true) { language ->
                    prefs.edit().putBoolean("pickedLanguage",true).apply()
                    pickedLanguage=true
                    applyLanguage(language)
                }
            } else if(book.start==null) Welcome(today,book.latestStart(today)){vm.change(book.copy(start=it),true)}
            else {
                DiarySections(section) { page ->
                    when(page) {
                        "settings" -> Settings(vm,book,today,demo,if(hasDemo) ::toggleDemo else null,::closeSection)
                        "search" -> Search(drawer,today,vm.selected,book.entries.keys,::closeSection) { date->
                            vm.selected=date;vm.level=0;closeSection()
                        }
                        else -> Column(Modifier.fillMaxSize().safeDrawingPadding().graphicsLayer {
                            alpha=1f-progress.value*.62f;scaleX=1f-progress.value*.055f;scaleY=scaleX
                        }) {
                            Archive(vm,drawer,today,{
                                vm.opened=vm.selected;tick();pageSound()
                                scope.launch {progress.animateTo(1f,tween(550,easing=FastOutSlowInEasing))}
                            },::tick,{section="search"},{section="settings"},softness,vm::editCover)
                        }
                    }
                }
                vm.coverDraft?.let { draft ->
                    CoverEditor(draft,drawer,today,vm.busy,vm::importCoverPhoto,vm::closeCover)
                }
                vm.opened?.let {date->
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val t=progress.value.coerceIn(0f,1f)
                        val drag=pull+drop.value
                        val lift=sin(t*PI).toFloat()
                        val unfurl=((t-.24f)/.76f).coerceIn(0f,1f)
                        scaleX=.77f+.23f*unfurl-drag*.33f;scaleY=.39f+.61f*unfurl-drag*.44f
                        translationY=height*(.072f*(1-t)-lift*.135f)+height*drag*.87f
                        rotationZ=-3.6f*lift+drag*5f
                        alpha=(t*5).coerceAtMost(1f)
                        shadowElevation=(lift+drag).coerceAtLeast(0f)*24.dp.toPx()
                        shape=RoundedCornerShape((15*(1-t+drag)).dp);clip=true
                    }) {
                        val sample=drawer.entries[date]?.takeIf { date !in book.entries }
                        Letter(vm,date,sample,{ if(!closing) pull=(it/height*.86f).coerceIn(0f,.72f) },{
                            if(pull>.14f)close() else scope.launch {
                                drop.snapTo(pull);pull=0f;drop.animateTo(0f,spring(stiffness=370f))
                            }
                        },::close)
                    }
                }
            }
        }
        if(vm.busy) Dialog(onDismissRequest={},properties=DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false)){
            Surface(color=milk,shape=RoundedCornerShape(22.dp)){
                CircularProgressIndicator(Modifier.padding(24.dp).size(30.dp))
            }
        }
        vm.error?.let { problem -> AlertDialog(onDismissRequest={if(book!=null)vm.error=null},title={Text(t[R.string.app_name])},
            text={Text(t[problem])},confirmButton={TextButton(onClick={
                if(book==null) (ctx as? android.app.Activity)?.finish()
                else {vm.error=null;vm.flush()}
            }){ Text(if(book==null)t[R.string.close] else if(!vm.saved)t[R.string.retry_save] else t[R.string.got_it]) }}) }
    }
}

@Composable private fun DiarySections(section:String, page:@Composable (String)->Unit) {
    val navigation=updateTransition(section,label="页面")
    val searchOrigin=TransformOrigin(.81f,.07f)
    Box(Modifier.fillMaxSize()) {
        navigation.AnimatedContent(modifier=Modifier.fillMaxSize(),transitionSpec={
            val enter=fadeIn(tween(240,70)) + when (targetState) {
                "search" -> scaleIn(tween(350),initialScale=.89f,transformOrigin=searchOrigin) +
                    slideInVertically(tween(350)) { -it/24 }
                "settings" -> slideInHorizontally(tween(350)) { it/4 }
                else -> scaleIn(tween(340),initialScale=.95f)
            }
            val exit=fadeOut(tween(165)) + when (initialState) {
                "search" -> scaleOut(tween(245),targetScale=.89f,transformOrigin=searchOrigin) +
                    slideOutVertically(tween(245)) { -it/24 }
                "settings" -> slideOutHorizontally(tween(260)) { it/4 }
                else -> scaleOut(tween(245),targetScale=.95f)
            }
            enter togetherWith exit
        }) { visible -> page(visible) }
        // Keep the outgoing controls from handling a second tap during the crossfade.
        if(navigation.currentState!=navigation.targetState || navigation.isRunning) {
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while(true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

@Composable internal fun Welcome(today:LocalDate,latest:LocalDate,start:(LocalDate)->Unit) {
    val t=journalText()
    val chooseDate=rememberDatePicker(today)
    val lift=remember {Animatable(0f)}
    LaunchedEffect(Unit){lift.animateTo(1f,tween(750))}
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().widthIn(max=430.dp).height(314.dp).graphicsLayer{
            alpha=lift.value;translationY=(1-lift.value)*80f
        }){
            Box(Modifier.size(144.dp,62.dp).background(Color(0xFFB6BD98),RoundedCornerShape(15.dp)),contentAlignment=Alignment.TopCenter){
                Text(t.date(today),Modifier.padding(top=9.dp),fontSize=13.sp,color=ink)
            }
            Box(Modifier.fillMaxSize().padding(top=39.dp).background(Color(0xFFB6BD98),RoundedCornerShape(16.dp)))
            Box(Modifier.fillMaxSize().padding(horizontal=12.dp,vertical=8.dp).padding(top=26.dp)
                .background(milk,RoundedCornerShape(12.dp)))
            Column(Modifier.fillMaxSize().padding(top=53.dp).shadow(6.dp,RoundedCornerShape(5.dp))
                .background(milk).paperSurface(155).padding(25.dp),
                verticalArrangement=Arrangement.Center) {
                Text(t[R.string.app_name],fontSize=30.sp,fontFamily=FontFamily.Serif,letterSpacing=1.sp,color=ink,
                    maxLines=1,autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(15.sp,30.sp))
                Spacer(Modifier.height(16.dp))
                Text(t[R.string.tagline],fontSize=16.sp,color=ink)
                val stock=LocalPaper.current
                Canvas(Modifier.align(Alignment.End).size(95.dp)){stock?.item(drawContext.canvas.nativeCanvas,0,center.x,center.y,size.width)}
            }
        }
        Spacer(Modifier.height(42.dp))
        Text(t[R.string.start_question],color=ink,fontSize=18.sp)
        Text(if(latest==today) t[R.string.start_hint] else t[R.string.start_existing],
            color=faint,fontSize=14.sp,modifier=Modifier.padding(vertical=12.dp))
        Button(onClick={chooseDate(R.string.pick_start,latest,null,latest,start)},modifier=Modifier.fillMaxWidth().height(50.dp)){
            Text(t[R.string.pick_start])
        }
        TextButton(onClick={start(latest)}){Text(if(latest==today) t[R.string.start_today] else t.format(R.string.start_from,t.date(latest)))}
    }
}

@androidx.compose.ui.tooling.preview.Preview(name="Hibileaf",widthDp=390,heightDp=760,showBackground=true,backgroundColor=0xFFF6EFE2)
@Composable private fun ArchivePreview(){
    val date=LocalDate.of(2026,12,14)
    val state=remember { object:ArchiveState {
        override var selected by mutableStateOf(date.minusDays(5))
        override var level by mutableIntStateOf(0)
    } }
    val sample=Journal(start=date.minusYears(2)).save(Entry(date.minusDays(5),journalText()[R.string.tagline],mood=1,sky=0,stamp=0))
    Study { Box(Modifier.fillMaxSize().background(Color(0xFFFAF9F1))) {
        StudyBackdrop()
        Column(Modifier.fillMaxSize()) {
            Archive(state,sample,date,{},{},{},{})
        }
    } }
}

@Composable internal fun ArchiveHeader(level:Float,switch:(Int)->Unit,search:()->Unit,settings:()->Unit) {
    val t=journalText()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact=maxWidth<370.dp
        val tabWidth=if(t.english) (if(compact) 46.dp else 52.dp) else 42.dp
        Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal=if(compact) 5.dp else 11.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Text(t[R.string.app_name],fontFamily=FontFamily.Serif,color=ink,maxLines=1,
                autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(10.sp,22.sp),
                modifier=Modifier.weight(1f).padding(start=4.dp,end=5.dp))
            Box(contentAlignment=Alignment.CenterStart) {
                Box(Modifier.offset(x=tabWidth*level).size(tabWidth,30.dp).clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF878D6A)).paperSurface(39))
                Row {
                    t.levels.forEachIndexed { i,name ->
                        val active=1f-fadeIn(.16f,.7f,abs(level-i))
                        Box(Modifier.size(tabWidth,44.dp).clip(RoundedCornerShape(9.dp))
                            .semantics { selected=active>.5f }.clickable { switch(i) },
                            contentAlignment=Alignment.Center) {
                            Text(name,fontFamily=FontFamily.Serif,maxLines=1,color=lerp(ink,milk,active),
                                autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(10.sp,if(t.english)14.sp else 17.sp),
                                modifier=Modifier.padding(horizontal=2.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.width(if(compact)0.dp else 4.dp))
            IconButton(modifier=Modifier.size(if(compact) 40.dp else 46.dp).semantics { contentDescription=t[R.string.search_entries] },onClick={search()}){
                Canvas(Modifier.size(24.dp)){
                    drawCircle(ink,7.dp.toPx(),Offset(10.dp.toPx(),10.dp.toPx()),style=Stroke(1.7.dp.toPx()))
                    drawLine(ink,Offset(15.dp.toPx(),15.dp.toPx()),Offset(21.dp.toPx(),21.dp.toPx()),1.8.dp.toPx(),StrokeCap.Round)
                }
            }
            IconButton(modifier=Modifier.size(if(compact) 40.dp else 46.dp).semantics { contentDescription=t[R.string.settings] },onClick={settings()}){
                Canvas(Modifier.size(23.dp)) {
                    val path=androidx.compose.ui.graphics.Path()
                    repeat(8){ i->
                        for(j in 0..3){
                            val angle=(i*45f+j*11.25f-5.625f)*PI/180
                            val radius=(if(j<2)10.2f else 8f).dp.toPx()
                            val x=center.x+cos(angle).toFloat()*radius
                            val y=center.y+sin(angle).toFloat()*radius
                            if(i==0 && j==0)path.moveTo(x,y) else path.lineTo(x,y)
                        }
                    }
                    path.close()
                    drawPath(path,ink,style=Stroke(1.35.dp.toPx(),join=StrokeJoin.Round))
                    drawCircle(ink,3.2.dp.toPx(),style=Stroke(1.4.dp.toPx()))

                }
            }
        }
    }
}
