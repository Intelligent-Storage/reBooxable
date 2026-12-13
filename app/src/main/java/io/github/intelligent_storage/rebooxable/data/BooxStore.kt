package io.github.intelligent_storage.rebooxable.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Environment
import io.github.intelligent_storage.rebooxable.format.BooxNotePages
import io.github.intelligent_storage.rebooxable.format.Fleece
import java.io.File
import java.io.RandomAccessFile

/**
 * Reads the BOOX apps' own data from .ksync, read-only.
 *
 * The databases are Couchbase Lite stores (SQLite files whose document bodies
 * are Fleece-encoded). They're never opened in place: each read copies the
 * database and its write-ahead log into this app's cache and opens the copy,
 * so nothing BOOX owns is ever written to.
 */
object BooxStore {
    val storageRoot: File get() = Environment.getExternalStorageDirectory()
    val ksync: File get() = File(storageRoot, ".ksync")
    private val couch: File get() = File(ksync, "couch")
    private val documents: File get() = File(ksync, "document")
    private val points: File get() = File(ksync, "point")

    const val NOTES_SUFFIX = "-NOTE_TREE.cblite2"
    const val LIBRARY_SUFFIX = "-READER_LIBRARY.cblite2"

    class Doc(val id: String, val body: Map<String, Any?>) {
        fun str(key: String): String? = body[key] as? String
        fun long(key: String): Long? = when (val v = body[key]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull()
            else -> null
        }
        fun has(key: String) = body.containsKey(key)
    }

    class NotesData(
        val account: String?,
        val folders: List<RawFolder>,
        val notebooks: List<Notebook>,
        val problems: List<String>,
        /** Notebooks in BOOX Notes' recycle bin (status 0). */
        val trashed: List<TrashedNote> = emptyList(),
    )

    class TrashedNote(val id: String, val title: String, val parentId: String?, val deletedAt: Long, val sizeBytes: Long)

    // ------------------------------------------------------------------ databases

    /** Accounts that have a notes database, e.g. "share_user" when not signed in. */
    fun accounts(): List<String> =
        couch.listFiles()?.map { it.name }?.filter { it.endsWith(NOTES_SUFFIX) }?.map { it.removeSuffix(NOTES_SUFFIX) } ?: emptyList()

    /** Live documents of one database, or null if it can't be seen. */
    fun readDatabase(context: Context, name: String): List<Doc>? {
        val dir = File(couch, name)
        val db = File(dir, "db.sqlite3")
        if (!db.isFile) return null
        val wal = File(dir, "db.sqlite3-wal")
        val tmp = File(context.cacheDir, "cbl/$name").apply { deleteRecursively(); mkdirs() }
        val tmpDb = File(tmp, "db.sqlite3")
        val tmpWal = File(tmp, "db.sqlite3-wal")
        // BOOX may checkpoint its log while we copy; if the log header changed, copy again.
        for (attempt in 0 until 3) {
            val before = walHeader(wal)
            db.copyTo(tmpDb, overwrite = true)
            if (wal.isFile) wal.copyTo(tmpWal, overwrite = true) else tmpWal.delete()
            File(tmp, "db.sqlite3-shm").delete()
            val after = walHeader(wal)
            if (before.contentEquals(after)) break
        }
        return try {
            openAndRead(tmpDb)
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun walHeader(wal: File): ByteArray {
        if (!wal.isFile) return ByteArray(0)
        return try {
            RandomAccessFile(wal, "r").use { f ->
                val n = minOf(32L, f.length()).toInt()
                ByteArray(n).also { f.readFully(it) }
            }
        } catch (e: Exception) {
            ByteArray(0)
        }
    }

    private fun openAndRead(file: File): List<Doc> {
        val out = ArrayList<Doc>()
        // Opened read-write so SQLite can fold the copied log into the copy.
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { sql ->
            val shared: List<String> = try {
                sql.rawQuery("SELECT * FROM kv_info WHERE key = 'SharedKeys'", null).use { c ->
                    if (!c.moveToFirst()) emptyList() else {
                        val idx = c.getColumnIndex("body").let { if (it >= 0) it else 4 }
                        BooxNotePages.strings(Fleece.decode(c.getBlob(idx)))
                    }
                }
            } catch (e: Exception) {
                emptyList()
            }
            sql.rawQuery("SELECT key, flags, body FROM kv_default", null).use { c ->
                while (c.moveToNext()) {
                    if (c.getLong(1) and 1L != 0L) continue // deleted (tombstone)
                    val body = c.getBlob(2) ?: continue
                    if (body.isEmpty()) continue
                    val value = try { Fleece.decode(body, shared) } catch (e: Exception) { null }
                    if (value is Map<*, *>) {
                        val map = HashMap<String, Any?>(value.size)
                        for ((k, v) in value) if (k is String) map[k] = v
                        out.add(Doc(c.getString(0), map))
                    }
                }
            }
        }
        return out
    }

    // ------------------------------------------------------------------ notes

    fun readNotes(context: Context, prefs: Prefs): NotesData {
        val problems = ArrayList<String>()
        if (couch.listFiles() == null) {
            return NotesData(null, emptyList(), emptyList(), listOf("Can't list ${couch.path}. Is \"All files access\" on?"))
        }
        val candidates = accounts()
        if (candidates.isEmpty()) problems.add("No *$NOTES_SUFFIX database in ${couch.path}.")

        // Every account ever signed in keeps its own database; share_user holds notes
        // written while signed out. Prefer a real account, then share_user, then the
        // most recently edited.
        var best: Pair<String, List<Doc>>? = null
        var bestRank = longArrayOf(-1, -1)
        for (account in candidates) {
            val docs = try {
                readDatabase(context, account + NOTES_SUFFIX)
            } catch (e: Exception) {
                problems.add("Couldn't read notes for $account: ${e.message}")
                null
            } ?: continue
            val latest = docs.maxOfOrNull { it.long("updatedAt") ?: 0L } ?: -1L
            val rank = longArrayOf(if (latest < 0) 0 else if (account == "share_user") 1 else 2, latest)
            if (rank[0] > bestRank[0] || (rank[0] == bestRank[0] && rank[1] > bestRank[1])) {
                best = account to docs
                bestRank = rank
            }
        }
        val (account, docs) = best ?: return NotesData(null, emptyList(), emptyList(), problems)

        val live = docs.filter { it.str("uniqueId") != null && it.long("status") != 0L && it.body["_deleted"] != true }
        fun isFolder(d: Doc) = d.str("title") != null && d.long("type") == 0L && !d.has("commitId") && !d.has("modeType")

        val folders = live.filter(::isFolder).map {
            RawFolder(it.str("uniqueId")!!, it.str("title")!!, it.str("parentUniqueId")?.takeIf { p -> p.isNotEmpty() })
        }
        val notebooks = ArrayList<Notebook>()
        for (d in live) {
            if (isFolder(d)) continue
            val id = d.str("uniqueId")!!
            val hasFiles = File(documents, id).isDirectory || File(points, id).isDirectory
            if (!hasFiles && !d.has("pageNameList")) continue
            val files = listNoteFiles(id)
            @Suppress("UNCHECKED_CAST")
            val pnl = BooxNotePages.strings((d.body["pageNameList"] as? Map<String, Any?>)?.get("pageNameList"))
            val pages = BooxNotePages.pageOrder(files, pnl, d.long("activeScene") ?: -1L)
            var size = 0L
            for (path in files.points.values + files.shapes.values + files.pageModels.values + files.virtual.values) size += File(path).length()
            val updated = d.long("updatedAt") ?: 0L
            val opened = maxOf(prefs.openedAt("note:$id"), d.long("lastOpenTime") ?: 0L, d.long("lastAccess") ?: 0L)
            notebooks.add(
                Notebook(
                    id = id,
                    title = d.str("title")?.takeIf { it.isNotBlank() } ?: "Untitled",
                    folderId = d.str("parentUniqueId")?.takeIf { it.isNotEmpty() },
                    modified = maxOf(updated, files.newestModified),
                    opened = opened,
                    sizeBytes = size,
                    pages = pages,
                    files = files,
                    coverPage = lastWrittenPage(d, pages, files),
                )
            )
        }
        // The recycle bin: notebooks BOOX Notes marked removed (status 0) but still has.
        val trashed = docs.filter { d ->
            d.str("uniqueId") != null && d.long("status") == 0L && d.body["_deleted"] != true &&
                !isFolder(d) && d.long("type") == 1L
        }.map { d ->
            val id = d.str("uniqueId")!!
            val files = listNoteFiles(id)
            var size = 0L
            for (path in files.points.values + files.shapes.values + files.pageModels.values + files.virtual.values) size += File(path).length()
            TrashedNote(
                id = id,
                title = d.str("title")?.takeIf { it.isNotBlank() } ?: "Untitled",
                parentId = d.str("parentUniqueId")?.takeIf { it.isNotEmpty() },
                deletedAt = d.long("updatedAt") ?: 0L,
                sizeBytes = size,
            )
        }
        return NotesData(account, folders, notebooks, problems, trashed)
    }

    /**
     * The page last written on, for the notebook's thumbnail: from BOOX Notes' own record
     * of when each page last changed, or else from the newest stroke file of each page,
     * or else the last page.
     */
    private fun lastWrittenPage(d: Doc, pages: List<String>, files: BooxNotePages.NoteFiles): String? {
        if (pages.isEmpty()) return null
        val info = (d.body["notePageInfo"] as? Map<*, *>)?.get("pageInfoMap") as? Map<*, *>
        if (info != null) {
            fun changed(page: String) = ((info[page] as? Map<*, *>)?.get("lastModifyTime") as? Number)?.toLong() ?: 0L
            val best = pages.maxByOrNull { changed(it) }
            if (best != null && changed(best) > 0L) return best
        }
        val newest = HashMap<String, Long>()
        for ((name, path) in files.points + files.shapes) {
            val page = BooxNotePages.layer(name)
            val time = File(path).lastModified()
            if (time > (newest[page] ?: 0L)) newest[page] = time
        }
        for ((page, path) in files.pageModels) {
            val time = File(path).lastModified()
            if (time > (newest[page] ?: 0L)) newest[page] = time
        }
        return pages.filter { (newest[it] ?: 0L) > 0L }.maxByOrNull { newest[it] ?: 0L } ?: pages.last()
    }

    private fun listNoteFiles(id: String): BooxNotePages.NoteFiles {
        val files = BooxNotePages.NoteFiles()
        fun add(dir: File, into: MutableMap<String, String>) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile) {
                    into[f.name] = f.path
                    files.newestModified = maxOf(files.newestModified, f.lastModified())
                }
            }
        }
        val doc = File(documents, id)
        add(File(doc, "shape"), files.shapes)
        add(File(doc, "pageModel/pb"), files.pageModels)
        add(File(doc, "virtual/page/pb"), files.virtual)
        File(points, id).listFiles()?.forEach { layer -> if (layer.isDirectory) add(layer, files.points) }
        return files
    }

    // ------------------------------------------------------------------ reading progress

    class BookMeta(val title: String?, val page: Int?, val total: Int?, val progress: Float?, val lastOpened: Long)

    /** Reading progress the BOOX reader saved, keyed by normalized file path. */
    fun readLibrary(context: Context, account: String?, problems: MutableList<String>): Map<String, BookMeta> {
        val names = buildList {
            if (account != null) add(account + LIBRARY_SUFFIX)
            couch.listFiles()?.map { it.name }?.filter { it.endsWith(LIBRARY_SUFFIX) }?.let { addAll(it) }
        }.distinct()
        val out = HashMap<String, BookMeta>()
        for (name in names) {
            val docs = try { readDatabase(context, name) } catch (e: Exception) {
                problems.add("Couldn't read $name: ${e.message}"); null
            } ?: continue
            for (d in docs) {
                val path = d.str("nativeAbsolutePath") ?: continue
                if (d.body["_deleted"] == true) continue
                val key = normalizePath(path)
                if (out.containsKey(key)) continue
                var page: Int? = null
                var total: Int? = null
                var progress: Float? = null
                // Older BOOX libraries store progress as "current/total".
                d.str("progress")?.let { p ->
                    Regex("""(\d+)\s*/\s*(\d+)""").find(p)?.let { m ->
                        page = m.groupValues[1].toIntOrNull()
                        total = m.groupValues[2].toIntOrNull()
                    } ?: p.trimEnd('%').toFloatOrNull()?.let { f -> progress = if (f > 1f) f / 100f else f }
                }
                if (page == null) page = (d.long("currentPage") ?: d.long("pageIndex"))?.toInt()
                if (total == null) total = (d.long("totalPage") ?: d.long("totalPages") ?: d.long("pageCount"))?.toInt()
                if (progress == null && page != null && total != null && total!! > 0) progress = page!!.toFloat() / total!!
                val opened = d.long("lastAccess") ?: d.long("lastAccessTime") ?: d.long("lastOpenTime") ?: 0L
                out[key] = BookMeta(d.str("title"), page, total, progress, opened)
            }
        }
        return out
    }

    fun normalizePath(path: String): String {
        val root = storageRoot.path
        return path
            .replaceFirst(Regex("^/sdcard/"), "$root/")
            .replaceFirst(Regex("^/mnt/sdcard/"), "$root/")
            .replaceFirst(Regex("^/storage/self/primary/"), "$root/")
    }
}
