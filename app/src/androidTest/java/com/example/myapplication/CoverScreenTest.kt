package com.example.myapplication

import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CoverScreenTest {
    @get:Rule val ui = createComposeRule()
    private val t by lazy {
        JournalText(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext)
    }
    private val today = LocalDate.of(2026, 12, 15)

    @Test fun archiveOpensTheSelectedMonthAndYear() {
        val state = object: ArchiveState {
            override var selected by mutableStateOf(LocalDate.of(2024, 2, 29))
            override var level by mutableIntStateOf(1)
        }
        val journal = Journal(LocalDate.of(2024, 1, 1))
        var edited: CoverPeriod? = null
        ui.setContent {
            MaterialTheme {
                Column { Archive(state,journal,today,{},{},{},{},editCover = { edited = it }) }
            }
        }
        ui.onNodeWithText(t[R.string.edit_month_cover]).performClick()
        ui.runOnIdle { assertEquals(CoverPeriod(2024,2),edited) }
        ui.onNodeWithText(t.levels[2]).performClick()
        ui.onNodeWithText(t[R.string.edit_year_cover]).performClick()
        ui.runOnIdle { assertEquals(CoverPeriod(2024),edited) }
    }

    @Test fun firstOpenOffersAnExplicitStartingDate() {
        var start: LocalDate? = null
        ui.setContent { MaterialTheme { Welcome(today,today) { start = it } } }
        ui.onNodeWithText(t[R.string.pick_start]).performScrollTo().performClick()
        ui.onNodeWithContentDescription(t.date(today.minusDays(1))).performClick()
        ui.onNodeWithText(t[R.string.ok]).performScrollTo().performClick()
        ui.runOnIdle { assertEquals(today.minusDays(1),start) }
    }

    @Test fun manualCoverCanBeSavedAndResetWithoutEditingTheDay() {
        val period = today.coverPeriod(1)
        val draft = CoverDraft(period,Cover())
        val book = Journal(today).save(Entry(today,body="晨雨",items=listOf(Cutout(photo="sample.img"))))
        var saved: Cover? = null
        ui.setContent {
            MaterialTheme {
                CoverEditor(draft,book,today,false,{ fail("Unexpected external picker") }) {
                    if (it) saved = draft.cover
                }
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput("十二月的雨")
        ui.onNodeWithText(t[R.string.manual_photos]).performScrollTo().performClick()
        ui.runOnIdle { assertEquals(emptyList<String>(),draft.cover.photos) }
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(t.format(R.string.photo_label,t.shortDate(today))))
        ui.onNodeWithContentDescription(t.format(R.string.photo_label,t.shortDate(today))).performClick()
        ui.onNodeWithText(t[R.string.save_cover]).performClick()
        ui.runOnIdle { assertEquals(Cover("十二月的雨",listOf("sample.img")),saved) }
        ui.onNodeWithText(t[R.string.reset_cover]).performClick()
        ui.runOnIdle {
            assertEquals(Cover(),draft.cover)
            assertEquals("晨雨",book.entries.getValue(today).body)
        }
    }

    @Test fun supportOpensBrowserAndSharesOnlyVersionedText() {
        val requests = mutableListOf<Intent>()
        ui.setContent {
            val base = LocalContext.current
            val capture = remember(base) {
                object : ContextWrapper(base) {
                    override fun startActivity(intent: Intent) { requests += intent }
                }
            }
            CompositionLocalProvider(LocalContext provides capture) {
                MaterialTheme { SupportAuthor {} }
            }
        }
        ui.onNodeWithText(t[R.string.tips]).performScrollTo().performClick()
        ui.onNodeWithText(t[R.string.share]).performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(2, requests.size)
            val browser = requests.first()
            assertEquals(Intent.ACTION_VIEW, browser.action)
            assertEquals("https://afdian.com/a/hibileaf", browser.dataString)
            assertTrue(browser.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertTrue(browser.selector!!.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertNull(browser.extras)
            val chooser = requests.last()
            assertEquals(Intent.ACTION_CHOOSER, chooser.action)
            @Suppress("DEPRECATION")
            val share = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(Intent.ACTION_SEND, share.action)
            assertEquals("text/plain", share.type)
            assertEquals(t.recommendation(), share.getStringExtra(Intent.EXTRA_TEXT))
            assertEquals(setOf(Intent.EXTRA_TEXT), share.extras!!.keySet())
            assertNull(share.data)
            assertNull(share.clipData)
        }
    }
}
