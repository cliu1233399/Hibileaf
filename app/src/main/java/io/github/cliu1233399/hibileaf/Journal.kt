package io.github.cliu1233399.hibileaf

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

// Stable indices in existing journals, independent of the selected display language.
internal const val MOOD_COUNT = 12
internal const val SKY_COUNT = 10
internal const val STAMP_COUNT = 8
internal const val PAPER_COUNT = 4
internal const val FRAME_COUNT = 3

// Position is measured in page widths, relative to the beginning of the body.
data class Cutout(
    val id: String = UUID.randomUUID().toString(),
    val photo: String = "",
    val stamp: Int = 0,
    val x: Float = .5f, val y: Float = .26f,
    val size: Float = .38f, val degrees: Float = -6f, val frame: Int = 0
)

data class Entry(
    val date: LocalDate, val body: String = "", val caption: String = "",
    val mood: Int = -1, val sky: Int = -1, val stamp: Int = -1,
    val paper: Int = 0, val items: List<Cutout> = emptyList()
) {
    val written get() = body.isNotBlank() || caption.isNotBlank() ||
        mood >= 0 || sky >= 0 || stamp >= 0 || items.isNotEmpty()
    val preview get() = caption.trim().ifEmpty {
        val line = body.trimStart().substringBefore('\n')
        val end = line.indices.firstOrNull { i ->
            line[i] in "。！？!?" || (line[i] == '.' && line.getOrNull(i + 1)?.isWhitespace() == true)
        }
        line.take(if (end == null) 48 else end + 1)
    }
    val seal get() = when {
        stamp >= 0 -> stamp
        sky in 1..6 -> 4
        mood in listOf(6,7,8) -> 2
        mood in listOf(0,2,3) -> 3
        else -> when (date.monthValue) {
            in 3..5 -> 7
            in 6..8 -> 5
            in 9..11 -> 0
            else -> 1
        }
    }
}

data class Removed(val entry: Entry, val time: Long)

// Trial entries are a read-only overlay. Never send this copy to DiaryModel.change.
fun Journal.previewWeek(today: LocalDate, text: List<String>): Journal {
    val samples = listOf(
        Entry(today.minusDays(1), text[0], mood=0, sky=0, stamp=1),
        Entry(today.minusDays(2), text[1], mood=1, sky=3, stamp=4),
        Entry(today.minusDays(3), text[2], mood=2, sky=1, stamp=5),
        Entry(today.minusDays(4), text[3], mood=6, sky=0, stamp=2),
        Entry(today.minusDays(5), text[4], mood=5, sky=7, stamp=0),
        Entry(today.minusDays(6), text[5], mood=4, sky=2, stamp=6),
        Entry(today.minusDays(7), text[6], mood=3, sky=0, stamp=7)
    )
    return copy(start=minOf(first(today),today.minusDays(7)),entries=samples.associateBy { it.date } + entries)
}

// Collect a handful of days per month, keeping the last week continuous for scrolling.
fun Journal.previewMonths(today: LocalDate, text: List<String>): Journal {
    val firstMonth = today.withDayOfMonth(1).minusMonths(5)
    val week = previewWeek(today, text)
    val samples = mutableMapOf<LocalDate, Entry>()
    fun note(month: Long, day: Int, mood: Int, sky: Int, stamp: Int, text: String) {
        val date = firstMonth.plusMonths(month).withDayOfMonth(day)
        if (date < today.minusDays(7)) samples[date] = Entry(date, text, mood=mood, sky=sky, stamp=stamp)
    }
    note(0, 1, 3, 0, 7, text[7])
    note(0, 6, 5, 5, 1, text[8])
    note(0, 11, 0, 1, 5, text[9])
    note(0, 16, 2, 0, 3, text[10])
    note(0, 21, 6, 2, 6, text[11])
    note(0, 26, 1, 3, 4, text[12])
    note(1, 2, 5, 1, 2, text[13])
    note(1, 6, 7, 2, 1, text[14])
    note(1, 11, 3, 0, 7, text[15])
    note(1, 16, 4, 3, 6, text[16])
    note(1, 21, 0, 9, 4, text[17])
    note(1, 26, 1, 0, 3, text[18])
    note(2, 2, 6, 1, 6, text[19])
    note(2, 6, 2, 0, 1, text[20])
    note(2, 11, 1, 7, 0, text[21])
    note(2, 16, 5, 3, 5, text[22])
    note(2, 21, 4, 0, 2, text[23])
    note(2, 26, 3, 1, 3, text[24])
    note(3, 2, 0, 0, 6, text[25])
    note(3, 6, 1, 8, 4, text[26])
    note(3, 11, 2, 1, 5, text[27])
    note(3, 16, 6, 3, 1, text[28])
    note(3, 21, 5, 0, 0, text[29])
    note(3, 26, 3, 2, 7, text[30])
    note(4, 2, 1, 0, 3, text[31])
    note(4, 6, 0, 7, 0, text[32])
    note(4, 11, 5, 3, 1, text[33])
    note(4, 16, 6, 1, 2, text[34])
    note(4, 21, 4, 2, 6, text[35])
    note(4, 26, 2, 0, 5, text[36])
    note(5, 2, 1, 1, 7, text[37])
    note(5, 6, 5, 0, 1, text[38])
    note(5, 11, 3, 2, 6, text[39])
    note(5, 16, 4, 3, 3, text[40])
    note(5, 21, 0, 0, 2, text[41])
    // A real entry, even a blank page with chosen stationery, always takes priority.
    val hidden = trash.map { it.entry.date }
    return week.copy(start=minOf(week.first(today), firstMonth),
        entries=(samples + week.entries) - hidden + entries)
}

data class Journal(
    val start: LocalDate? = null, val feedback: Boolean = true, val sound: Boolean = false,
    val entries: Map<LocalDate,Entry> = emptyMap(), val trash: List<Removed> = emptyList(),
    val covers: Map<CoverPeriod,Cover> = emptyMap()
) {
    fun save(e: Entry): Journal {
        val next = if (e.written || e.paper != 0) entries + (e.date to e) else entries - e.date
        val old = entries[e.date]
        if (covers.isEmpty() || old == null || old.items === e.items) return copy(entries = next)
        val removed = old.photoNames().toSet() - e.photoNames().toSet()
        return copy(entries = next, covers = covers.withoutPhotos(removed))
    }
    fun remove(date: LocalDate, now: Long) = entries[date]?.let {
        save(Entry(date)).copy(trash = listOf(Removed(it,now)) + trash)
    } ?: this
    fun expire(now: Long) = copy(trash = trash.filter { now - it.time < 30L * 86400000 })
    fun media() = (entries.values + trash.map { it.entry }).flatMap { it.photoNames() }.toSet() +
        covers.values.flatMap { it.photos.orEmpty() }
    fun latestStart(today: LocalDate) = minOf(today, entries.keys.minOrNull() ?: today,
        covers.keys.minOfOrNull { it.lastDay } ?: today)
    fun first(today: LocalDate) = minOf(start ?: today, latestStart(today))

    fun withCover(period: CoverPeriod, cover: Cover): Journal {
        val value = cover.copy(title = cover.title.trim())
        require(value.photos.orEmpty().size <= period.limit)
        return copy(covers = if (value == Cover()) covers - period else covers + (period to value))
    }
}


fun LocalDate.period(level: Int): LocalDate = when(level) {
    0 -> this
    1 -> withDayOfMonth(1)
    else -> withDayOfYear(1)
}

class Timeline(val first: LocalDate, val today: LocalDate, val level: Int) {
    private val unit = listOf(ChronoUnit.DAYS, ChronoUnit.MONTHS, ChronoUnit.YEARS)[level]
    fun index(date: LocalDate) = unit.between(date.coerceIn(first,today).period(level),today.period(level)).toInt()
    val last = index(first)
    fun date(index: Int, anchor: LocalDate = today): LocalDate {
        val base = today.period(level).minus(index.coerceIn(0,last).toLong(), unit)
        val month = if (level == 2) base.withMonth(anchor.monthValue) else base
        return (if (level == 0) month else month.withDayOfMonth(minOf(anchor.dayOfMonth,month.lengthOfMonth())))
            .coerceIn(first,today)
    }
}

data class Summary(val count: Int, val line: String, val mood: Int, val seal: Int, val photos: List<String>)
fun summarize(entries: List<Entry>, level: Int): Summary {
    val list = entries.sortedByDescending { it.date }
    val mood = list.map { it.mood }.filter { it >= 0 }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: -1
    val photos = if (level == 2) (0..3).mapNotNull { q ->
        list.firstOrNull { (it.date.monthValue-1)/3 == q && it.items.any { a -> a.photo.isNotEmpty() } }
            ?.items?.firstOrNull { it.photo.isNotEmpty() }?.photo
    } else list.asSequence().flatMap { it.photoNames() }.take(3).toList()
    return Summary(list.size, list.firstOrNull { it.preview.isNotBlank() }?.preview.orEmpty(),
        mood, list.firstOrNull()?.seal ?: 7, photos)
}
