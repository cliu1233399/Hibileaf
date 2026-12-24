package io.github.cliu1233399.hibileaf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE

class ApkShareProvider : FileProvider()

internal const val APK_MIME = "application/vnd.android.package-archive"

// Run off the UI thread. A split install needs more than base.apk to be installable.
internal fun Context.installedApkShare(): Intent {
    val app = applicationInfo
    require(app.splitSourceDirs.isNullOrEmpty())
    val source = File(app.sourceDir)
    val dir = File(cacheDir, "shared-apks")
    Files.createDirectories(dir.toPath())
    val apk = File(dir, "Hibileaf-${BuildConfig.VERSION_NAME}.apk")
    val temp = File.createTempFile("copy-", ".tmp", dir)
    try {
        source.inputStream().use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        check(temp.length() > 0 && temp.length() == source.length())
        Files.move(temp.toPath(), apk.toPath(), ATOMIC_MOVE)
    } finally {
        temp.delete()
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.apkshare", apk)
    return Intent(Intent.ACTION_SEND).apply {
        type = APK_MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(contentResolver, apk.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
