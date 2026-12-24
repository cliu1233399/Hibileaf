package io.github.cliu1233399.hibileaf

import java.time.DateTimeException
import java.time.LocalDate

private val calendarDate = Regex(
    """^([0-9]{4})(?:([-/.])([0-9]{1,2})\2([0-9]{1,2})|年\s*([0-9]{1,2})月\s*([0-9]{1,2})日)"""
)
private val nameDateStart = Regex("""(?:^|[ _-])(?=[0-9]{4}[-/.年])""")
private val compactName = Regex("""^([0-9]{4})([0-9]{2})([0-9]{2})(?=$|[ _-])""")
private val markdownTitle = Regex("""^#{1,6}\s+""")

private fun checkedDate(year: String, month: String, day: String): LocalDate {
    require(year != "0000")
    return try {
        LocalDate.of(year.toInt(), month.toInt(), day.toInt())
    } catch (ex: DateTimeException) {
        throw IllegalArgumentException("Invalid diary date", ex)
    }
}

private data class DatedHeading(val date: LocalDate, val title: String)

private fun datedHeading(line: String): DatedHeading? {
    val content = line.replaceFirst(markdownTitle, "").trimStart()
    val closing = when (content.firstOrNull()) {
        '[' -> ']'
        '【' -> '】'
        else -> null
    }
    val source = if (closing == null) content else content.drop(1).trimStart()
    val match = calendarDate.find(source) ?: return null
    val suffix = source.substring(match.value.length)
    if (closing != null && !suffix.startsWith(closing)) return null
    if (closing == null && suffix.isNotEmpty() &&
        !suffix.first().isWhitespace() && suffix.first() !in "-—–_:：|·(（" &&
        !suffix.startsWith('T') && !match.value.endsWith('日')) return null
    val digits = match.groupValues
    val east = digits[2].isEmpty()
    val date = checkedDate(digits[1], digits[if (east) 5 else 3], digits[if (east) 6 else 4])
    val rest = (if (closing == null) suffix else suffix.drop(1)).trim()
    val title = if (rest.isNotEmpty() && rest.first() in "-—–:：|·") rest.drop(1).trimStart() else rest
    return DatedHeading(date, title)
}

private fun dateInName(fileName: String?): LocalDate? {
    val name = fileName?.substringAfterLast('/')?.substringAfterLast('\\') ?: return null
    val stem = name.substringBeforeLast('.').trim()
    val start = nameDateStart.find(stem)
    val date = datedHeading(if (start == null) stem else stem.substring(start.range.last + 1))?.date
    if (date != null) return date
    val parts = compactName.find(stem)?.groupValues ?: return null
    return checkedDate(parts[1], parts[2], parts[3])
}

// Only consume simple scalar fields. Keep extra metadata and unrecognized blocks intact.
private data class TextHeader(val date: LocalDate?, val title: String, val remaining: String)

private fun textHeader(text: String): TextHeader {
    val plain = TextHeader(null, "", text)
    if (!text.startsWith("---\n")) return plain
    val header = text.lineSequence().drop(1).take(100).takeWhile { it != "---" && it != "..." }.toList()
    val offset = 4 + header.sumOf { it.length + 1 }
    if (offset >= text.length || text.substring(offset).substringBefore('\n') !in listOf("---", "...")) return plain
    var date: LocalDate? = null
    var title = ""
    val others = mutableListOf<String>()
    for (line in header) {
        val key = line.substringBefore(':').lowercase()
        val value = line.substringAfter(':', "").trim().removeSurrounding("\"").removeSurrounding("'")
        when {
            key in listOf("date", "created", "created_at") && date == null -> {
                date = datedHeading(value)?.date
                if (date == null) others += line
            }
            key == "title" && title.isEmpty() && value.isNotBlank() && value !in listOf("|", ">") -> title = value
            line.isNotBlank() -> others += line
        }
    }
    if (date == null && title.isEmpty()) return plain
    val extra = if (others.isEmpty()) "" else others.joinToString("\n", "---\n", "\n---\n")
    return TextHeader(date, title, extra + text.substring(minOf(offset + 4, text.length)))
}

internal fun parseDiaryText(text: String, fileName: String?, fallbackDate: LocalDate): List<DiaryDraft> {
    require('\u0000' !in text)
    val header = textHeader(text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n'))
    val drafts = mutableListOf<DiaryDraft>()
    var date = header.date
    var title = header.title
    val body = StringBuilder()
    fun finish() {
        val content = body.toString().trim('\n')
        body.clear()
        if (content.isBlank() && title.isBlank()) return
        require(drafts.size < 5000)
        val actual = date ?: dateInName(fileName)
        drafts += DiaryDraft(actual ?: fallbackDate, title, content, inferred = actual == null)
    }

    var firstHeading = true
    var fence: Char? = null
    var fenceLength = 0
    for (line in header.remaining.lineSequence()) {
        val start = line.trimStart()
        val marker = start.firstOrNull()
        val indented = line.length - start.length >= 4 || line.startsWith('\t')
        if (marker == '`' || marker == '~') {
            val width = start.indexOfFirst { it != marker }.let { if (it < 0) start.length else it }
            if (fence == null && !indented && width >= 3) {
                fence = marker
                fenceLength = width
            } else if (fence == marker && !indented && width >= fenceLength && start.substring(width).isBlank()) {
                fence = null
            }
        }
        if (fence == null && !indented && start.isNotEmpty()) {
            val heading = datedHeading(start)
            if (heading != null) {
                // Keep an undated introduction with the first dated page.
                if (date != null && (!firstHeading || date != heading.date || body.isNotBlank())) {
                    finish()
                    title = ""
                }
                firstHeading = false
                date = heading.date
                if (heading.title.isNotEmpty()) {
                    if (title.isNotEmpty() && title != heading.title) body.insert(0, "$title\n")
                    title = heading.title
                }
                continue
            }
            if (title.isEmpty() && markdownTitle.containsMatchIn(start) && body.isBlank()) {
                val caption = start.replaceFirst(markdownTitle, "").trim()
                if (caption.isNotEmpty()) {
                    title = caption
                    continue
                }
            }
        }
        if (start.isNotEmpty() || body.isNotEmpty()) body.append(line).append('\n')
    }
    finish()
    return drafts
}
