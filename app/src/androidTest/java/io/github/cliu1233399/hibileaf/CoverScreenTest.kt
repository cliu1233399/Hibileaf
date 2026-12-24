package io.github.cliu1233399.hibileaf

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

    private fun captureLaunches(content: @Composable () -> Unit): List<Intent> {
        val requests = java.util.concurrent.CopyOnWriteArrayList<Intent>()
        ui.setContent {
            val base = LocalContext.current
            val capture = remember(base) {
                object : ContextWrapper(base) {
                    override fun startActivity(intent: Intent) { requests += intent }
                }
            }
            CompositionLocalProvider(LocalContext provides capture) {
                MaterialTheme { content() }
            }
        }
        return requests
    }

    @Test fun supportOnlyOpensTheTipPage() {
        val requests = captureLaunches { SupportAuthor {} }
        ui.onNodeWithText(t[R.string.share]).assertDoesNotExist()
        ui.onNodeWithText(t[R.string.support_body]).assertExists()
        ui.onNodeWithText(t[R.string.tips]).performScrollTo().performClick()
        ui.runOnIdle {
            val browser = requests.single()
            assertEquals(Intent.ACTION_VIEW, browser.action)
            assertEquals("https://afdian.com/a/hibileaf", browser.dataString)
            assertTrue(browser.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertTrue(browser.selector!!.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertNull(browser.extras)
        }
    }

    @Test fun sharingALinkOnlySendsThePublicMessage() {
        val requests = captureLaunches { ShareWithFriends {} }
        ui.onNodeWithText(t[R.string.tips]).assertDoesNotExist()
        ui.onNodeWithText(t[R.string.share_link]).performScrollTo().performClick()
        ui.runOnIdle {
            val chooser = requests.single()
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

    @Suppress("DEPRECATION")
    @Test fun sharingApkGrantsReadAccessToTheInstalledPackageOnly() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val requests = captureLaunches { ShareWithFriends {} }
        ui.onNodeWithText(t[R.string.send_apk]).performScrollTo().performClick()
        ui.waitUntil(timeoutMillis = 10000) { requests.isNotEmpty() }
        val chooser = requests.single()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/vnd.android.package-archive", send.type)
        assertEquals(setOf(Intent.EXTRA_STREAM), send.extras!!.keySet())
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags)
        val uri = requireNotNull(send.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM))
        assertEquals("content", uri.scheme)
        assertEquals(context.packageName + ".apkshare", uri.authority)
        assertEquals("Hibileaf-${BuildConfig.VERSION_NAME}.apk", uri.lastPathSegment)
        assertEquals(uri, send.clipData!!.getItemAt(0).uri)
        fun digest(input: java.io.InputStream) = input.use {
            val hash = java.security.MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(8192)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                hash.update(buffer, 0, count)
            }
            hash.digest()
        }
        assertArrayEquals(digest(java.io.File(context.applicationInfo.sourceDir).inputStream()),
            digest(requireNotNull(context.contentResolver.openInputStream(uri))))
        assertThrows(IllegalArgumentException::class.java) {
            androidx.core.content.FileProvider.getUriForFile(context, uri.authority!!, context.media("journal.json"))
        }
    }
}
