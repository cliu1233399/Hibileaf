package io.github.cliu1233399.hibileaf

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CoverTest {
    private val january = CoverPeriod(2024, 1)
    private val year = CoverPeriod(2024)
    private val last = LocalDate.of(2024, 12, 31)
    private fun note(month: Int, day: Int, vararg photos: String) =
        Entry(LocalDate.of(2024, month, day), items = photos.map { Cutout(photo = it) })

    @Test fun autoTitleIgnoresEmptyNewerEntriesAndUsesDiaryDate() {
        val recent = note(1,20).copy(body = "第一行。下一句。")
        val older = note(1,1).copy(caption = "旧标题")
        val book = Journal().save(recent).save(note(1,30,"photo")).save(older)
        assertEquals("第一行。", book.summaries(1,last).getValue(january.firstDay).line)
        val captioned = book.save(recent.copy(caption = "雪夜"))
        assertEquals("雪夜", captioned.summaries(2,last).getValue(year.firstDay).line)
        assertEquals("旧标题", captioned.summaries(1,recent.date.minusDays(1)).getValue(january.firstDay).line)
    }

    @Test fun automaticPhotosFollowDateAndQuarterNotImportOrder() {
        val book = Journal().save(note(1,1,"early","older")).save(note(1,25,"one","two"))
            .save(note(2,28,"q1")).save(note(5,5,"q2")).save(note(7,1,"q3")).save(note(12,31,"q4"))
        assertEquals(listOf("one","two","early"),book.summaries(1,last).getValue(january.firstDay).photos)
        assertEquals(listOf("q1","q2","q3","q4"),book.summaries(2,last).getValue(year.firstDay).photos)
    }

    @Test fun januaryAndYearKeepIndependentTitlesSelectionsAndCounts() {
        val entry = note(1,1,"a","b")
        val book = Journal().save(entry).withCover(january,Cover("  一月  ",listOf("b","a")))
            .withCover(year,Cover("过四季",listOf("fromGallery")))
            .save(note(1,9,"c").copy(caption = "又下雪了"))
        val month = book.summaries(1,last).getValue(january.firstDay)
        val annual = book.summaries(2,last).getValue(year.firstDay)
        assertEquals("一月",month.line)
        assertEquals(listOf("b","a"),month.photos)
        assertEquals(2,month.count)
        assertEquals("过四季",annual.line)
        assertEquals(listOf("fromGallery"),annual.photos)
        assertEquals(entry,book.entries[entry.date])
        assertEquals(setOf("a","b","c","fromGallery"),book.media())
        val reset = book.withCover(january,Cover("  "))
        assertFalse(january in reset.covers)
        assertEquals("又下雪了",reset.summaries(1,last).getValue(january.firstDay).line)
        assertEquals(annual,reset.summaries(2,last).getValue(year.firstDay))
    }

    @Test fun namedEmptyMonthAndHiddenPhotosDoNotCreateFakeDays() {
        val book = Journal(start = last).withCover(january, Cover("新年",emptyList()))
        assertTrue(book.entries.isEmpty())
        assertEquals(0,book.summaries(1,last).getValue(january.firstDay).count)
        assertEquals(january.lastDay,book.first(last))
        val hidden = book.save(note(1,1,"one"))
        assertTrue(hidden.summaries(1,last).getValue(january.firstDay).photos.isEmpty())
        assertEquals(listOf("one"),hidden.summaries(2,last).getValue(year.firstDay).photos)
        assertTrue(book.summaries(1,january.firstDay.minusDays(1)).isEmpty())
    }

    @Test fun removingPhotoOrTrashingEntryUnpinsItButKeepsIndependentAlbumPhoto() {
        val entry = note(1,1,"a","b")
        val book = Journal().save(entry).withCover(january,Cover(photos=listOf("a","b")))
            .withCover(year,Cover(photos=listOf("album","b")))
        val edited = book.save(entry.copy(items=entry.items.drop(1)))
        assertEquals(listOf("b"),edited.covers.getValue(january).photos)
        val removed = edited.remove(entry.date,0)
        assertEquals(emptyList<String>(),removed.covers.getValue(january).photos)
        assertEquals(listOf("album"),removed.covers.getValue(year).photos)
        assertEquals(setOf("album","b"),removed.media())
        assertEquals(setOf("album"),removed.expire(30L*86400000).media())
    }

    @Test fun draftKeepsTapOrderAndRespectsLimits() {
        for (p in listOf(january,year)) {
            val draft = CoverDraft(p,Cover())
            val values = (1..p.limit).map(Int::toString)
            values.forEach(draft::toggle)
            draft.toggle("extra")
            assertEquals(values,draft.cover.photos)
            draft.toggle("1")
            draft.toggle("1")
            assertEquals(values.drop(1)+"1",draft.cover.photos)
            assertEquals(Cover(),draft.original)
            assertTrue(runCatching { Journal().withCover(p,Cover(photos=values+"extra")) }.isFailure)
        }
    }

    @Test fun restoringRemapsPhotosAndPrefersLocalDataOnConflicts() {
        val backup = Journal().save(note(1,1,"backup")).save(note(1,2,"other"))
            .withCover(year,Cover("那年",listOf("backup","other","gallery")))
            .withCover(january,Cover("备份标题"))
        val current = Journal().save(note(1,1,"local")).withCover(january,Cover("本机标题"))
        val (merged,count) = current.mergeBackup(backup,backup.media().associateWith { "new-$it" },123)
        assertEquals(1,count)
        assertEquals(listOf("new-backup"),merged.trash.single().entry.photoNames())
        assertEquals("本机标题",merged.covers.getValue(january).title)
        assertEquals(Cover("那年",listOf("new-other","new-gallery")),merged.covers[year])
        assertEquals(setOf("local","new-backup","new-other","new-gallery"),merged.media())
    }

    @Test fun shareLinksRequireAnHttpsHostWithNoCredentials() {
        for (link in listOf("", "invalid", "http://example.org", "file:///data/app.apk",
            "https://user@example.org", "https://", "https://example.org/\nextra")) {
            assertNull(publicLink(link))
        }
        val url = "https://example.org/app?version=1&lang=zh"
        assertEquals(url,publicLink(" $url "))
    }
}
