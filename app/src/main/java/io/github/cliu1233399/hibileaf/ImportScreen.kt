package io.github.cliu1233399.hibileaf

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate

// Keep private text in the ViewModel only, never in saved instance state.
internal class ImportSession {
    var batch by mutableStateOf<DiaryBatch?>(null)
        private set
    var dates by mutableStateOf(emptyMap<Int, LocalDate>())
        private set
    var choices by mutableStateOf(emptyMap<Int, Boolean>())
        private set

    fun show(data: DiaryBatch, journal: Journal, today: LocalDate) {
        dates = emptyMap()
        choices = emptyMap()
        batch = data
        update(journal, today)
    }

    fun changeDate(index: Int, date: LocalDate, journal: Journal, today: LocalDate) {
        dates = dates + (index to date)
        choices = choices - index
        update(journal, today)
    }

    fun toggle(index: Int, checked: Boolean, journal: Journal, today: LocalDate) {
        choices = choices + (index to checked)
        update(journal, today)
    }

    // A skipped duplicate must not silently become selected if the first row is deselected.
    private fun update(journal: Journal, today: LocalDate) {
        val rows = requireNotNull(batch).preview(journal, today, dates, choices)
        choices = choices.toMutableMap().apply {
            rows.forEachIndexed { i, row -> if (row.decision == ImportDecision.SKIP) put(i, false) }
        }
    }
}

private fun Context.documentName(uri: Uri): String? = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull()

internal fun Context.readDiaries(uris: List<Uri>, fallback: LocalDate): DiaryBatch =
    parseDiaryFiles(uris, fallback, ::documentName) { uri ->
        require(uri.scheme == "content")
        requireNotNull(contentResolver.openInputStream(uri))
    }

@Composable
internal fun ImportDiary(vm: DiaryModel, session: ImportSession, book: Journal, today: LocalDate) {
    val t = journalText()
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val close = { if (!vm.busy) vm.importSession = null }
    fun load(action: () -> DiaryBatch) {
        vm.work(R.string.import_error, action) { batch ->
            if (session === vm.importSession) session.show(batch, requireNotNull(vm.book), today)
        }
    }
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) load { app.readDiaries(uris, today) }
    }
    val data = session.batch
    if (data == null) {
        ImportSource(close, {
            try {
                // Android providers disagree on MIME types for Markdown, JSON and ZIP.
                picker.launch(arrayOf("*/*"))
            } catch (_: android.content.ActivityNotFoundException) {
                vm.error = R.string.import_error
            }
        }, {
            // Explicit tap only. Do not dereference clipboard URIs or read it on startup.
            val text = runCatching {
                val clip = app.getSystemService(ClipboardManager::class.java)?.primaryClip
                clip?.getItemAt(0)?.text?.toString()
            }.getOrNull()
            if (text.isNullOrBlank()) vm.error = R.string.import_empty_clip
            else load { parseDiaryFile(text.byteInputStream(), null, today) }
        })
    } else {
        Dialog(onDismissRequest = close, properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )) {
            ImportPreview(session, data, book, today, close) { rows ->
                // No writes in the parser or preview. Serialize this commit after pending edits.
                if (vm.busy || vm.book !== book || vm.importSession !== session) return@ImportPreview
                val selected = rows.filter { it.decision != ImportDecision.SKIP }
                if (selected.isEmpty()) return@ImportPreview
                val next = book.importRows(rows, today)
                val notice = t.format(R.string.import_success, selected.size)
                vm.purge(next) {
                    vm.selected = selected.maxOf { it.draft.date }
                    vm.level = 0
                    vm.importSession = null
                    Toast.makeText(app, notice, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
internal fun ImportSource(cancel: () -> Unit, files: () -> Unit, paste: () -> Unit) {
    val t = journalText()
    AlertDialog(onDismissRequest = cancel,
        title = { Text(t[R.string.import_diary], fontFamily = FontFamily.Serif) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(t[R.string.import_intro], color = ink)
                Spacer(Modifier.height(18.dp))
                Button(files, Modifier.fillMaxWidth()) { Text(t[R.string.import_files]) }
                OutlinedButton(paste, Modifier.fillMaxWidth()) { Text(t[R.string.import_clip]) }
                Spacer(Modifier.height(10.dp))
                Text(t[R.string.import_limits], fontSize = 13.sp, lineHeight = 20.sp, color = faint)
            }
        }, confirmButton = { TextButton(cancel) { Text(t[R.string.cancel]) } })
}

@Composable
internal fun ImportPreview(
    session: ImportSession, data: DiaryBatch, book: Journal, today: LocalDate,
    cancel: () -> Unit, confirm: (List<ImportRow>) -> Unit
) {
    val t = journalText()
    val chooseDate = rememberDatePicker(today, book)
    val rows = remember(data, book, today, session.dates, session.choices) {
        data.preview(book, today, session.dates, session.choices)
    }
    val add = rows.count { it.decision == ImportDecision.CREATE }
    val append = rows.count { it.decision == ImportDecision.APPEND }
    val count = add + append
    var full by remember { mutableStateOf<DiaryDraft?>(null) }

    Column(Modifier.fillMaxSize().background(milk).safeDrawingPadding().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t[R.string.import_preview], Modifier.weight(1f), color = ink, fontSize = 22.sp, fontFamily = FontFamily.Serif)
            TextButton(cancel) { Text(t[R.string.cancel]) }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(t[R.string.import_explain], color = faint, fontSize = 14.sp, lineHeight = 21.sp)
                if (data.skipped + data.attachments > 0) {
                    Text(t.format(R.string.import_ignored, data.attachments, data.skipped),
                        Modifier.padding(top = 6.dp), fontSize = 14.sp, color = rust)
                }
            }
            itemsIndexed(rows) { index, row ->
                val draft = row.draft
                val date = t.date(draft.date)
                val status = when {
                    row.future -> R.string.import_future
                    row.decision == ImportDecision.APPEND -> R.string.import_append
                    row.conflict -> R.string.import_conflict
                    row.decision == ImportDecision.SKIP -> R.string.import_skip
                    else -> R.string.import_new
                }
                val label = date + " " + t[status]
                Surface(shape = RoundedCornerShape(15.dp), color = moss.copy(alpha = .065f)) {
                    Column(Modifier.padding(start = 14.dp, end = 8.dp, bottom = 13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({
                                chooseDate(R.string.import_date, draft.date, null, today) { picked ->
                                    session.changeDate(index, picked, book, today)
                                }
                            }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                                Text(date + "  ›", Modifier.fillMaxWidth(), color = moss, fontSize = 16.sp)
                            }
                            Checkbox(row.decision != ImportDecision.SKIP,
                                { session.toggle(index, it, book, today) },
                                Modifier.semantics { contentDescription = label }, enabled = !row.future)
                        }
                        Text(t[status], color = if (row.conflict || row.future) rust else moss, fontSize = 13.sp)
                        if (draft.inferred) Text(t[R.string.import_undated], fontSize = 13.sp, color = rust)
                        val excerpt = remember(draft) { draft.text.take(400) }
                        Text(excerpt, Modifier.fillMaxWidth().clickable { full = draft }.padding(top = 7.dp, end = 6.dp),
                            color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 16.sp, lineHeight = 23.sp)
                    }
                }
            }
        }
        HorizontalDivider(color = faint.copy(alpha = .18f))
        Text(t.format(R.string.import_summary, add, append, rows.size - count),
            Modifier.padding(vertical = 7.dp), fontSize = 14.sp, color = ink)
        Button({ confirm(rows) }, Modifier.fillMaxWidth().padding(bottom = 10.dp), enabled = count > 0) {
            Text(t.format(R.string.import_confirm, count))
        }
    }
    full?.let { draft ->
        AlertDialog(onDismissRequest = { full = null }, title = { Text(t.date(draft.date)) },
            text = {
                val chunks = remember(draft) { draft.text.chunked(1000) }
                LazyColumn { items(chunks.size) { Text(chunks[it], color = ink) } }
            }, confirmButton = { TextButton({ full = null }) { Text(t[R.string.close]) } })
    }
}
