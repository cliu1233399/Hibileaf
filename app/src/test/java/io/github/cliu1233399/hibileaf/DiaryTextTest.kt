package io.github.cliu1233399.hibileaf

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DiaryTextTest {
    private val today = LocalDate.of(2026, 5, 10)
    private val leap = LocalDate.of(2024, 2, 29)
    private fun parse(text: String, file: String? = null) = parseDiaryText(text, file, today)

    @Test fun splitDatesFromPlainAndMarkdownHeadingsAcrossLocales() {
        val text = "\uFEFF# 2024-02-29 — 海边\r\n初晴\r\n\r\n" +
            "2024/3/1\n# 春天\n船来了\n## 2024.03.02\n散步\r" +
            "【2024年3月3日】喝茶\n抹茶\n[2024-03-04] Monday\nCloudy\n2024年3月5日（火）\n読書"
        assertEquals(listOf(
            DiaryDraft(leap, "海边", "初晴"),
            DiaryDraft(leap.plusDays(1), "春天", "船来了"),
            DiaryDraft(leap.plusDays(2), "", "散步"),
            DiaryDraft(leap.plusDays(3), "喝茶", "抹茶"),
            DiaryDraft(leap.plusDays(4), "Monday", "Cloudy"),
            DiaryDraft(leap.plusDays(5), "（火）", "読書")
        ), parse(text, "1990-01-01.md"))
    }

    @Test fun useDatedFilenameWithoutInferringFromParentDirectories() {
        for (file in listOf("2024-02-29.md", "notes/20240229_journal.txt",
            "diary 2024.02.29 winter.md", "2024年2月29日.md")) {
            assertEquals(DiaryDraft(leap, "Rain", "- a\n\n- **b**"), parse("# Rain\n- a\n\n- **b**", file).single())
        }
        assertEquals(DiaryDraft(today, "", "note", true), parse("note", "2024-02-29/plain.txt").single())
    }

    @Test fun honorFrontMatterAndPreserveNonDiaryMetadata() {
        val text = "---\ncreated: '2024-02-29T23:30:00+09:00'\ntitle: \"日常\"\ntags: [tea]\n---\nCoffee"
        assertEquals(DiaryDraft(leap, "日常", "---\ntags: [tea]\n---\nCoffee"), parse(text, "2022-12-01.md").single())
        val dated = "---\ndate: 2024-02-29\ntitle: Day\n---\n# 2024-02-29\nRain"
        assertEquals(DiaryDraft(leap, "Day", "Rain"), parse(dated).single())
        val incomplete = "---\ndate: 2024-02-29\nNotes"
        assertEquals(DiaryDraft(today, "", incomplete, true), parse(incomplete).single())
    }

    @Test fun preservePreambleAndKeepDuplicateDatesForTheConflictPreview() {
        val rows = parse("随笔\n\n2024-02-29\n第一篇\n## 2024-02-29：晚上\n第二篇")
        assertEquals(listOf(DiaryDraft(leap, "", "随笔\n\n第一篇"), DiaryDraft(leap, "晚上", "第二篇")), rows)
    }

    @Test fun codeFencesIndentedCodeAndInlineReferencesStayInTheDiary() {
        val note = "````md\n# 2024-02-29\n```\n2024-01-01\n````\n" +
            "~~~\n2021/1/1\n~~~\n    2024-03-11\nI remember 2020-01-01.\n## Details"
        assertEquals(DiaryDraft(leap, "", note), parse("2024-02-29\n$note").single())
    }

    @Test fun undatedContentHasAnExplicitInferredDate() {
        assertEquals(DiaryDraft(today, "", "No date\n\n  Space", true), parse("No date\n\n  Space").single())
        assertEquals(DiaryDraft(today, "A title", "", true), parse("# A title").single())
        assertTrue(parse("  \n\t\r\n").isEmpty())
        assertTrue(parse("2024-02-29\n\n").isEmpty())
    }

    @Test fun malformedDatesAndNulFailWithoutPartialResults() {
        for (bad in listOf("2023-02-29", "0000/01/01", "2024年13月1日", "2024.12.32", "a\u0000b")) {
            assertThrows(IllegalArgumentException::class.java) { parse("2024-02-29\nvalid\n$bad\ninvalid") }
        }
        assertThrows(IllegalArgumentException::class.java) { parse("note", "2021-02-29.txt") }
    }

    @Test fun largeSingleLineAndRecordLimit() {
        val long = "a".repeat(120000)
        assertEquals(long, parse(long).single().body)
        val item = "2024-02-29\none\n"
        assertEquals(5000, parse(item.repeat(5000)).size)
        assertThrows(IllegalArgumentException::class.java) { parse(item.repeat(5001)) }
    }
}
