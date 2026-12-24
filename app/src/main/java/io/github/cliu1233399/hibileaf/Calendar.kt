package io.github.cliu1233399.hibileaf

import android.graphics.Paint
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.YearMonth

/** All entry points use inclusive local dates, with no conversion through midnight or time zones. */
data class DateRange(val first: LocalDate, val last: LocalDate) {
    fun includes(month: YearMonth) = month.atDay(1) <= last && month.atEndOfMonth() >= first
    fun pick(month: YearMonth, day: Int): LocalDate {
        require(includes(month))
        return month.atDay(day.coerceIn(1, month.lengthOfMonth())).coerceIn(first, last)
    }
}

fun YearMonth.calendarDays(): List<LocalDate?> {
    val offset = atDay(1).dayOfWeek.value - 1
    val cells = ((offset + lengthOfMonth() + 6) / 7) * 7
    return List(cells) { i ->
        val day = i - offset + 1
        if (day in 1..lengthOfMonth()) atDay(day) else null
    }
}

private data class DateRequest(
    @param:androidx.annotation.StringRes val title: Int, val initial: LocalDate, val range: DateRange, val accept: (LocalDate) -> Unit
)

internal typealias PickDate = (Int, LocalDate, LocalDate?, LocalDate, (LocalDate) -> Unit) -> Unit

@Composable
internal fun rememberDatePicker(today: LocalDate, journal: Journal? = null): PickDate {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var request by remember { mutableStateOf<DateRequest?>(null) }
    request?.let { r ->
        val marked = remember(journal) { journal?.entries?.filterValues { it.written }?.keys.orEmpty() }
        Dialog(onDismissRequest = { request = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            CalendarSheet(r.title, r.initial, r.range, today, marked, { request = null }) {
                request = null
                r.accept(it)
            }
        }
    }
    return { label, initial, min, max, done ->
        focus.clearFocus(force = true)
        keyboard?.hide()
        val start = min ?: LocalDate.of(minOf(1900, initial.year, max.year), 1, 1)
        request = DateRequest(label, initial.coerceIn(start, max), DateRange(start, max), done)
    }
}

private enum class CalendarPage { DAYS, MONTHS, YEARS }

@Composable
internal fun CalendarSheet(
    @androidx.annotation.StringRes title: Int, initial: LocalDate, range: DateRange, today: LocalDate, marked: Set<LocalDate>,
    cancel: () -> Unit, confirm: (LocalDate) -> Unit
) {
    var date by remember(initial) { mutableStateOf(initial) }
    // Preserve the requested day when passing through shorter months, e.g. Jan 31 → Feb 28 → Mar 31.
    var preferred by remember(initial) { mutableIntStateOf(initial.dayOfMonth) }
    var page by remember { mutableStateOf(CalendarPage.DAYS) }
    var year by remember { mutableIntStateOf(date.year) }
    val month = YearMonth.from(date)
    val block = year - year % 12
    fun selectDay(day: LocalDate) {
        date = day
        year = day.year
        preferred = day.dayOfMonth
        page = CalendarPage.DAYS
    }
    fun selectMonth(value: YearMonth) {
        date = range.pick(value, preferred)
        year = date.year
        page = CalendarPage.DAYS
    }
    fun canStep(step: Int) = when (page) {
        CalendarPage.DAYS -> range.includes(month.plusMonths(step.toLong()))
        CalendarPage.MONTHS -> year + step in range.first.year..range.last.year
        CalendarPage.YEARS -> if (step < 0) block > range.first.year else block + 12 <= range.last.year
    }
    fun stepBy(step: Int) {
        if (!canStep(step)) return
        when (page) {
            CalendarPage.DAYS -> selectMonth(month.plusMonths(step.toLong()))
            CalendarPage.MONTHS -> year += step
            CalendarPage.YEARS -> year = (block + step * 12).coerceIn(range.first.year, range.last.year)
        }
    }
    val t = journalText()
    val (previous,next) = when (page) {
        CalendarPage.DAYS -> R.string.prev_month to R.string.next_month
        CalendarPage.MONTHS -> R.string.prev_year to R.string.next_year
        CalendarPage.YEARS -> R.string.prev_years to R.string.next_years
    }
    val rule = faint.copy(alpha = .23f)
    Surface(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 372.dp).fillMaxWidth(),
        color = Color(0xFFFBF6EB), shape = RoundedCornerShape(19.dp),
        border = BorderStroke(1.dp, Color(0xFFE3D9C4))
    ) {
        Column(Modifier.paperSurface(130).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            CalendarHeading(t[title], date, today)
            HorizontalDivider(color = rule)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                PageArrow(-1, t[previous], canStep(-1)) { stepBy(-1) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (page == CalendarPage.YEARS) {
                        Text("$block – ${block + 11}", color = ink, fontFamily = FontFamily.Serif, fontSize = 20.sp)
                    } else {
                        PeriodButton(t.year(year), t[R.string.select_year]) { page = CalendarPage.YEARS }
                        if (page == CalendarPage.DAYS) {
                            PeriodButton(t.month(month.monthValue), t[R.string.select_month]) { page = CalendarPage.MONTHS }
                        }
                    }
                }
                PageArrow(1, t[next], canStep(1)) { stepBy(1) }
            }
            // Keep the header and actions still even as the number of weeks changes.
            Box(Modifier.fillMaxWidth().height(294.dp).pointerInput(page, month, year) {
                var amount = 0f
                detectHorizontalDragGestures(
                    onDragStart = { amount = 0f },
                    onHorizontalDrag = { change, dx -> change.consume(); amount += dx },
                    onDragEnd = {
                        if (amount < -36.dp.toPx()) stepBy(1)
                        if (amount > 36.dp.toPx()) stepBy(-1)
                    }
                )
            }) {
                when (page) {
                    CalendarPage.DAYS -> Crossfade(month, modifier = Modifier.fillMaxSize(), animationSpec = tween(170), label = "翻月") { showing ->
                        DayGrid(showing, date, today, marked, range, ::selectDay)
                    }
                    CalendarPage.MONTHS -> PeriodGrid(
                        1, { t.month(it) }, { range.includes(YearMonth.of(year, it)) },
                        { year == date.year && it == date.monthValue }
                    ) { selectMonth(YearMonth.of(year, it)) }
                    CalendarPage.YEARS -> PeriodGrid(
                        block, { it.toString() }, { it in range.first.year..range.last.year }, { it == date.year }
                    ) { year = it; page = CalendarPage.MONTHS }
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = rule)
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != CalendarPage.DAYS) {
                    TextButton(onClick = { selectDay(date) }) { Text(t[R.string.back_calendar], color = moss) }
                } else {
                    if (today in range.first..range.last) {
                        TextButton(onClick = { selectDay(today) }, contentPadding = PaddingValues(horizontal=4.dp)) { Text(t[R.string.today], color = moss) }
                    }
                    if (marked.isNotEmpty()) {
                        Box(Modifier.size(5.dp).background(rust, CircleShape))
                        Text(t[R.string.has_entry], color = faint, fontSize = 11.sp, modifier = Modifier.padding(start=3.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = cancel, contentPadding = PaddingValues(horizontal=6.dp)) { Text(t[R.string.cancel], color = faint) }
                if (page == CalendarPage.DAYS) {
                    Button(onClick = { confirm(date) }, colors = ButtonDefaults.buttonColors(containerColor = moss),
                        contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Text(if (title == R.string.jump_date) t[R.string.jump] else t[R.string.ok], color = milk)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarHeading(title: String, date: LocalDate, today: LocalDate) {
    val t = journalText()
    val stock = LocalPaper.current
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.toArgb() } }
    Row(Modifier.fillMaxWidth().padding(start = 7.dp, top = 13.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(73.dp, 49.dp).semantics { contentDescription = t.date(date) }) {
            FolioNumbers.draw(drawContext.canvas.nativeCanvas, date.dayOfMonth.toString().padStart(2,'0'),
                0f, 0f, size.width, size.height, paint)
        }
        VerticalDivider(Modifier.padding(horizontal = 14.dp).height(43.dp), color = faint.copy(alpha = .28f))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = faint, fontFamily = FontFamily.Serif)
            Text(t.weekday(date,today,compact=true),
                fontSize = 17.sp, color = ink, fontFamily = FontFamily.Serif)
        }
        Canvas(Modifier.size(68.dp)) {
            stock?.item(drawContext.canvas.nativeCanvas, 0, center.x, center.y, size.width)
        }
    }
}

@Composable
private fun PageArrow(direction: Int, label: String, enabled: Boolean, click: () -> Unit) {
    IconButton(onClick = click, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        Canvas(Modifier.size(18.dp)) {
            val a = center + Offset(3.dp.toPx() * direction, 0f)
            val x = -6.dp.toPx() * direction
            for (sign in listOf(-1, 1)) drawLine(if (enabled) moss else faint.copy(alpha = .22f),
                a, a + Offset(x, sign * 6.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun PeriodButton(label: String, hint: String, click: () -> Unit) {
    Row(Modifier.clip(CircleShape).clickable(onClickLabel = hint, onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ink, fontFamily = FontFamily.Serif, fontSize = 18.sp)
        Canvas(Modifier.padding(start = 6.dp).size(9.dp, 5.dp)) {
            val tip = Offset(center.x, size.height)
            drawLine(moss, Offset.Zero, tip, 1.2.dp.toPx(), StrokeCap.Round)
            drawLine(moss, Offset(size.width, 0f), tip, 1.2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun PeriodGrid(
    start: Int, label: (Int) -> String, enabled: (Int) -> Boolean, selected: (Int) -> Boolean, click: (Int) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        repeat(4) { row ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                repeat(3) { col ->
                    val n = start + row * 3 + col
                    val active = selected(n)
                    val allowed = enabled(n)
                    Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 6.dp, vertical = 10.dp).clip(RoundedCornerShape(15.dp))
                        .background(if (active) moss else Color.Transparent)
                        .clickable(enabled = allowed) { click(n) }, contentAlignment = Alignment.Center) {
                        Text(label(n), color = if (active) milk else if (allowed) ink else faint.copy(alpha = .3f),
                            fontSize = 17.sp, fontFamily = FontFamily.Serif)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayGrid(
    month: YearMonth, date: LocalDate, today: LocalDate, marked: Set<LocalDate>, range: DateRange, select: (LocalDate) -> Unit
) {
    val t = journalText()
    val weeks = remember(month) { month.calendarDays().chunked(7) }
    Column(Modifier.fillMaxSize()) {
        Row {
            t.weekdays.forEachIndexed { index, ch ->
                Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                    Text(ch.toString(), color = if (index < 5) faint else rust, fontSize = 13.sp)
                }
            }
        }
        for (week in weeks) Row(Modifier.weight(1f)) {
            for (d in week) {
                if (d == null) {
                    Spacer(Modifier.weight(1f))
                    continue
                }
                val enabled = d in range.first..range.last
                val active = d == date
                val hasEntry = enabled && d in marked
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                    .semantics(mergeDescendants = true) {
                        selected = active
                        contentDescription = listOfNotNull(t.date(d), t[R.string.today].takeIf { d == today },
                            t[R.string.has_entry].takeIf { hasEntry }).joinToString(" · ")
                    }.clickable(enabled = enabled) { select(d) }, contentAlignment = Alignment.Center) {
                    val ring = if (!active && enabled && d == today) Modifier.border(1.dp, moss, CircleShape) else Modifier
                    Box(Modifier.size(39.dp).then(ring).background(if (active) moss else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(d.dayOfMonth.toString(), fontFamily = FontFamily.Serif, fontSize = 16.sp,
                            color = if (active) milk else if (enabled) ink else faint.copy(alpha = .31f))
                        if (hasEntry) Box(Modifier.offset(y = 13.dp).size(4.dp)
                            .background(if (active) Color(0xFFF5DA92) else rust, CircleShape))
                    }
                }
            }
        }
    }
}
