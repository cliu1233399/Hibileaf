package io.github.cliu1233399.hibileaf

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DiaryImportTest {
    private val today = LocalDate.of(2026, 2, 10)
    private val older = today.minusYears(4)
    private val existing = Entry(today, "Original", "Title", 1, 2, 3, 1, listOf(Cutout(photo = "a")))
    private val book = Journal(today, sound = true, entries = mapOf(today to existing),
        trash = listOf(Removed(Entry(older, "Deleted"), 10L)),
        covers = mapOf(CoverPeriod(2026) to Cover("Annual", listOf("a", "b"))))
    private val data = DiaryBatch(listOf(
        DiaryDraft(today, "A", "B"), DiaryDraft(older, "C", "D"),
        DiaryDraft(older, "", "E"), DiaryDraft(today.plusDays(1), "", "Future")
    ))

    @Test fun previewAndDefaultCommitPreserveEverythingAlreadySaved() {
        val plan = data.preview(book, today)
        assertEquals(listOf(ImportDecision.SKIP, ImportDecision.CREATE, ImportDecision.SKIP, ImportDecision.SKIP),
            plan.map { it.decision })
        assertTrue(plan.last().future)
        val result = book.importRows(plan, today)
        assertEquals(book.copy(start = older, entries = book.entries + (older to Entry(older, "D", "C"))), result)
        assertSame(existing, result.entries[today])
        assertEquals(1, book.entries.size)
        assertSame(result, result.importRows(data.preview(result, today), today))
    }

    @Test fun explicitAppendRetainsCaptionStickersPhotosAndOriginalOrder() {
        val result = book.importRows(data.preview(book, today, choices = mapOf(0 to true, 2 to true, 3 to true)), today)
        assertEquals(existing.copy(body = "Original\n\nA\n\nB"), result.entries[today])
        assertEquals(Entry(older, "D\n\nE", "C"), result.entries[older])
        assertEquals(book.media(), result.media())
        assertFalse(result.entries.containsKey(today.plusDays(1)))
    }

    @Test fun paperOnlyPageIsAConflictAndCorrectionRecalculatesIt() {
        val stationery = Journal(today).save(Entry(today, paper = 1))
        val plan = data.preview(stationery, today, dates = mapOf(1 to today))
        assertTrue(plan[0].conflict)
        assertTrue(plan[1].conflict)
        assertEquals(ImportDecision.CREATE, plan[2].decision)
        assertEquals(Entry(today, paper = 1), stationery.importRows(plan, today).entries[today])
    }

    @Test fun stalePreviewCannotReplaceANewlyEditedEntry() {
        val plan = data.preview(book, today)
        val edited = book.save(Entry(older, "Later"))
        assertThrows(IllegalArgumentException::class.java) { edited.importRows(plan, today) }
    }

    @Test fun longTitleAndBodyAreKeptInFull() {
        val draft = DiaryDraft(older, "日".repeat(85), "Line 1\nLine 2")
        val result = book.importRows(DiaryBatch(listOf(draft)).preview(book, today), today)
        assertEquals(draft.title + "\n\n" + draft.body, result.entries.getValue(older).body)
    }
}
