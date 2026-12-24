package io.github.cliu1233399.hibileaf

import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ImportScreenTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val t = JournalText(context)
    private val today = LocalDate.of(2025, 4, 6)
    private val yesterday = today.minusDays(1)
    private val book = Journal(today).save(Entry(today, "Original"))
    private val batch = DiaryBatch(listOf(
        DiaryDraft(today, "", "Same day"), DiaryDraft(yesterday, "", "New day")
    ))

    @Test fun sourceOnlyReadsOnRequest() {
        var files = 0
        var paste = 0
        ui.setContent { MaterialTheme { ImportSource({}, { files++ }, { paste++ }) } }
        ui.runOnIdle { assertEquals(0, files + paste) }
        ui.onNodeWithText(t[R.string.import_clip]).performScrollTo().performClick()
        ui.onNodeWithText(t[R.string.import_files]).performScrollTo().performClick()
        ui.runOnIdle { assertEquals(1, files); assertEquals(1, paste) }
    }

    @Test fun previewOpensTextAndCancelDoesNotCommit() {
        val session = ImportSession().also { it.show(batch, book, today) }
        var cancelled = false
        ui.setContent { MaterialTheme {
            ImportPreview(session, batch, book, today, { cancelled = true }) { fail("Unexpected commit") }
        } }
        ui.onNodeWithText("Same day").performClick()
        ui.onNodeWithText(t[R.string.close]).performClick()
        ui.onNodeWithText(t[R.string.cancel]).performClick()
        ui.runOnIdle { assertTrue(cancelled); assertEquals(1, book.entries.size) }
    }

    @Test fun existingDayStartsOffAndRequiresOptInAndConfirmation() {
        val session = ImportSession().also { it.show(batch, book, today) }
        var saved: Journal? = null
        ui.setContent { MaterialTheme {
            ImportPreview(session, batch, book, today, {}) { saved = book.importRows(it, today) }
        } }
        ui.onNodeWithText(t.format(R.string.import_confirm, 1)).assertIsEnabled()
        ui.onNodeWithContentDescription(t.date(today) + " " + t[R.string.import_conflict]).assertIsOff().performClick()
        ui.runOnIdle { assertNull(saved) }
        ui.onNodeWithText(t.format(R.string.import_confirm, 2)).performClick()
        ui.runOnIdle {
            assertEquals("Original\n\nSame day", saved?.entries?.get(today)?.body)
            assertEquals("New day", saved?.entries?.get(yesterday)?.body)
        }
    }

    @Test fun dateChangeRechecksConflictsAndDuplicateStaysOffAfterDeselect() {
        val session = ImportSession().also { it.show(batch, book, today) }
        session.changeDate(1, today, book, today)
        ui.setContent { MaterialTheme { ImportPreview(session, batch, book, today, {}) {} } }
        ui.onNodeWithText(t.format(R.string.import_confirm, 0)).assertIsNotEnabled()
        ui.runOnIdle { session.changeDate(0, yesterday, book, today) }
        ui.onNodeWithText(t.format(R.string.import_confirm, 1)).assertIsEnabled()
        ui.runOnIdle {
            session.changeDate(1, yesterday, book, today)
            session.toggle(0, false, book, today)
        }
        ui.onNodeWithText(t.format(R.string.import_confirm, 0)).assertIsNotEnabled()
    }

    @Test fun savedImportSurvivesRestartWithoutChangingOldPhotoOrCover() {
        val folder = TemporaryFolder(context.cacheDir)
        folder.create()
        try {
            val app = object : ContextWrapper(context) {
                override fun getNoBackupFilesDir(): File = folder.root
            }
            val image = "12345678-1234-4000-8000-123456789012.img"
            val local = book.save(Entry(today, "Old", items = listOf(Cutout(photo = image))))
                .withCover(CoverPeriod(2025), Cover("Old title", listOf(image)))
            app.media(image).writeText("Original photo bytes")
            app.media("journal.json").writeBytes(local.encode())
            val data = parseDiaryFile("2025-04-06\nSame\n2025-04-05\nNew".byteInputStream(), null, today)
            val plan = data.preview(local, today)
            assertArrayEquals(local.encode(), app.media("journal.json").readBytes())
            app.replaceJournal(local, local.importRows(plan, today))
            val loaded = app.openJournal(System.currentTimeMillis())
            assertEquals("Old", loaded.entries.getValue(today).body)
            assertEquals("New", loaded.entries.getValue(yesterday).body)
            assertEquals(local.covers, loaded.covers)
            assertEquals(local.media(), loaded.media())
            assertEquals("Original photo bytes", app.media(image).readText())
        } finally { folder.delete() }
    }
}
