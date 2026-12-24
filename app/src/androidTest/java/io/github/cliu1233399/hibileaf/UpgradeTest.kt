package io.github.cliu1233399.hibileaf

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

// Use the actual Android file APIs, but never point a test at the installed journal.
@RunWith(AndroidJUnit4::class)
class UpgradeTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val folder = TemporaryFolder(target.cacheDir)
    private val app = object : ContextWrapper(target) {
        override fun getNoBackupFilesDir(): File = folder.root
    }
    private val date = LocalDate.of(2024, 2, 29)
    private val now = 1800000000000L
    private val day = "10000000-0000-4000-8000-000000000001.img"
    private val month = "10000000-0000-4000-8000-000000000002.img"
    private val year = "10000000-0000-4000-8000-000000000003.img"
    private val extra = "10000000-0000-4000-8000-000000000004.img"
    private val index get() = app.media("journal.json")

    // An independent v1 fixture. Do not generate this with the current encoder.
    private val legacy = """
        {"version":1,"start":"2020-01-01","feedback":false,"sound":true,
         "entries":[{"date":"2024-02-29","body":"闰日。雨の音 🌧","caption":"窗边",
         "mood":1,"sky":3,"stamp":4,"paper":2,"items":[{"photo":"$day",
         "stamp":0,"x":0.25,"y":1.2,"size":0.45,"angle":27.5,"frame":1}]}],"trash":[]}
    """.trimIndent()

    @Test fun v1UpgradeAndEditPreserveOriginalPhotoAndLayout() {
        index.writeText(legacy)
        val original = byteArrayOf(4, 2, 9)
        app.media(day).writeBytes(original)
        val book = app.openJournal(now)
        assertEquals(legacy, index.readText())
        assertEquals(LocalDate.of(2020,1,1), book.start)
        assertFalse(book.feedback)
        assertTrue(book.sound)
        val entry = book.entries.getValue(date)
        assertEquals("闰日。雨の音 🌧", entry.body)
        assertEquals("窗边", entry.caption)
        assertEquals(27.5f, entry.items.single().degrees, 0f)
        val edited = book.save(Entry(date.plusDays(1), "Next day"))
        app.replaceJournal(book, edited)
        assertArrayEquals(edited.encode(), app.openJournal(now).encode())
        assertArrayEquals(original, app.media(day).readBytes())
    }

    @Test fun v2UpgradePreservesSharedPhotosCoverOnlyPhotosAndUnrelatedFiles() {
        val book = Journal(date).save(Entry(date, "Archive", items = listOf(Cutout(photo = day))))
            .withCover(CoverPeriod(2024,2), Cover("二月", listOf(day,month)))
            .withCover(CoverPeriod(2024), Cover("一年", listOf(day,year)))
        index.writeBytes(book.encode())
        for (name in book.media() + extra) app.media(name).writeText(name)
        val opened = app.openJournal(now)
        assertArrayEquals(book.encode(), opened.encode())
        for (name in book.media() + extra) assertEquals(name, app.media(name).readText())
        val edited = opened.withCover(CoverPeriod(2024,2), Cover())
        app.replaceJournal(opened, edited)
        assertFalse(app.media(month).exists())
        for (name in listOf(day,year,extra)) assertEquals(name, app.media(name).readText())
        assertArrayEquals(edited.encode(), app.openJournal(now).encode())
    }

    @Test fun onlyExpiredTrashPhotosWithNoOtherReferencesAreRemoved() {
        val cutoff = now - 30L * 86400000
        fun deleted(name: String, time: Long) =
            Removed(Entry(date, items = listOf(Cutout(photo = name))), time)
        val book = Journal(date, trash = listOf(deleted(day,cutoff), deleted(extra,cutoff+1),
            deleted(year,cutoff))).withCover(CoverPeriod(2024), Cover(photos = listOf(year)))
        index.writeBytes(book.encode())
        for (name in book.media()) app.media(name).writeText(name)
        assertEquals(extra, app.openJournal(now).trash.single().entry.photoNames().single())
        assertFalse(app.media(day).exists())
        assertEquals(year, app.media(year).readText())
        assertEquals(extra, app.media(extra).readText())
        assertEquals(setOf(year,extra), app.openJournal(now).media())
    }

    @Test fun interruptedWriteUsesLastCommittedIndexOrCompleteFirstWrite() {
        val pending = app.media("journal.json.new")
        pending.writeText(legacy)
        assertEquals(setOf(day), app.openJournal(now).media())
        assertEquals(legacy, index.readText())
        pending.writeText("{")
        assertEquals(setOf(day), app.openJournal(now).media())
        val backup = app.media("journal.json.bak")
        backup.writeText(legacy)
        index.writeText("{")
        assertEquals(setOf(day), app.openJournal(now).media())
        assertEquals(legacy, index.readText())
    }

    @Test fun missingCorruptOrFutureIndexNeverStartsAnEmptyJournalOverPhotos() {
        assertEquals(Journal(), app.openJournal(now))
        app.media(day).writeText("preserve")
        assertTrue(runCatching { app.openJournal(now) }.isFailure)
        assertFalse(index.exists())
        val partial = app.media("journal.json.new")
        partial.writeText("{")
        assertTrue(runCatching { app.openJournal(now) }.isFailure)
        assertEquals("{", partial.readText())
        for (invalid in listOf("{", legacy.replace("\"version\":1", "\"version\":99"))) {
            index.writeText(invalid)
            assertTrue(runCatching { app.openJournal(now) }.isFailure)
            assertEquals(invalid, index.readText())
        }
        index.writeText(legacy)
        app.media("journal.json.bak").writeText("{")
        assertTrue(runCatching { app.openJournal(now) }.isFailure)
        assertEquals(legacy, index.readText())
        assertEquals("preserve", app.media(day).readText())
    }

    @Test fun failedCommitCannotDeletePreviousPhotos() {
        index.writeText(legacy)
        app.media(day).writeText("preserve")
        val old = app.openJournal(now)
        // A directory in place of the staging file makes startWrite fail.
        assertTrue(app.media("journal.json.new").mkdir())
        assertTrue(runCatching { app.replaceJournal(old, Journal(date)) }.isFailure)
        assertEquals(legacy, index.readText())
        assertEquals("preserve", app.media(day).readText())
    }

    @Test fun upgradeCanBackUpAndRestoreThePhotoAndCoverInAnEmptyFolder() {
        index.writeText(legacy)
        val photo = Bitmap.createBitmap(10, 8, Bitmap.Config.ARGB_8888)
        for ((n, name) in listOf(day, month).withIndex()) {
            photo.eraseColor(0xff123456.toInt() + n)
            app.media(name).outputStream().use { assertTrue(photo.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }
        val period = CoverPeriod(2024,2)
        val book = app.openJournal(now).withCover(period, Cover("春", listOf(month)))
        val archive = Uri.fromFile(folder.newFile("test.riji"))
        app.exportBook(book, archive, "test-only")
        val destination = folder.newFolder("restored")
        val other = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir() = destination
        }
        val (restored, conflicts) = other.restoreBook(Journal(), archive, "test-only")
        assertEquals(0, conflicts)
        assertEquals("闰日。雨の音 🌧", restored.entries.getValue(date).body)
        val remapped = restored.entries.getValue(date).photoNames().single()
        assertArrayEquals(app.media(day).readBytes(), other.media(remapped).readBytes())
        val cover = restored.covers.getValue(period)
        assertEquals("春", cover.title)
        assertArrayEquals(app.media(month).readBytes(), other.media(cover.photos!!.single()).readBytes())
        assertArrayEquals(restored.encode(), other.openJournal(now).encode())
    }
}
