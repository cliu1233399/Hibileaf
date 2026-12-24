package io.github.cliu1233399.hibileaf

import java.time.LocalDate

internal data class DiaryDraft(
    val date: LocalDate,
    val title: String,
    val body: String,
    val inferred: Boolean = false
) {
    val text get() = listOf(title, body).filter { it.isNotBlank() }.joinToString("\n\n")
    fun entry() = if (title.length <= 80 && '\n' !in title) Entry(date, body, title) else Entry(date, text)
}

internal data class DiaryBatch(
    val drafts: List<DiaryDraft>,
    val skipped: Int = 0,
    val attachments: Int = 0
)

internal enum class ImportDecision { SKIP, CREATE, APPEND }

internal data class ImportRow(
    val draft: DiaryDraft,
    val decision: ImportDecision,
    val conflict: Boolean,
    val future: Boolean
)

// Keep the policy also at the write boundary. A preview made before an edit never
// grants permission to append to a different entry.
internal fun DiaryBatch.preview(
    book: Journal,
    today: LocalDate,
    dates: Map<Int, LocalDate> = emptyMap(),
    choices: Map<Int, Boolean> = emptyMap()
): List<ImportRow> {
    val taken = book.entries.keys.toMutableSet()
    return drafts.mapIndexed { index, original ->
        val draft = dates[index]?.let { original.copy(date = it, inferred = false) } ?: original
        val conflict = draft.date in taken
        val future = draft.date > today
        val decision = when {
            future || choices[index] == false -> ImportDecision.SKIP
            !conflict -> ImportDecision.CREATE
            choices[index] == true -> ImportDecision.APPEND
            else -> ImportDecision.SKIP
        }
        if (decision != ImportDecision.SKIP) taken.add(draft.date)
        ImportRow(draft, decision, conflict, future)
    }
}

internal fun Journal.importRows(rows: List<ImportRow>, today: LocalDate): Journal {
    val selected = rows.filter { it.decision != ImportDecision.SKIP }
    if (selected.isEmpty()) return this
    val next = entries.toMutableMap()
    for ((date, group) in selected.groupBy { it.draft.date }) {
        require(date.year in 1..9999 && date <= today)
        var current = next[date]
        val additions = mutableListOf<String>()
        for (row in group) {
            require(row.draft.title.isNotBlank() || row.draft.body.isNotBlank())
            if (row.decision == ImportDecision.CREATE) {
                require(current == null)
                current = row.draft.entry()
            } else {
                require(current != null)
                additions += row.draft.text
            }
        }
        val saved = requireNotNull(current)
        next[date] = if (additions.isEmpty()) saved else saved.copy(
            body = (listOf(saved.body).filter { it.isNotEmpty() } + additions).joinToString("\n\n")
        )
    }
    return copy(entries = next, start = minOf(start ?: today, selected.minOf { it.draft.date }))
}
