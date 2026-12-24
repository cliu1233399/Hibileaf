package io.github.cliu1233399.hibileaf

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.GetContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

// Held by the activity's model across rotation and trips to the system image picker.
internal class CoverDraft(val period: CoverPeriod, val original: Cover) {
    var cover by mutableStateOf(original)
    var imports by mutableStateOf(emptyList<String>())
    val full get() = cover.photos.orEmpty().size >= period.limit

    fun toggle(name: String) {
        val current = cover.photos.orEmpty()
        val next = when {
            name in current -> current - name
            full -> return
            else -> current + name
        }
        cover = cover.copy(photos = next)
    }
}

@Composable
internal fun CoverEditor(
    draft: CoverDraft, book: Journal, today: LocalDate, busy: Boolean,
    importPhoto: (Uri) -> Unit, close: (Boolean) -> Unit
) {
    val period = draft.period
    val t = journalText()
    val entries = remember(book.entries,period,today) {
        book.entries.values.filter { it.written && it.date <= today && period.contains(it.date) }
            .sortedByDescending { it.date }
    }
    val automatic = remember(entries,period) { summarize(entries,period.level) }
    val pictures = remember(entries,draft.imports,draft.original,t) {
        buildMap {
            draft.imports.asReversed().forEach { put(it, t[R.string.gallery]) }
            draft.original.photos.orEmpty().forEach { put(it, t[R.string.gallery]) }
            for (entry in entries) for (name in entry.photoNames()) {
                put(name, t.shortDate(entry.date))
            }
        }
    }
    val picker = rememberLauncherForActivityResult(GetContent()) { uri -> uri?.let(importPhoto) }
    val cover = draft.cover
    val selected = cover.photos
    val manual = selected != null
    val grid = rememberLazyGridState()
    Dialog(onDismissRequest = { close(false) }, properties = DialogProperties(
        usePlatformDefaultWidth = false, dismissOnBackPress = !busy, dismissOnClickOutside = false
    )) {
        val focus = LocalFocusManager.current
        Surface(
            Modifier.padding(14.dp).widthIn(max = 438.dp).fillMaxWidth().heightIn(max = 660.dp),
            shape = RoundedCornerShape(21.dp), color = milk, border = BorderStroke(1.dp, Color(0xFFE3D9C4))
        ) {
            Column(Modifier.paperSurface(130).padding(horizontal = 19.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.format(R.string.cover_heading,t.period(period)), Modifier.weight(1f), color = ink,
                        fontSize = 19.sp, fontFamily = FontFamily.Serif)
                    TextButton(onClick = { focus.clearFocus(); draft.cover = Cover() }, enabled = cover != Cover()) {
                        Text(t[R.string.reset_cover])
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3), state = grid, modifier = Modifier.weight(1f, fill = false),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            OutlinedTextField(
                                value = cover.title, onValueChange = { text ->
                                    val line = text.replace('\n',' ').replace('\r',' ')
                                    if (line.length <= 80) draft.cover = draft.cover.copy(title = line)
                                },
                                label = { Text(t[if (period.annual) R.string.year_title else R.string.month_title]) },
                                placeholder = {
                                    Text(automatic.line.ifBlank { if (period.annual) t[R.string.year_caption] else t[R.string.month_caption] },
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                singleLine = true, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()
                            )
                            Hint(t[R.string.title_hint])
                            HorizontalDivider(Modifier.padding(vertical = 13.dp), color = faint.copy(alpha = .20f))
                            Text(t[R.string.cover_photos], color = ink, fontSize = 17.sp, fontFamily = FontFamily.Serif)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(!manual, {
                                    focus.clearFocus()
                                    draft.cover = draft.cover.copy(photos = null)
                                }, { Text(t[R.string.auto_photos]) })
                                FilterChip(manual, {
                                    focus.clearFocus()
                                    if (!manual) draft.cover = draft.cover.copy(photos = emptyList())
                                }, { Text(t[R.string.manual_photos]) })
                            }
                            if (!manual) {
                                Hint(if (period.annual) t[R.string.auto_year]
                                    else t[R.string.auto_month])
                                if (automatic.photos.isEmpty()) Hint(t[R.string.no_auto_photos])
                                else Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    automatic.photos.forEachIndexed { i,name ->
                                        CoverImage(name, t.format(R.string.auto_photo_number,i + 1), Modifier.weight(1f).aspectRatio(1f))
                                    }
                                    repeat(period.limit - automatic.photos.size) { Spacer(Modifier.weight(1f)) }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.format(R.string.photo_count,selected.orEmpty().size,period.limit), Modifier.weight(1f),
                                        fontSize = 14.sp, color = moss)
                                    TextButton(enabled = !draft.full && !busy, onClick = {
                                        focus.clearFocus()
                                        picker.launch("image/*")
                                    }) { Text(t[R.string.add_gallery]) }
                                }
                                Hint(if (pictures.isEmpty()) t[R.string.no_photos]
                                    else t[R.string.pick_photos_help])
                            }
                        }
                    }
                    if (manual) items(pictures.keys.toList(), key = { it }) { name ->
                        val number = selected.orEmpty().indexOf(name) + 1
                        val label = pictures.getValue(name)
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                            .semantics(mergeDescendants = true) {
                                this.selected = number > 0
                                stateDescription = if (number > 0) t.format(R.string.selected_number,number) else t[R.string.photo_not_selected]
                            }
                            .clickable(enabled = number > 0 || !draft.full) { focus.clearFocus(); draft.toggle(name) }) {
                            CoverImage(name, t.format(R.string.photo_label,label), Modifier.fillMaxSize())
                            Text(label, fontSize = 11.sp, color = Color.White, modifier = Modifier
                                .align(Alignment.BottomStart).background(Color.Black.copy(alpha = .56f),
                                    RoundedCornerShape(topEnd = 9.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                            if (number > 0) {
                                Box(Modifier.matchParentSize().border(3.dp, moss, RoundedCornerShape(10.dp)))
                                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp)
                                    .background(moss,CircleShape), contentAlignment = Alignment.Center) {
                                    Text(number.toString(), color = milk, fontSize = 13.sp)
                                }
                            } else if (draft.full) Box(Modifier.matchParentSize().background(milk.copy(alpha = .55f)))
                        }
                    }
                }
                HorizontalDivider(color = faint.copy(alpha = .2f))
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = !busy, onClick = { close(false) }) { Text(t[R.string.cancel], color = faint) }
                    Spacer(Modifier.weight(1f))
                    Button(enabled = !busy, onClick = { close(true) }) { Text(t[R.string.save_cover]) }
                }
            }
        }
    }
}

@Composable private fun Hint(text: String) {
    Text(text, Modifier.padding(top = 4.dp), fontSize = 13.sp, color = faint, lineHeight = 20.sp)
}

@Composable private fun CoverImage(name: String, label: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { loadPhoto(ctx.media(name), 260) }
    }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(faint.copy(alpha = .12f))
        .semantics { contentDescription = label }) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
    }
}
