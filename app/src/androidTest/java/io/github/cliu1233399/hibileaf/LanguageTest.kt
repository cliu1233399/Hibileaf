package io.github.cliu1233399.hibileaf

import android.content.res.Configuration
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class LanguageTest {
    @get:Rule val ui = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.of(2024,2,29)

    private fun localized(language: AppLanguage) = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(language.locale) }
    )

    @Test fun previewSwitchesLanguagesBeforeContinuing() {
        var accepted: AppLanguage? = null
        ui.setContent {
            MaterialTheme { LanguagePicker(AppLanguage.CHINESE,firstRun = true) { accepted = it } }
        }
        ui.onNodeWithText("简体中文").assertIsSelected()
        ui.onNodeWithText("日本語").performScrollTo().performClick()
        ui.onNodeWithText("言語を選択").assertExists()
        ui.onNodeWithText("拾日册·日々").assertExists()
        ui.onNodeWithText("English").performScrollTo().performClick()
        ui.onNodeWithText("Hibileaf").assertExists()
        ui.onNodeWithText("One leaf for every day.").assertExists()
        ui.runOnIdle { assertNull(accepted) }
        ui.onNodeWithText("Continue").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(AppLanguage.ENGLISH,accepted) }
    }

    @Test fun settingsLetsYouCancelOrApply() {
        var choice: AppLanguage? = null
        var cancelled = false
        ui.setContent {
            MaterialTheme { LanguagePicker(AppLanguage.ENGLISH, false, { cancelled = true }) { choice = it } }
        }
        ui.onNodeWithText("日本語").performClick()
        ui.onNodeWithText("キャンセル").performClick()
        ui.runOnIdle { assertNull(choice); assertTrue(cancelled) }
        ui.onNodeWithText("简体中文").performClick()
        ui.onNodeWithText("应用").performClick()
        ui.runOnIdle { assertEquals(AppLanguage.CHINESE,choice) }
    }

    @Test fun translationsPreserveDatesSelectionsAndPersonalWriting() {
        val entry = Entry(today,"雨と光。A little note.",mood=0,sky=0,stamp=0)
        val book = Journal(today.minusYears(1)).save(entry)
        val bytes = book.encode()
        for (language in AppLanguage.entries) {
            val t = JournalText(localized(language))
            val samples = t.samples()
            assertEquals(42,samples.size)
            assertEquals(language,t.language)
            assertEquals(MOOD_COUNT,t.moods.size)
            assertEquals(SKY_COUNT,t.skies.size)
            assertEquals(STAMP_COUNT,t.stamps.size)
            assertEquals(PAPER_COUNT,t.papers.size)
            assertEquals(FRAME_COUNT,t.frames.size)
            assertEquals(7,t.weekdays.size)
            assertEquals(3,t.levels.size)
            assertEquals(entry,book.previewMonths(today,samples).entries[today])
            assertArrayEquals(bytes,book.encode())
            val summary = t.recommendation("")
            assertTrue(summary.contains(t[R.string.app_name]))
            assertTrue(summary.endsWith(t.format(R.string.share_version, BuildConfig.VERSION_NAME)))
            assertFalse(summary.contains(entry.body))
            assertFalse(summary.contains("http"))
            assertEquals(summary, t.recommendation("file:///private.apk"))
            val url = "https://example.org/download"
            val linked = t.recommendation(" $url ")
            assertTrue(linked.contains(t.format(R.string.share_download, BuildConfig.VERSION_NAME) + "\n" + url))
            assertEquals(1, linked.lines().count { it == url })
            assertFalse(linked.contains(t[R.string.author_tip_url]))
            val actual = t.recommendation()
            assertEquals(1, actual.lines().count { it == "https://github.com/cliu1233399/Hibileaf/releases/latest" })
            assertTrue(actual.endsWith(t[R.string.install_help]))
            assertFalse(actual.contains(entry.body))
            when (language) {
                AppLanguage.CHINESE -> {
                    assertTrue(actual.endsWith("不会装就把这段链接发给ai助手，让它一步步教你"))
                    assertEquals("拾日册·日々",t[R.string.app_name])
                    assertEquals("2024年2月29日",t.date(today))
                    assertEquals("星期四",t.weekday(today))
                    assertEquals("开心",t.moods.first())
                    assertEquals("设置",t[R.string.settings])
                }
                AppLanguage.JAPANESE -> {
                    assertEquals("拾日册·日々",t[R.string.app_name])
                    assertEquals("木曜日",t.weekday(today))
                    assertEquals("楽しい",t.moods.first())
                    assertEquals("設定",t[R.string.settings])
                    assertTrue(samples.first().contains("パン"))
                }
                AppLanguage.ENGLISH -> {
                    assertEquals("Hibileaf",t[R.string.app_name])
                    assertEquals("Feb 29, 2024",t.date(today))
                    assertEquals("Thursday",t.weekday(today))
                    assertEquals("1 entry",t.entryCount(1))
                    assertEquals("2 entries",t.entryCount(2))
                    assertEquals("Feb 2024",t.period(today.coverPeriod(1)))
                    assertEquals("Happy",t.moods.first())
                    assertTrue(samples.first().contains("bread"))
                }
            }
        }
    }

    @Test fun chineseSystemVariantsShareTheNameAndUseSimplifiedChinese() {
        for (tag in listOf("zh-CN", "zh-HK", "zh-TW", "zh-MO")) {
            val localized = context.createConfigurationContext(
                Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(tag)) }
            )
            assertEquals(tag, "拾日册·日々", localized.getString(R.string.app_name))
            val text = JournalText(localized)
            assertEquals(tag, AppLanguage.CHINESE, text.language)
            assertEquals(tag, "语言", text[R.string.language])
        }
    }

    @Test fun bothLaunchersHaveAnAdaptiveIcon() {
        for (id in listOf(R.mipmap.ic_launcher,R.mipmap.ic_launcher_round)) {
            val icon = context.getDrawable(id) as AdaptiveIconDrawable
            assertNotNull(icon.foreground)
            assertNotNull(icon.background)
            if (android.os.Build.VERSION.SDK_INT >= 33) assertNotNull(icon.monochrome)
        }
    }
}
