package io.github.cliu1233399.hibileaf

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable internal fun BrandMark(size: Dp) {
    Image(
        painterResource(R.drawable.hibileaf),
        contentDescription = null,
        modifier = Modifier.size(size).clip(RoundedCornerShape(percent = 24))
    )
}

internal enum class AppLanguage(val tag: String, val nativeName: String) {
    CHINESE("zh-Hans","简体中文"), JAPANESE("ja","日本語"), ENGLISH("en","English");

    val locale: Locale = Locale.forLanguageTag(tag)

    companion object {
        fun from(locale: Locale) = entries.firstOrNull { it.locale.language == locale.language } ?: ENGLISH
    }
}

internal fun applyLanguage(language: AppLanguage) {
    val locales = LocaleListCompat.forLanguageTags(language.tag)
    if (locales != AppCompatDelegate.getApplicationLocales()) {
        AppCompatDelegate.setApplicationLocales(locales)
    }
}

// Resolve a single supported locale so a secondary system language cannot leak into the UI.
private fun Context.resourcesFor(language: AppLanguage): Resources {
    val config = resources.configuration
    if (config.locales.size() == 1 && config.locales[0] == language.locale) return resources
    return createConfigurationContext(Configuration(config).apply { setLocale(language.locale) }).resources
}

// One locale for Compose, the hand-painted archive, accessibility and PDF export.
internal class JournalText(context: Context) {
    val language = AppLanguage.from(context.resources.configuration.locales[0])
    private val res = context.resourcesFor(language)
    val locale = language.locale
    val english = language == AppLanguage.ENGLISH
    val moods = res.getStringArray(R.array.moods).toList()
    val skies = res.getStringArray(R.array.skies).toList()
    val stamps = res.getStringArray(R.array.stamps).toList()
    val papers = res.getStringArray(R.array.papers).toList()
    val frames = res.getStringArray(R.array.frames).toList()
    val levels = res.getStringArray(R.array.view_levels).toList()
    val weekdays = res.getStringArray(R.array.week_short).toList()
    fun samples() = res.getStringArray(R.array.sample_entries).toList()

    operator fun get(@StringRes id: Int) = res.getString(id)
    fun format(@StringRes id: Int, vararg args: Any) = res.getString(id, *args)
    fun entryCount(count: Int) = res.getQuantityString(R.plurals.entry_results, count, count)
    fun recordedDays(count: Int) = res.getQuantityString(R.plurals.recorded_days, count, count)

    private fun pattern(western: String, eastern: String) =
        DateTimeFormatter.ofPattern(if (english) western else eastern, locale)
    private val full = pattern("MMM d, uuuu", "uuuu年M月d日")
    private val short = pattern("MMM d", "M月d日")
    private val byMonth = pattern("MMM uuuu", "uuuu年M月")
    private val monthName = pattern("MMM", "M月")
    private val dayName = pattern("EEEE", "EEEE")
    private val shortDay = pattern("EEE", "E")
    fun date(date: LocalDate): String = date.format(full)
    fun shortDate(date: LocalDate): String = date.format(short)
    fun month(value: Int): String = LocalDate.of(2000,value,1).format(monthName)
    fun year(value: Int) = if (english) value.toString() else "${value}年"
    fun period(value: CoverPeriod): String = if (value.annual) year(value.year) else value.firstDay.format(byMonth)
    fun weekday(date: LocalDate, today: LocalDate? = null, compact: Boolean = false): String {
        val day = date.format(if (compact && english) shortDay else dayName)
        return if (date == today) format(R.string.weekday_today, day) else day
    }
}

@Composable internal fun journalText(): JournalText {
    val context = LocalContext.current
    return remember(context,LocalConfiguration.current) { JournalText(context) }
}

@Composable private fun LanguageChoices(selected: AppLanguage, choose: (AppLanguage) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { item ->
            val active = selected == item
            val shape = RoundedCornerShape(15.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape)
                    .background(if (active) moss.copy(alpha = .12f) else milk.copy(alpha = .7f))
                    .border(1.dp, if (active) moss else faint.copy(alpha = .25f), shape)
                    .selectable(active, role = Role.RadioButton) { choose(item) }
                    .heightIn(min = 58.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(item.nativeName, Modifier.weight(1f), color = ink, fontSize = 17.sp)
                RadioButton(selected = active, onClick = null)
            }
        }
    }
}

// Preview the language before confirming. Only the final choice recreates the activity.
@Composable internal fun LanguagePicker(initial: AppLanguage, firstRun: Boolean,
                                       cancel: () -> Unit = {}, accept: (AppLanguage) -> Unit) {
    var selected by rememberSaveable(initial) { mutableStateOf(initial) }
    val context = LocalContext.current
    val preview = remember(context, selected, LocalConfiguration.current) {
        context.resourcesFor(selected)
    }
    val title = preview.getString(R.string.choose_language)
    if (firstRun) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 430.dp).verticalScroll(rememberScrollState()).padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                BrandMark(86.dp)
                Spacer(Modifier.height(10.dp))
                Text(preview.getString(R.string.app_name), color = ink, fontSize = 32.sp,
                    fontFamily = FontFamily.Serif, textAlign = TextAlign.Center)
                Text(preview.getString(R.string.tagline), color = faint, fontSize = 15.sp,
                    modifier = Modifier.padding(top = 7.dp), textAlign = TextAlign.Center)
                Spacer(Modifier.height(34.dp))
                Text(title, color = ink, fontSize = 19.sp, fontFamily = FontFamily.Serif,
                    modifier = Modifier.align(Alignment.Start).padding(bottom = 12.dp))
                LanguageChoices(selected) { selected = it }
                Text(preview.getString(R.string.language_hint), color = faint, fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 15.dp), textAlign = TextAlign.Center)
                Button(onClick = { accept(selected) }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Text(preview.getString(R.string.next_step))
                }
            }
        }
    } else {
        AlertDialog(onDismissRequest = cancel, containerColor = milk, title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    LanguageChoices(selected) { selected = it }
                }
            },
            confirmButton = { TextButton(onClick = { accept(selected) }) { Text(preview.getString(R.string.apply_language)) } },
            dismissButton = { TextButton(onClick = cancel) { Text(preview.getString(R.string.cancel)) } })
    }
}
