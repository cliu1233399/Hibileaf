package io.github.cliu1233399.hibileaf

import android.util.JsonReader
import android.util.JsonToken
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.zip.ZipInputStream

private const val TEXT_LIMIT = 4 * 1024 * 1024
private const val ZIP_LIMIT = 128 * 1024 * 1024
private const val RECORD_LIMIT = 5000
private val textExtensions = setOf("txt", "md", "markdown", "mdown", "json")
private val mediaExtensions = setOf(
    "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "tiff", "avif",
    "mov", "mp4", "m4v", "wav", "mp3", "m4a", "aac", "pdf"
)

/** Read only. No files are extracted and no Journal changes are made while building the preview. */
internal fun parseDiaryFile(input: InputStream, fileName: String?, fallbackDate: LocalDate): DiaryBatch =
    parseDiaryFiles(listOf(input), fallbackDate, { fileName }, { it })

/** One budget covers the entire selection, including entries inside different archives. */
internal fun <T> parseDiaryFiles(
    files: List<T>,
    fallbackDate: LocalDate,
    name: (T) -> String?,
    open: (T) -> InputStream
): DiaryBatch {
    require(files.size in 1..RECORD_LIMIT)
    try {
        val batch = FileBatch(fallbackDate)
        for (file in files) {
            val fileName = name(file)?.substringAfterLast('/')?.substringAfterLast('\\')
            open(file).use { batch.readFile(it.buffered(), fileName) }
        }
        return batch.result()
    } catch (err: IOException) {
        throw IllegalArgumentException("Unreadable diary data", err)
    } catch (err: DateTimeException) {
        throw IllegalArgumentException("Invalid entry date or time zone", err)
    } catch (err: IllegalStateException) {
        throw IllegalArgumentException("Malformed Day One data", err)
    }
}

private class FileBatch(private val fallback: LocalDate) {
    private val drafts = mutableListOf<DiaryDraft>()
    private var skipped = 0
    private var mediaFiles = 0
    private var mediaReferences = 0
    private var records = 0
    private var textBytes = 0
    private var expanded = 0
    private var archiveEntries = 0
    private var inputBytes = 0
    private val buffer = ByteArray(16 * 1024)

    fun result(): DiaryBatch {
        require(drafts.isNotEmpty())
        // A Day One ZIP usually contains both photo references and the corresponding files.
        return DiaryBatch(drafts, skipped, maxOf(mediaFiles, mediaReferences))
    }

    fun readFile(input: InputStream, name: String?) {
        input.mark(4)
        val zip = input.read() == 0x50 && input.read() == 0x4b &&
            input.read() == 3 && input.read() == 4
        input.reset()
        if (zip) {
            readZip(input)
        } else {
            val ext = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
            require(ext.isEmpty() || ext in textExtensions)
            val before = textBytes
            readDocument(input, name, ext)
            inputBytes += textBytes - before
            require(inputBytes <= ZIP_LIMIT)
        }
    }

    private fun readZip(input: InputStream) {
        val source = ArchiveStream(input, ZIP_LIMIT - inputBytes)
        ZipInputStream(source).use { zip ->
            var files = 0
            while (true) {
                val part = zip.nextEntry ?: break
                files++
                require(++archiveEntries <= 10000 && part.size <= ZIP_LIMIT - expanded)
                val path = part.name.replace('\\', '/')
                require(!path.startsWith('/') && '\u0000' !in path && ':' !in path &&
                    path.split('/').none { it == ".." })
                val name = path.substringAfterLast('/')
                val ext = name.substringAfterLast('.', "").lowercase()
                val ignore = part.isDirectory || path.startsWith("__MACOSX/") || name.startsWith(".")
                if (!ignore && ext in textExtensions) {
                    readDocument(zip, name, ext)
                } else {
                    if (!ignore) {
                        if (ext in mediaExtensions) mediaFiles++ else skipped++
                    }
                    // Never use closeEntry() to skip unchecked inflated bytes.
                    consume(zip, null)
                }
            }
            inputBytes += source.verifyEnd(files)
        }
    }

    private fun consume(input: InputStream, out: ByteArrayOutputStream?) {
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return
            require(count > 0)
            expanded += count
            require(expanded <= ZIP_LIMIT)
            if (out != null) {
                textBytes += count
                require(textBytes <= TEXT_LIMIT)
                out.write(buffer, 0, count)
            }
        }
    }

    private fun readDocument(input: InputStream, name: String?, ext: String) {
        val data = ByteArrayOutputStream()
        consume(input, data)
        val bytes = data.toByteArray()
        val utf16 = bytes.size >= 2 && (
            bytes[0] == (-1).toByte() && bytes[1] == (-2).toByte() ||
            bytes[0] == (-2).toByte() && bytes[1] == (-1).toByte()
        )
        val charset = if (utf16) Charsets.UTF_16 else Charsets.UTF_8
        // A strict decoder prevents silently saving replacement characters from binary/legacy files.
        val text = charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        require(text.none { it < ' ' && it !in "\t\n\r\u000C" })
        val start = text.firstOrNull { !it.isWhitespace() }
        when {
            start == null -> skipped++
            ext == "json" || ((start == '{' || start == '[') &&
                ("\"entries\"" in text || "\"creationDate\"" in text)) -> readDayOne(text)
            else -> {
                val rows = parseDiaryText(text, name, fallback)
                records += rows.size
                require(records <= RECORD_LIMIT)
                if (rows.isEmpty()) skipped++ else drafts.addAll(rows)
            }
        }
    }

    private fun readDayOne(text: String) {
        // Android's reader tracks every nested level even for fields we skip.
        // Cap that stack before reading arbitrary metadata, ignoring quoted brackets.
        var depth = 0
        var quoted = false
        var escape = false
        for (c in text) {
            when {
                escape -> escape = false
                quoted && c == '\\' -> escape = true
                c == '"' -> quoted = !quoted
                quoted -> continue
                c == '[' || c == '{' -> require(++depth <= 64)
                c == ']' || c == '}' -> require(--depth >= 0)
            }
        }
        require(depth == 0 && !quoted)
        JsonReader(StringReader(text)).use { reader ->
            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                readEntries(reader)
            } else {
                var found = false
                reader.beginObject()
                while (reader.hasNext()) {
                    if (reader.nextName() == "entries") {
                        require(!found)
                        found = true
                        readEntries(reader)
                    } else reader.skipValue()
                }
                reader.endObject()
                if (!found) skipped++
            }
            require(reader.peek() == JsonToken.END_DOCUMENT)
        }
    }

    private fun readEntries(reader: JsonReader) {
        reader.beginArray()
        while (reader.hasNext()) {
            require(++records <= RECORD_LIMIT)
            var created = ""
            var zone = ""
            var title = ""
            var body = ""
            var deleted = false
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "creationDate" -> created = reader.optionalString()
                    "timeZone" -> zone = reader.optionalString()
                    "title" -> title = reader.optionalString()
                    "text" -> body = reader.optionalString()
                    "isDeleted", "deleted" -> if (reader.peek() == JsonToken.BOOLEAN) {
                        deleted = reader.nextBoolean() || deleted
                    } else reader.skipValue()
                    "photos", "videos", "audios", "attachments" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                mediaReferences++
                                reader.skipValue()
                            }
                            reader.endArray()
                        } else reader.skipValue()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            if (deleted || (title.isBlank() && body.isBlank())) {
                skipped++
                continue
            }
            val date = dayOneDate(created, zone)
            require(date.year in 1..9999 && '\u0000' !in body && '\u0000' !in title)
            val heading = body.substringBefore('\n').trimEnd()
            if (title.isBlank() && heading.startsWith("# ") && heading.length in 3..82) {
                title = heading.drop(2).trim()
                body = body.substringAfter('\n', "").trimStart('\r', '\n')
            }
            drafts += DiaryDraft(date, title, body)
        }
        reader.endArray()
    }
}

private fun JsonReader.optionalString(): String {
    if (peek() == JsonToken.NULL) {
        nextNull()
        return ""
    }
    require(peek() == JsonToken.STRING)
    return nextString()
}

private fun dayOneDate(value: String, zone: String): LocalDate {
    if (value.length == 10) return LocalDate.parse(value)
    val instant = try {
        OffsetDateTime.parse(value)
    } catch (_: DateTimeParseException) {
        return LocalDateTime.parse(value).toLocalDate()
    }
    return if (zone.isBlank()) instant.toLocalDate()
    else instant.atZoneSameInstant(ZoneId.of(zone)).toLocalDate()
}

// ZipInputStream checks each entry's CRC but can report a normal end on a truncated ZIP.
// Retain only the maximum possible end-of-central-directory record (22 bytes + comment).
private class ArchiveStream(private val input: InputStream, private val limit: Int) : InputStream() {
    private val tail = ByteArray(22 + 65535)
    private var size = 0
    private val single = ByteArray(1)

    override fun read(): Int = if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 255

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        val count = input.read(bytes, offset, minOf(length, tail.size))
        if (count > 0) {
            require(size + count <= limit)
            val cursor = size % tail.size
            val first = minOf(count, tail.size - cursor)
            bytes.copyInto(tail, cursor, offset, offset + first)
            bytes.copyInto(tail, 0, offset + first, offset + count)
            size += count
        }
        return count
    }

    fun verifyEnd(files: Int): Int {
        val discard = ByteArray(8192)
        while (read(discard) >= 0) { /* consume central directory */ }
        val length = minOf(size, tail.size)
        val end = ByteArray(length) { i -> tail[(size - length + i) % tail.size] }
        val bytes = ByteBuffer.wrap(end).order(ByteOrder.LITTLE_ENDIAN)
        for (i in length - 22 downTo 0) {
            if (bytes.getInt(i) != 0x06054b50 || (bytes.getShort(i + 20).toInt() and 65535) != length - i - 22) continue
            require(bytes.getInt(i + 4) == 0 && bytes.getShort(i + 8).toInt() == files &&
                bytes.getShort(i + 10).toInt() == files)
            val dirSize = bytes.getInt(i + 12)
            val dirOffset = bytes.getInt(i + 16)
            require(dirSize >= files * 46 && dirOffset >= 0 &&
                dirOffset.toLong() + dirSize == (size - length + i).toLong())
            return size
        }
        throw IllegalArgumentException("Incomplete archive")
    }
}
