package com.example.myapplication

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
    return if (url == null) "$description\n$line" else "$description\n$line\n$url"
}

private fun browserIntent(link: String) = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
    addCategory(Intent.CATEGORY_BROWSABLE)
    // Resolve a general HTTPS browser, even when another app claims this specific domain.
    selector = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE)
}

@Composable
internal fun SupportAuthor(dismiss: () -> Unit) {
    val context = LocalContext.current
    val t = journalText()
    val name = t[R.string.app_name]
    val tip = publicLink(t[R.string.author_tip_url])
    fun launch(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context,t[R.string.error_open],Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(context,t[R.string.error_open],Toast.LENGTH_LONG).show()
        }
    }
    AlertDialog(
        onDismissRequest = dismiss, containerColor = milk, icon = { Mark(2,7,38) },
        title = { Text(t[R.string.support], color = ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(t.format(R.string.support_intro,name), color = ink)
                Spacer(Modifier.height(16.dp))
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, t.recommendation())
                    }
                    launch(Intent.createChooser(share,t[R.string.share]))
                }) { Text(t[R.string.share]) }
                Text(t[R.string.share_note], color = faint, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp))
                if (tip != null) {
                    HorizontalDivider(Modifier.padding(vertical = 16.dp), color = faint.copy(alpha = .2f))
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        launch(browserIntent(tip))
                    }) { Text(t[R.string.tips]) }
                    Text(t[R.string.tips_note], color = faint, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(t[R.string.close]) } }
    )
}
