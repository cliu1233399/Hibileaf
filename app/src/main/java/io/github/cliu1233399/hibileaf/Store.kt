package io.github.cliu1233399.hibileaf

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Executors
import java.util.zip.*

private fun Entry.json() = JSONObject().apply {
    put("date",date.toString()); put("body",body); put("caption",caption)
    put("mood",mood); put("sky",sky); put("stamp",stamp); put("paper",paper)
    put("items",JSONArray(items.map { a -> JSONObject().apply {
        put("photo",a.photo); put("stamp",a.stamp); put("x",a.x.toDouble())
        put("y",a.y.toDouble()); put("size",a.size.toDouble()); put("angle",a.degrees.toDouble())
        put("frame",a.frame)
    }}))
}

fun Journal.encode() = JSONObject().apply {
    // Old readers must not silently prune photos that only a custom cover references.
    put("version",if (covers.isEmpty()) 1 else 2); put("start",start?.toString())
    put("feedback",feedback); put("sound",sound)
    put("entries",JSONArray(entries.values.map { it.json() }))
    put("trash",JSONArray(trash.map { it.entry.json().put("removed",it.time) }))
    if (covers.isNotEmpty()) put("covers",JSONArray(covers.map { (period,cover) ->
        JSONObject().apply {
            put("year",period.year); put("month",period.month); put("title",cover.title)
            cover.photos?.let { put("photos",JSONArray(it)) }
        }
    }))
}.toString().toByteArray()

private val photoName = Regex("[a-f0-9-]{36}\\.img")
private fun JSONObject.rows(name: String) = getJSONArray(name).let { a -> List(a.length()) { a.getJSONObject(it) } }
private fun JSONObject.f(key: String) = getDouble(key).toFloat().also { require(it.isFinite()) }
private fun JSONObject.entry(): Entry {
    val items = rows("items").map {
        Cutout(photo=it.getString("photo"),stamp=it.getInt("stamp"),x=it.f("x"),y=it.f("y"),
            size=it.f("size"),degrees=it.f("angle"),frame=it.getInt("frame")).apply {
            require(photo.isEmpty() || photo.matches(photoName))
            require(stamp in 0 until STAMP_COUNT && frame in 0 until FRAME_COUNT && size in .04f..2f)
            require(x in 0f..1f && y in 0f..10000f)
        }
    }
    return Entry(LocalDate.parse(getString("date")),getString("body"),getString("caption"),
        getInt("mood"),getInt("sky"),getInt("stamp"),getInt("paper"),items).apply {
        require(mood in -1 until MOOD_COUNT && sky in -1 until SKY_COUNT)
        require(stamp in -1 until STAMP_COUNT && paper in 0 until PAPER_COUNT && date.year in 1..9999)
    }
}
fun decode(bytes: ByteArray): Journal = JSONObject(String(bytes,Charsets.UTF_8)).run {
    val version = getInt("version")
    require(version in 1..2)
    val all = rows("entries").map { it.entry() }
    val map = all.associateBy { it.date }
    require(map.size == all.size)
    val covers = mutableMapOf<CoverPeriod,Cover>()
    if (version == 2) for (row in rows("covers")) {
        val period = CoverPeriod(row.getInt("year"),row.getInt("month"))
        require(period !in covers)
        val photos = if (!row.has("photos")) null else row.getJSONArray("photos").let { a ->
            require(a.length() <= period.limit)
            List(a.length()) { a.getString(it).also { name -> require(name.matches(photoName)) } }
        }
        covers[period] = Cover(row.getString("title"),photos)
    }
    Journal(if (has("start")) LocalDate.parse(getString("start")).also { require(it.year in 1..9999) } else null,
        getBoolean("feedback"),getBoolean("sound"),map,
        rows("trash").map { Removed(it.entry(),it.getLong("removed")) },covers)
}

fun Context.media(name: String) = File(noBackupFilesDir,name)
private const val INDEX = "journal.json"

internal fun Context.openJournal(now: Long): Journal {
    val index = media(INDEX)
    val backup = media("$INDEX.bak")
    val pending = media("$INDEX.new")
    // Older AtomicFile implementations keep the last committed copy in .bak. A .new
    // file is only a recovery candidate if no committed index exists. Validate first.
    val source = when {
        backup.exists() -> backup
        index.exists() -> index
        pending.exists() -> pending
        else -> {
            // A missing index alongside photos is not a fresh install.
            check(checkNotNull(noBackupFilesDir.list()).none { it.matches(photoName) })
            return Journal()
        }
    }
    val saved = decode(source.readBytes())
    if (source != index) Files.move(source.toPath(), index.toPath(), ATOMIC_MOVE)
    val current = saved.expire(now)
    if (current != saved) replaceJournal(saved, current)
    return current
}

private fun Context.persist(data: Journal, removed: Set<String> = emptySet()) {
    val bytes = data.encode()
    val file = AtomicFile(media(INDEX))
    val stream = file.startWrite()
    try { stream.write(bytes); file.finishWrite(stream) }
    catch (ex: Exception) { file.failWrite(stream); throw ex }

    // AtomicFile can report a failed rename only in logcat. Never reclaim media
    // until we have verified that the new index is actually on disk.
    check(file.baseFile.isFile && !media("$INDEX.new").exists() && !media("$INDEX.bak").exists())
    if (removed.isNotEmpty()) {
        check(file.baseFile.readBytes().contentEquals(bytes))
        removed.filter { it.matches(photoName) }.forEach { media(it).delete() }
    }
}

internal fun Context.replaceJournal(before: Journal, next: Journal, imports: List<String> = emptyList()) {
    // Only remove known references dropped by this edit, never sweep the directory.
    persist(next, (before.media() + imports) - next.media())
}

interface ArchiveState {
    var selected: LocalDate
    var level: Int
}

class DiaryModel(private val app: Application) : AndroidViewModel(app), ArchiveState {
    // Kept only in memory while the system file picker is in front.
    var pendingPassword: String? = null
    var pdfRange: Pair<LocalDate,LocalDate>? = null
    var book by mutableStateOf<Journal?>(null)
        private set
    var error by mutableStateOf<Int?>(null)
    var busy by mutableStateOf(false)
    var saved by mutableStateOf(true)
    var opened by mutableStateOf<LocalDate?>(null)
    internal var importSession by mutableStateOf<ImportSession?>(null)
    internal var coverDraft by mutableStateOf<CoverDraft?>(null)
        private set
    override var selected by mutableStateOf(LocalDate.now())
    override var level by mutableIntStateOf(0)
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var version = 0L
    private var writing: Long? = null
    private val pending = Runnable { flush() }
    init {
        work(R.string.error_read, { app.openJournal(System.currentTimeMillis()) }) { book = it }
    }
    fun <T> work(@androidx.annotation.StringRes problem: Int, action: ()->T, done: (T)->Unit) {
        if (busy) return
        busy = true
        worker.execute {
            try {
                val result = action()
                main.post { busy = false; done(result) }
            } catch (ex: Exception) {
                main.post { busy = false; error = problem }
            }
        }
    }
    fun change(next: Journal, immediately: Boolean = false) {
        book = next
        version++
        saved = false
        main.removeCallbacks(pending)
        if (immediately) flush() else main.postDelayed(pending,350)
    }
    fun flush() {
        main.removeCallbacks(pending)
        val snapshot = book ?: return
        // A pause during a cover save must not queue the previous book after the new one.
        if (saved || writing == version) return
        val current = version
        writing = current
        worker.execute {
            try {
                app.persist(snapshot)
                main.post {
                    if (writing == current) writing = null
                    if (version == current) saved = true
                }
            } catch (e: Exception) {
                main.post {
                    if (writing == current) writing = null
                    if (version == current) error = R.string.error_save
                }
            }
        }
    }
    internal fun editCover(period: CoverPeriod) {
        if (!busy) coverDraft = CoverDraft(period, book?.covers?.get(period) ?: Cover())
    }
    internal fun importCoverPhoto(uri: Uri) {
        val draft = coverDraft ?: return
        if (draft.full) return
        work(R.string.error_photo, { app.importPhoto(uri) }) { name ->
            draft.imports = draft.imports + name
            draft.toggle(name)
        }
    }
    internal fun closeCover(save: Boolean) {
        if (busy) return
        val draft = coverDraft ?: return
        if (save) {
            val next = requireNotNull(book).withCover(draft.period, draft.cover)
            purge(next, draft.imports) { coverDraft = null }
        } else {
            coverDraft = null
            worker.execute { draft.imports.forEach { app.media(it).delete() } }
        }
    }
    fun purge(next: Journal, imports: List<String> = emptyList(), done: () -> Unit = {}) {
        val before = book ?: return
        flush()
        work(R.string.error_change, {
            app.replaceJournal(before, next, imports)
        }) { book = next; saved = true; done() }
    }
    override fun onCleared() { flush(); worker.shutdown() }
}

fun Context.importPhoto(uri: Uri): String {
    val name = "${UUID.randomUUID()}.img"
    val f = media(name)
    try {
        contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
        require(loadPhoto(f,120) != null)
        return name
    } catch (e: Exception) { f.delete(); throw e }
}

fun Context.exportBook(book: Journal, uri: Uri, password: String) {
    val temp = File.createTempFile("riji", ".zip",cacheDir)
    try {
        ZipOutputStream(temp.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("journal.json")); zip.write(book.encode()); zip.closeEntry()
            for (name in book.media()) {
                zip.putNextEntry(ZipEntry(name))
                media(name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        Vault.write(temp,contentResolver.openOutputStream(uri,"wt")!!,password)
    } finally { temp.delete() }
}

// Validate everything before switching the live index. Keep current entries on date conflicts.
fun Context.restoreBook(current: Journal, uri: Uri, password: String): Pair<Journal,Int> {
    val temp = File.createTempFile("restore",".zip",cacheDir)
    val created = mutableListOf<File>()
    try {
        Vault.read(contentResolver.openInputStream(uri)!!,temp,password)
        val result = ZipFile(temp).use { zip ->
            val index = requireNotNull(zip.getEntry("journal.json"))
            require(index.size in 1..64L*1024*1024)
            val metadata = zip.getInputStream(index).use { it.readBytes() }
            require(metadata.size.toLong() == index.size && CRC32().apply { update(metadata) }.value == index.crc)
            val data = decode(metadata).expire(System.currentTimeMillis())
            val names = data.media().associateWith { name ->
                val item = requireNotNull(zip.getEntry(name))
                require(item.size in 1..noBackupFilesDir.usableSpace)
                val f = media("${UUID.randomUUID()}.img")
                created.add(f)
                val crc = CRC32()
                zip.getInputStream(item).use { input ->
                    CheckedInputStream(input,crc).use { checked -> f.outputStream().use { checked.copyTo(it) } }
                }
                require(crc.value == item.crc && loadPhoto(f,100) != null)
                f.name
            }
            current.mergeBackup(data,names,System.currentTimeMillis())
        }
        val retained = result.first.media()
        created.filterNot { it.name in retained }.forEach { it.delete() }
        persist(result.first)
        return result
    } catch (e: Exception) {
        created.forEach { it.delete() }
        throw e
    } finally { temp.delete() }
}
