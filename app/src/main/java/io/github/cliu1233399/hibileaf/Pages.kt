package io.github.cliu1233399.hibileaf

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.LocalDate

@Composable private fun Heading(name:String,back:()->Unit) {
    val t=journalText()
    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        TextButton(onClick=back){Text(t[R.string.back])}
        Text(name,Modifier.padding(start=10.dp),fontFamily=FontFamily.Serif,fontSize=22.sp,color=ink)
    }
}

@Composable fun Search(book:Journal,today:LocalDate,initial:LocalDate,personal:Set<LocalDate>,back:()->Unit,select:(LocalDate)->Unit) {
    val t=journalText()
    val chooseDate=rememberDatePicker(today,book)
    var q by remember {mutableStateOf("")}
    var mood by remember {mutableIntStateOf(-1)}
    var sky by remember {mutableIntStateOf(-1)}
    var photos by remember {mutableStateOf(false)}
    var picker by remember {mutableIntStateOf(0)}
    val matches=remember(q,mood,sky,photos,book,today) {
        book.entries.values.filter {
            it.written && it.date<=today && (it.body.contains(q.trim(),true) || it.caption.contains(q.trim(),true)) &&
                (mood<0 || it.mood==mood) && (sky<0 || it.sky==sky) && (!photos || it.items.any{a->a.photo!=""})
        }.sortedByDescending { it.date }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=17.dp)) {
        Heading(t[R.string.search_title],back)
        OutlinedTextField(q,{q=it},placeholder={Text(t[R.string.search_hint])},modifier=Modifier.fillMaxWidth(),singleLine=true,
            shape=RoundedCornerShape(15.dp),colors=OutlinedTextFieldDefaults.colors(
                focusedBorderColor=moss.copy(alpha=.7f),unfocusedBorderColor=faint.copy(alpha=.36f),
                focusedContainerColor=milk.copy(alpha=.58f),unfocusedContainerColor=milk.copy(alpha=.42f)))
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            FilterChip(false,{chooseDate(R.string.jump_date,initial,book.first(today),today,select)},{Text(t[R.string.jump_date])})
            FilterChip(mood>=0,{picker=R.string.mood},{Text(t.moods.getOrNull(mood) ?: t[R.string.mood])})
            FilterChip(sky>=0,{picker=R.string.weather},{Text(t.skies.getOrNull(sky) ?: t[R.string.weather])})
            FilterChip(photos,{photos=!photos},{Text(t[R.string.has_photo])})
        }
        Text(if(matches.isEmpty()) t[R.string.no_results] else t.entryCount(matches.size),
            color=faint,modifier=Modifier.padding(vertical=14.dp))
        LazyColumn {
            items(matches,key={it.date.toEpochDay()}){e->
                Row(Modifier.fillMaxWidth().clickable{select(e.date)}.padding(vertical=16.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Mark(2,e.seal,42)
                    Column(Modifier.padding(start=12.dp).weight(1f)){
                        Text(t.date(e.date)+"   "+t.weekday(e.date,compact=true)+(if(e.date !in personal)"   ·   "+t[R.string.sample] else ""),fontSize=13.sp,color=faint)
                        Text(e.preview.ifBlank { t[R.string.memory] },fontSize=17.sp,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    if(e.mood>=0)Mark(0,e.mood)
                }
                HorizontalDivider(color=faint.copy(alpha=.17f))
            }
        }
    }
    if(picker==R.string.mood) Options(t[picker],t.moods,0,mood,{picker=0}){mood=it}
    if(picker==R.string.weather) Options(t[picker],t.skies,1,sky,{picker=0}){sky=it}
}

@Composable private fun Action(title:String,note:String,checked:Boolean?=null,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=click).padding(vertical=17.dp,horizontal=5.dp),
        verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f).padding(end=10.dp)){
            Text(title,fontSize=17.sp,color=ink)
            if(note!="")Text(note,color=faint,fontSize=13.sp,lineHeight=20.sp,modifier=Modifier.padding(top=4.dp))
        }
        if(checked==null)Text("›",fontSize=24.sp,color=faint) else Switch(checked,{click()})
    }
    HorizontalDivider(color=faint.copy(alpha=.16f))
}

@Composable fun Settings(vm:DiaryModel,book:Journal,today:LocalDate,demo:Boolean,onToggleTrial:(()->Unit)?,back:()->Unit) {
    val ctx=LocalContext.current
    val t=journalText()
    val name=t[R.string.app_name]
    val chooseDate=rememberDatePicker(today,book)
    var modal by remember {mutableIntStateOf(0)}
    var password by remember {mutableStateOf("")}
    var repeat by remember {mutableStateOf("")}
    val earliest=remember(book,today){book.first(today)}
    var lower by remember(earliest,today) {mutableStateOf(earliest)}
    var upper by remember(earliest,today) {mutableStateOf(today)}
    var trash by remember {mutableStateOf<Removed?>(null)}
    fun say(s:String) = Toast.makeText(ctx,s,Toast.LENGTH_LONG).show()
    val backup=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) {uri->
        val pass=vm.pendingPassword;vm.pendingPassword=null
        if(pass==null){say(t[R.string.select_again]);return@rememberLauncherForActivityResult}
        if(uri!=null)vm.work(R.string.error_backup,{ctx.exportBook(book,uri,pass)}){say(t[R.string.saved_backup])}
    }
    val restore=rememberLauncherForActivityResult(OpenDocument()){uri->
        val pass=vm.pendingPassword;vm.pendingPassword=null
        if(pass==null){say(t[R.string.select_again]);return@rememberLauncherForActivityResult}
        if(uri!=null) {
            vm.flush()
            vm.work(R.string.error_restore,{ctx.restoreBook(book,uri,pass)}) { (next,n)->
                vm.change(next,true)
                say(if(n==0)t[R.string.restored] else t.format(R.string.restored_conflicts,n))
            }
        }
    }
    val pdf=rememberLauncherForActivityResult(CreateDocument("application/pdf")){uri->
        val range=vm.pdfRange;vm.pdfRange=null
        if(range==null){say(t[R.string.select_dates_again]);return@rememberLauncherForActivityResult}
        if(uri!=null) vm.work(R.string.error_pdf,{
            ctx.exportPdf(book,range.first,range.second,uri)
        }){say(t[R.string.saved_pdf])}
    }
    val dismiss={modal=0;password="";repeat=""}
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=21.dp)) {
        Heading(t[R.string.settings],back)
        Column(Modifier.verticalScroll(rememberScrollState())){
            Action(t[R.string.language],t.language.nativeName) { modal=R.string.language }
            if(onToggleTrial!=null) Action(t[R.string.demo],t[R.string.demo_note],demo){onToggleTrial();back()}
            Action(t[R.string.archive_start],t.date(earliest)) {
                chooseDate(R.string.archive_start,earliest,null,book.latestStart(today)) {
                    vm.selected=vm.selected.coerceAtLeast(it)
                    vm.change(book.copy(start=it),true)
                }
            }
            Action(t[R.string.haptic],t[R.string.haptic_note],book.feedback){vm.change(book.copy(feedback=!book.feedback))}
            Action(t[R.string.paper_sound],t[R.string.paper_sound_note],book.sound){vm.change(book.copy(sound=!book.sound))}
            Action(t[R.string.import_diary],t[R.string.import_hint]){vm.importSession=ImportSession()}
            Action(t[R.string.backup],t[R.string.backup_note]){modal=R.string.backup}
            Action(t[R.string.restore_backup],t[R.string.restore_note]){modal=R.string.restore_backup}
            Action(t[R.string.export_pdf],t[R.string.export_note]){modal=R.string.pdf_album}
            Action(t[R.string.trash],t.format(R.string.trash_note,book.trash.size)){modal=R.string.trash}
            Spacer(Modifier.height(18.dp))
            Text(t[R.string.browsing],color=ink)
            Text(t[R.string.browsing_note],color=faint,fontSize=14.sp,modifier=Modifier.padding(vertical=8.dp))
            Text(t[R.string.cover_tip],color=faint,fontSize=14.sp)
            Spacer(Modifier.height(18.dp))
            Action(t[R.string.share],t[R.string.share_options]){modal=R.string.share}
            Action(t[R.string.support],t[R.string.support_note]){modal=R.string.support}
            Text(t.format(R.string.storage_note,name,BuildConfig.VERSION_NAME),color=faint,fontSize=13.sp,modifier=Modifier.padding(vertical=20.dp))
        }
    }
    if(modal==R.string.language) LanguagePicker(t.language,firstRun=false,cancel=dismiss) { language ->
        dismiss()
        applyLanguage(language)
    }
    vm.importSession?.let { ImportDiary(vm, it, book, today) }
    if(modal==R.string.share) ShareWithFriends(dismiss)
    if(modal==R.string.support) SupportAuthor(dismiss)
    if(modal==R.string.backup || modal==R.string.restore_backup) {
        val writing=modal==R.string.backup
        AlertDialog(onDismissRequest=dismiss,title={Text(t[modal])},text={
            Column(Modifier.verticalScroll(rememberScrollState())){
                Text(if(writing)t[R.string.backup_password_note]
                    else t[R.string.restore_password_note])
                OutlinedTextField(password,{password=it},label={Text(t[R.string.backup_password])},
                    singleLine=true,visualTransformation=PasswordVisualTransformation(),
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
                if(writing && password!="")OutlinedTextField(repeat,{repeat=it},label={Text(t[R.string.repeat_password])},
                    singleLine=true,visualTransformation=PasswordVisualTransformation(),
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            }
        },confirmButton={TextButton(enabled=!writing || password=="" || password==repeat,onClick={
            vm.pendingPassword=password;dismiss()
            if(writing)backup.launch("$name-$today.riji") else restore.launch(arrayOf("*/*"))
        }){Text(if(writing)t[R.string.save_to] else t[R.string.select_backup])}},dismissButton={TextButton(onClick=dismiss){Text(t[R.string.cancel])}})
    }
    if(modal==R.string.pdf_album){
        val count=book.entries.values.count {it.written && it.date in lower..upper}
        AlertDialog(onDismissRequest=dismiss,title={Text(t[R.string.pdf_album])},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val pickRangeDate=rememberDatePicker(today,book)
                Action(t[R.string.from_date],t.date(lower)){pickRangeDate(R.string.album_start,lower,earliest,upper){lower=it}}
                Action(t[R.string.to_date],t.date(upper)){pickRangeDate(R.string.album_end,upper,lower,today){upper=it}}
                Text(t.format(R.string.pdf_details,count),modifier=Modifier.padding(top=16.dp))
            }
        },confirmButton={TextButton(enabled=count>0,onClick={vm.pdfRange=lower to upper;dismiss();pdf.launch("$name-$lower-$upper.pdf")}){Text(t[R.string.export_file])}},
            dismissButton={TextButton(onClick=dismiss){Text(t[R.string.cancel])}})
    }
    if(modal==R.string.trash){
        AlertDialog(onDismissRequest=dismiss,title={Text(t[R.string.trash])},text={
            if(book.trash.isEmpty()) Text(t[R.string.empty_trash]) else LazyColumn(Modifier.heightIn(max=420.dp)){
                items(book.trash){r->
                    Text(t.date(r.entry.date),color=rust)
                    Text(r.entry.preview.ifBlank { t[R.string.untitled_entry] },maxLines=2,overflow=TextOverflow.Ellipsis)
                    Row {
                        TextButton(onClick={trash=r;modal=R.string.restore}){Text(t[R.string.restore])}
                        TextButton(onClick={trash=r;modal=R.string.delete}){Text(t[R.string.delete])}
                    }
                }
            }
        },confirmButton={TextButton(onClick=dismiss){Text(t[R.string.close])}})
    }
    trash?.let { r->
        if(modal==R.string.restore) Confirm(t[R.string.restore_prompt],if(r.entry.date in book.entries)t[R.string.restore_conflict] else t.date(r.entry.date),
            t[R.string.restore],{modal=R.string.trash}){
            val base=book.copy(trash=book.trash-r).remove(r.entry.date,System.currentTimeMillis())
            vm.change(base.save(r.entry),true)
        }
        if(modal==R.string.delete) Confirm(t[R.string.delete_prompt],t[R.string.delete_note],t[R.string.delete],{modal=R.string.trash}){
            vm.purge(book.copy(trash=book.trash-r))
        }
    }
}
