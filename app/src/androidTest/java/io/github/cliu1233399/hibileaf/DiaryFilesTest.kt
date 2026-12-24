package io.github.cliu1233399.hibileaf

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class DiaryFilesTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val dayOne = """
        {"metadata":{"version":"1.0"},"entries":[
          {"creationDate":"2024-02-29T22:30:00Z","timeZone":"Asia/Tokyo",
           "text":"# 東京\n\n桜と雨 🌸","photos":[{"identifier":"abc"}]},
          {"creationDate":"2024-03-01T17:20:00.125+09:00",
           "title":"Evening","text":"A [quiet] walk"},
          {"text":"Deleted","isDeleted":true},
          {"creationDate":"2024-03-01","text":null}
        ]}
    """.trimIndent()

    private fun zip(vararg members: Pair<String, ByteArray>): ByteArray {
        val result = ByteArrayOutputStream()
        ZipOutputStream(result).use { archive ->
            for ((name, bytes) in members) {
                archive.putNextEntry(ZipEntry(name))
                archive.write(bytes)
                archive.closeEntry()
            }
        }
        return result.toByteArray()
    }

    private fun rejected(action: () -> Unit) {
        try {
            action()
            fail("Expected rejection before creating a preview")
        } catch (_: IllegalArgumentException) {
            // No partial result may be returned.
        }
    }

    @Test fun dayOneFromClipboardHonorsTimeZoneAndPreservesSameDayEntries() {
        val batch = parseDiaryFile(dayOne.byteInputStream(), null, today)
        val march = LocalDate.of(2024, 3, 1)
        assertEquals(listOf(
            DiaryDraft(march, "東京", "桜と雨 🌸"),
            DiaryDraft(march, "Evening", "A [quiet] walk")
        ), batch.drafts)
        assertEquals(2, batch.skipped)
        assertEquals(1, batch.attachments)
    }

    @Test fun jsonArrayWithLocalTimeAndNestedMetadata() {
        val json = """
            [{"creationDate":"2025-02-01T10:50:27","text":"A \"quote\" and }",
              "metadata":[{"location":{"a":[1,2,3]}}]}]
        """.trimIndent()
        val row = parseDiaryFile(json.byteInputStream(), "Journal.JSON", today).drafts.single()
        assertEquals(LocalDate.of(2025, 2, 1), row.date)
        assertEquals("A \"quote\" and }", row.body)
    }

    @Test fun zipSniffingMixedFilesAndSkippedMedia() {
        val data = zip(
            "folder/Journal.json" to dayOne.toByteArray(),
            "folder/photos/abc.jpg" to byteArrayOf(0, 1),
            "folder/2023-12-05.MD" to "朝".toByteArray(),
            "__MACOSX/._ignored.txt" to byteArrayOf(0, 1),
            "readme.dat" to byteArrayOf(0, 1)
        )
        val batch = parseDiaryFile(data.inputStream(), null, today)
        assertEquals(3, batch.drafts.size)
        assertEquals(LocalDate.of(2023, 12, 5), batch.drafts.last().date)
        assertEquals("朝", batch.drafts.last().body)
        assertEquals(1, batch.attachments)
        assertEquals(3, batch.skipped)
    }

    @Test fun multiFilePreservesOrderAndClosesEveryOpenedStream() {
        val closed = mutableListOf<String>()
        val docs = mapOf(
            "a.txt" to "风".toByteArray(Charsets.UTF_16),
            "b.zip" to zip("b.txt" to "\uFEFFRain".toByteArray()),
            "c.json" to "{".toByteArray()
        )
        fun read(names: List<String>) = parseDiaryFiles(names, today, { it }) { name ->
            object : ByteArrayInputStream(docs.getValue(name)) {
                override fun close() {
                    closed += name
                    super.close()
                }
            }
        }
        val good = read(listOf("a.txt", "b.zip"))
        assertEquals(listOf("风", "Rain"), good.drafts.map { it.body })
        assertTrue(good.drafts.all { it.inferred && it.date == today })
        assertEquals(listOf("a.txt", "b.zip"), closed)
        closed.clear()
        rejected { read(listOf("a.txt", "c.json", "b.zip")) }
        assertEquals(listOf("a.txt", "c.json"), closed)
    }

    @Test fun corruptArchiveAndTraversalRejectWholeSelection() {
        val valid = zip("a.txt" to "one".toByteArray(), "b.txt" to "two".toByteArray())
        rejected { parseDiaryFile(valid.copyOf(valid.size - 1).inputStream(), "cut.zip", today) }
        val traversal = zip("one.txt" to "one".toByteArray(), "sub/../two.txt" to "two".toByteArray())
        rejected { parseDiaryFile(traversal.inputStream(), "bad.zip", today) }
    }

    @Test fun invalidTextMalformedDatesAndEmptyExportsFailSafely() {
        rejected { parseDiaryFile(byteArrayOf(0xc0.toByte(), 0x80.toByte()).inputStream(), "invalid.txt", today) }
        rejected { parseDiaryFile("binary\u0000".byteInputStream(), null, today) }
        rejected { parseDiaryFile(" ".byteInputStream(), "empty.md", today) }
        rejected { parseDiaryFile("<?xml/>".byteInputStream(), "unsupported.docx", today) }
        rejected { parseDiaryFile("""{"entries":[]}""".byteInputStream(), "empty.json", today) }
        rejected { parseDiaryFile(dayOne.replace("2024-02-29", "2023-02-29").byteInputStream(), "bad.json", today) }
        rejected { parseDiaryFile(dayOne.replace("Asia/Tokyo", "Unknown/Zone").byteInputStream(), "bad.json", today) }
        rejected { parseDiaryFile(dayOne.dropLast(1).byteInputStream(), null, today) }
        val deep = dayOne.replace("""{"version":"1.0"}""", "[".repeat(65) + "]".repeat(65))
        rejected { parseDiaryFile(deep.byteInputStream(), "deep.json", today) }
    }

    @Test fun textAndRecordBudgetsAreSharedAcrossArchives() {
        val entries = List(2501) { """{"creationDate":"2020-05-06","text":"Hi"}""" }.joinToString(",")
        val json = zip("day.json" to "[$entries]".toByteArray())
        rejected { parseDiaryFiles(listOf(json, json), today, { "entries.zip" }, { it.inputStream() }) }
        val large = zip("one.txt" to "ok".toByteArray(), "large.txt" to ByteArray(2 * 1024 * 1024) { 32 })
        rejected { parseDiaryFiles(listOf(large, large), today, { "large.zip" }, { it.inputStream() }) }
    }
}
