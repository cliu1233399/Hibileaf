package io.github.cliu1233399.hibileaf

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

internal fun publicLink(text: String): String? = text.trim().takeIf { value ->
    runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)
}

internal fun JournalText.recommendation(link: String = this[R.string.app_share_url]): String {
    val url = publicLink(link)
    val version = if (url == null) R.string.share_version else R.string.share_download
    val description = format(R.string.recommendation, this[R.string.app_name])
    val line = format(version, BuildConfig.VERSION_NAME)
    return if (url == null) "$description\n$line"
    else "$description\n\n$line\n$url\n\n${this[R.string.install_help]}"
}

private fun browserIntent(link: String) = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
    addCategory(Intent.CATEGORY_BROWSABLE)
    // Resolve a general HTTPS browser, even when another app claims this specific domain.
    selector = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE)
}

private fun Context.openExternal(intent: Intent, error: String) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun ShareWithFriends(dismiss: () -> Unit) {
    val context = LocalContext.current
    val t = journalText()
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val standalone = context.applicationInfo.splitSourceDirs.isNullOrEmpty()

    fun share(intent: Intent) {
        context.openExternal(Intent.createChooser(intent, t[R.string.share]), t[R.string.error_open])
    }

    AlertDialog(
        onDismissRequest = dismiss, containerColor = milk,
        title = { Text(t[R.string.share], color = ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Button(
                    modifier = Modifier.fillMaxWidth(), enabled = standalone && !preparing,
                    onClick = {
                        preparing = true
                        failed = false
                        scope.launch {
                            val send = withContext(Dispatchers.IO) {
                                runCatching { context.installedApkShare() }.getOrNull()
                            }
                            preparing = false
                            if (send == null) failed = true else share(send)
                        }
                    }
                ) { Text(t[if (preparing) R.string.preparing_apk else R.string.send_apk]) }
                val detail = when {
                    !standalone -> t[R.string.split_apk]
                    failed -> t[R.string.apk_failed]
                    else -> t.format(R.string.apk_detail, BuildConfig.VERSION_NAME)
                }
                Text(detail, color = if (failed) rust else faint, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp))
                OutlinedButton(modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    enabled = !preparing, onClick = {
                        share(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, t.recommendation())
                        })
                    }) { Text(t[R.string.share_link]) }
                Text(t[R.string.link_detail], color = faint, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp))
                HorizontalDivider(Modifier.padding(vertical = 16.dp), color = faint.copy(alpha = .2f))
                Text(t[R.string.share_note], color = faint, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(t[R.string.close]) } }
    )
}

@Composable
internal fun SupportAuthor(dismiss: () -> Unit) {
    val context = LocalContext.current
    val t = journalText()
    val name = t[R.string.app_name]
    val tip = publicLink(t[R.string.author_tip_url])
    AlertDialog(
        onDismissRequest = dismiss, containerColor = milk, icon = { Mark(2,7,38) },
        title = { Text(t[R.string.support], color = ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(t.format(R.string.support_intro,name), color = ink)
                Text(t[R.string.support_body], color = ink, modifier = Modifier.padding(top = 12.dp))
                if (tip != null) {
                    OutlinedButton(modifier = Modifier.fillMaxWidth().padding(top = 18.dp), onClick = {
                        context.openExternal(browserIntent(tip), t[R.string.error_open])
                    }) { Text(t[R.string.tips]) }
                    Text(t[R.string.tips_note], color = faint, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(t[R.string.close]) } }
    )
}
