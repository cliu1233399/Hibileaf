package io.github.cliu1233399.hibileaf

import java.time.LocalDate
import java.time.YearMonth

// Month 0 denotes the whole year. January and the annual cover must never share a key.
data class CoverPeriod(val year: Int, val month: Int = 0) {
    init { require(year in 1..9999 && month in 0..12) }
    val annual get() = month == 0
    val level get() = if (annual) 2 else 1
    val limit get() = if (annual) 4 else 3
    val firstDay get() = LocalDate.of(year, month.coerceAtLeast(1), 1)
    val lastDay get() = YearMonth.of(year, if (annual) 12 else month).atEndOfMonth()
    fun contains(date: LocalDate) = date.year == year && (annual || date.monthValue == month)
}

fun LocalDate.coverPeriod(level: Int): CoverPeriod {
    require(level == 1 || level == 2)
    return CoverPeriod(year, if (level == 1) monthValue else 0)
}

// A null selection follows the automatic summary. An empty list deliberately hides photos.
data class Cover(val title: String = "", val photos: List<String>? = null) {
    init {
        require(title.length <= 80 && '\n' !in title && '\r' !in title)
        require(photos == null || (photos.distinct().size == photos.size && photos.none { it.isBlank() }))
    }
    fun applyTo(summary: Summary) = summary.copy(
        line = title.ifBlank { summary.line }, photos = photos ?: summary.photos
    )
}

internal fun Entry.photoNames() = items.mapNotNull { it.photo.takeIf(String::isNotEmpty) }

// Entries own the photos placed on their pages. Do not leave those visible after removal.
internal fun Map<CoverPeriod,Cover>.withoutPhotos(removed: Set<String>): Map<CoverPeriod,Cover> =
    if (removed.isEmpty()) this else mapValues { (_, cover) ->
        cover.copy(photos = cover.photos?.filterNot { it in removed })
    }

internal fun Journal.summaries(level: Int, today: LocalDate): Map<LocalDate,Summary> {
    if (level == 0) return emptyMap()
    val result = entries.values.filter { it.written && it.date <= today }
        .groupBy { it.date.period(level) }
        .mapValuesTo(mutableMapOf()) { summarize(it.value, level) }
    for ((period, cover) in covers) {
        if (period.level != level || period.firstDay > today) continue
        val automatic = result[period.firstDay] ?: summarize(emptyList(), level)
        result[period.firstDay] = cover.applyTo(automatic)
    }
    return result
}

// Archive restore gives local entries and local covers priority. A conflicting backup entry
// goes to the trash, so its photos must not appear on an imported cover.
internal fun Journal.mergeBackup(backup: Journal, names: Map<String,String>, now: Long): Pair<Journal,Int> {
    fun Entry.remap() = copy(items = items.map { a ->
        if (a.photo.isEmpty()) a else a.copy(photo = names.getValue(a.photo))
    })
    val conflicts = backup.entries.filterKeys { it in entries }.values
    val excluded = conflicts.flatMap { it.photoNames() }.toSet()
    val incoming = backup.covers.withoutPhotos(excluded).mapValues { (_, cover) ->
        cover.copy(photos = cover.photos?.map(names::getValue))
    }
    return backup.copy(
        start = listOfNotNull(start, backup.start).minOrNull(),
        entries = backup.entries.mapValues { it.value.remap() } + entries,
        trash = conflicts.map { Removed(it.remap(), now) } + trash +
            backup.trash.map { it.copy(entry = it.entry.remap()) },
        covers = incoming + covers
    ) to conflicts.size
}
