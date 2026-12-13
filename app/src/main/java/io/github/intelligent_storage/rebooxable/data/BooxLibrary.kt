package io.github.intelligent_storage.rebooxable.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import java.io.File

/**
 * Reads the BOOX Library through the content provider BOOX documents for other
 * apps (OnyxAndroidDemo, ReaderDemoActivity): content://com.onyx.content.database.ContentProvider.
 * It holds each book's reading progress and the Library's bookshelves. Read-only.
 *
 * Table and column names follow the ONYX data SDK (Metadata, Library,
 * MetadataCollection). Several spellings are accepted because they've varied
 * between firmware versions; diagnostics lists what this tablet actually has.
 */
object BooxLibrary {
    const val AUTHORITY = "com.onyx.content.database.ContentProvider"
    val TABLES = listOf("Metadata", "Library", "MetadataCollection")

    class Shelf(val id: String, val name: String, val parentId: String?)

    class Data(
        val shelves: List<Shelf> = emptyList(),
        /** Normalized book path -> ids of the shelves it's on. */
        val shelvesByPath: Map<String, Set<String>> = emptyMap(),
        /** Normalized book path -> reading progress and title. */
        val meta: Map<String, BooxStore.BookMeta> = emptyMap(),
    )

    fun isAvailable(context: Context): Boolean =
        context.packageManager.resolveContentProvider(AUTHORITY, 0) != null

    /** All rows of one table as column -> value, or null if it can't be read. */
    fun table(context: Context, name: String): List<Map<String, Any?>>? = try {
        context.contentResolver.query(Uri.parse("content://$AUTHORITY/$name"), null, null, null, null)?.use { c ->
            val rows = ArrayList<Map<String, Any?>>(c.count.coerceAtLeast(0))
            while (c.moveToNext()) {
                val row = HashMap<String, Any?>(c.columnCount)
                for (i in 0 until c.columnCount) {
                    row[c.getColumnName(i)] = when (c.getType(i)) {
                        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                        Cursor.FIELD_TYPE_STRING -> c.getString(i)
                        else -> null
                    }
                }
                rows.add(row)
            }
            rows
        }
    } catch (e: Exception) {
        null
    }

    private fun Map<String, Any?>.text(vararg keys: String): String? {
        for (k in keys) (this[k] as? String)?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun Map<String, Any?>.number(vararg keys: String): Long? {
        for (k in keys) when (val v = this[k]) {
            is Long -> return v
            is Double -> return v.toLong()
            is String -> v.toLongOrNull()?.let { return it }
        }
        return null
    }

    // ------------------------------------------------------------------ changes (bookshelves)

    private fun uri(table: String) = Uri.parse("content://$AUTHORITY/$table")

    private fun newId() = java.util.UUID.randomUUID().toString().replace("-", "")

    /**
     * Creates a bookshelf, shaped like the ones the Library makes itself (same
     * columns and values as the existing rows). Returns its id.
     */
    fun createShelf(context: Context, name: String, parentId: String?): String {
        val id = newId()
        val now = System.currentTimeMillis()
        val values = android.content.ContentValues().apply {
            put("idString", id)
            put("name", name)
            if (parentId != null) put("parentUniqueId", parentId) else putNull("parentUniqueId")
            put("createdAt", now)
            put("updatedAt", now)
            put("status", 0)
            put("syncStatus", 1)
            put("librarySource", 0)
            put("fetchSource", 0)
            put("encryptionType", 0)
        }
        context.contentResolver.insert(uri("Library"), values)
            ?: throw IllegalStateException("The BOOX Library didn't accept a new bookshelf.")
        val prefs = Prefs(context)
        prefs.createdShelves = prefs.createdShelves + id
        notifyChanged(context, "Library")
        return id
    }

    /**
     * Puts a book on exactly one bookshelf ([shelfId]), or on none when null. Each
     * book lives in one place, so it's taken off any other bookshelves first.
     */
    fun setShelf(context: Context, bookPath: String, shelfId: String?) {
        val resolver = context.contentResolver
        val paths = listOf(bookPath, BooxStore.normalizePath(bookPath)).distinct()
        for (p in paths) resolver.delete(uri("MetadataCollection"), "documentUniqueId = ?", arrayOf(p))
        if (shelfId == null) { notifyChanged(context, "MetadataCollection"); return }
        val now = System.currentTimeMillis()
        val values = android.content.ContentValues().apply {
            put("documentUniqueId", bookPath)
            put("libraryUniqueId", shelfId)
            put("uuid", newId())
            put("status", 0)
            put("createdAt", now)
            put("updatedAt", now)
        }
        resolver.insert(uri("MetadataCollection"), values)
            ?: throw IllegalStateException("The BOOX Library didn't accept the change.")
        notifyChanged(context, "MetadataCollection")
    }

    /**
     * Deletes bookshelves the way the Library does (LibraryDeleteRequest): each one, and
     * its book links, are marked deleted (status 1), which hides them. If the Library
     * won't take that change, the rows are removed instead.
     */
    fun deleteShelves(context: Context, shelfIds: Collection<String>) {
        val resolver = context.contentResolver
        val now = System.currentTimeMillis()
        for (id in shelfIds) {
            val links = android.content.ContentValues().apply { put("status", 1); put("updatedAt", now) }
            val linked = runCatching { resolver.update(uri("MetadataCollection"), links, "libraryUniqueId = ?", arrayOf(id)) }.getOrDefault(0)
            if (linked <= 0) runCatching { resolver.delete(uri("MetadataCollection"), "libraryUniqueId = ?", arrayOf(id)) }
            val shelf = android.content.ContentValues().apply { put("status", 1); put("updatedAt", now) }
            val marked = runCatching { resolver.update(uri("Library"), shelf, "idString = ?", arrayOf(id)) }.getOrDefault(0)
            if (marked <= 0) {
                val removed = resolver.delete(uri("Library"), "idString = ?", arrayOf(id))
                if (removed <= 0) throw IllegalStateException("The BOOX Library didn't accept the change.")
            }
        }
        notifyChanged(context, "Library")
        notifyChanged(context, "MetadataCollection")
    }

    /** Renames a bookshelf. */
    fun renameShelf(context: Context, shelfId: String, name: String) {
        val values = android.content.ContentValues().apply { put("name", name); put("updatedAt", System.currentTimeMillis()) }
        if (context.contentResolver.update(uri("Library"), values, "idString = ?", arrayOf(shelfId)) <= 0) {
            throw IllegalStateException("The BOOX Library didn't accept the new name.")
        }
        notifyChanged(context, "Library")
    }

    /** Moves a bookshelf (with everything on it) into another one, or to the top level. */
    fun moveShelf(context: Context, shelfId: String, newParentId: String?) {
        val values = android.content.ContentValues().apply {
            if (newParentId != null) put("parentUniqueId", newParentId) else putNull("parentUniqueId")
            put("updatedAt", System.currentTimeMillis())
        }
        if (context.contentResolver.update(uri("Library"), values, "idString = ?", arrayOf(shelfId)) <= 0) {
            throw IllegalStateException("The BOOX Library didn't accept the move.")
        }
        notifyChanged(context, "Library")
    }

    // ------------------------------------------------------------------ recycle bin (books)
    //
    // Works like the Library's own Delete (SelectedMetadataDeleteFromMultipleLibraryRequest
    // and LibraryRecycleBinUtils): the file moves to /storage/emulated/0/.LibraryRecycleBin,
    // named by the book's Metadata uuid, the book's Metadata row gets status 1, and its
    // bookshelf links status 1. Restoring reverses all three, so the book also returns
    // to its folder. The Library's own Recycle bin shows the same books.

    /** Where the Library keeps deleted book files. */
    val recycleBin: File get() = File(BooxStore.storageRoot, ".LibraryRecycleBin")

    class TrashedBook(val uuid: String, val title: String, val originalPath: String, val sizeBytes: Long, val deletedAt: Long)

    /** The book's Metadata row (not deleted), or null if the Library doesn't know the book. */
    private fun metadataFor(context: Context, path: String): Map<String, Any?>? {
        val wanted = setOf(path, BooxStore.normalizePath(path))
        return table(context, "Metadata")?.firstOrNull { row ->
            (row.number("status") ?: 0L) == 0L &&
                listOf("nativeAbsolutePath", "nocasePath", "idString").any { k -> (row[k] as? String)?.let { it in wanted || BooxStore.normalizePath(it) in wanted } == true }
        }
    }

    /** True if the Library knows this book, so it can go to the recycle bin. */
    fun canTrash(context: Context, path: String): Boolean =
        isAvailable(context) && metadataFor(context, path)?.get("uuid") is String

    /** Moves a book to the Library's recycle bin. */
    fun trashBook(context: Context, path: String) {
        val row = metadataFor(context, path) ?: throw IllegalStateException("The BOOX Library doesn't know this book yet.")
        val uuid = row["uuid"] as? String ?: throw IllegalStateException("The BOOX Library doesn't know this book yet.")
        val source = File(path)
        val target = File(recycleBin.apply { mkdirs() }, uuid)
        if (target.exists()) target.delete()
        if (!moveFile(source, target)) throw IllegalStateException("Couldn't move the file to the recycle bin.")
        val now = System.currentTimeMillis()
        val values = android.content.ContentValues().apply {
            put("status", 1); put("encryptionType", 0); put("digest", ""); put("updatedAt", now)
        }
        val updated = runCatching { context.contentResolver.update(uri("Metadata"), values, "uuid = ?", arrayOf(uuid)) }.getOrDefault(0)
        if (updated <= 0) {
            moveFile(target, source) // put it back, nothing changed
            throw IllegalStateException("The BOOX Library didn't accept the change.")
        }
        val links = android.content.ContentValues().apply { put("status", 1); put("updatedAt", now) }
        for (p in setOf(path, BooxStore.normalizePath(path))) {
            runCatching { context.contentResolver.update(uri("MetadataCollection"), links, "documentUniqueId = ?", arrayOf(p)) }
        }
        notifyChanged(context, "Metadata")
        notifyChanged(context, "MetadataCollection")
    }

    /** Books in the Library's recycle bin. */
    fun trashedBooks(context: Context): List<TrashedBook> {
        if (!isAvailable(context)) return emptyList()
        return (table(context, "Metadata") ?: emptyList()).mapNotNull { row ->
            if ((row.number("status") ?: 0L) != 1L) return@mapNotNull null
            val uuid = row["uuid"] as? String ?: return@mapNotNull null
            val file = File(recycleBin, uuid)
            if (!file.isFile) return@mapNotNull null
            val path = row.text("nocasePath", "nativeAbsolutePath") ?: return@mapNotNull null
            TrashedBook(
                uuid = uuid,
                title = row.text("title", "name") ?: File(path).nameWithoutExtension,
                originalPath = path,
                sizeBytes = file.length(),
                deletedAt = row.number("updatedAt") ?: file.lastModified(),
            )
        }
    }

    /** Puts a book back where it was, on its bookshelf. Throws with a message if it can't. */
    fun restoreBook(context: Context, book: TrashedBook) {
        val source = File(recycleBin, book.uuid)
        val target = File(book.originalPath)
        if (!source.isFile) throw IllegalStateException("The file is no longer in the recycle bin.")
        if (target.exists()) throw IllegalStateException("There's already a file called “${target.name}” where it was.")
        target.parentFile?.mkdirs()
        if (!moveFile(source, target)) throw IllegalStateException("Couldn't move the file back.")
        val now = System.currentTimeMillis()
        val values = android.content.ContentValues().apply { put("status", 0); put("updatedAt", now) }
        context.contentResolver.update(uri("Metadata"), values, "uuid = ?", arrayOf(book.uuid))
        val links = android.content.ContentValues().apply { put("status", 0); put("updatedAt", now) }
        for (p in setOf(book.originalPath, BooxStore.normalizePath(book.originalPath))) {
            runCatching { context.contentResolver.update(uri("MetadataCollection"), links, "documentUniqueId = ?", arrayOf(p)) }
        }
        notifyChanged(context, "Metadata")
        notifyChanged(context, "MetadataCollection")
    }

    /** Deletes a book from the recycle bin for good: the file and its Library records. */
    fun purgeBook(context: Context, book: TrashedBook) {
        File(recycleBin, book.uuid).delete()
        runCatching { context.contentResolver.delete(uri("Metadata"), "uuid = ?", arrayOf(book.uuid)) }
        for (p in setOf(book.originalPath, BooxStore.normalizePath(book.originalPath))) {
            runCatching { context.contentResolver.delete(uri("MetadataCollection"), "documentUniqueId = ?", arrayOf(p)) }
        }
        notifyChanged(context, "Metadata")
        notifyChanged(context, "MetadataCollection")
    }

    /** Renames, or copies and deletes when the two places are on different storage. */
    private fun moveFile(from: File, to: File): Boolean {
        if (from.renameTo(to)) return true
        return try {
            from.copyTo(to, overwrite = false)
            from.delete()
            true
        } catch (e: Exception) {
            to.delete()
            false
        }
    }

    /** Tells anything watching the Library's data (the Library app itself) that it changed. */
    private fun notifyChanged(context: Context, table: String) {
        runCatching { context.contentResolver.notifyChange(uri(table), null) }
        runCatching { context.contentResolver.notifyChange(Uri.parse("content://$AUTHORITY"), null) }
    }

    fun read(context: Context, problems: MutableList<String>): Data {
        if (!isAvailable(context)) {
            problems.add("BOOX library provider ($AUTHORITY) not found.")
            return Data()
        }
        val metadata = table(context, "Metadata") ?: emptyList<Map<String, Any?>>().also { problems.add("Couldn't read BOOX library Metadata.") }

        // Book records: their ids (any of several id columns) -> path, plus progress.
        val pathById = HashMap<String, String>()
        val meta = HashMap<String, BooxStore.BookMeta>()
        for (row in metadata) {
            val raw = row.text("nativeAbsolutePath", "path", "filePath") ?: continue
            val path = BooxStore.normalizePath(raw)
            for (idKey in listOf("idString", "uniqueId", "hashTag", "documentUniqueId", "_id", "id")) {
                row[idKey]?.toString()?.takeIf { it.isNotBlank() }?.let { pathById[it] = path }
            }
            var page: Int? = null
            var total: Int? = null
            var progress: Float? = null
            row.text("progress")?.let { p ->
                val m = Regex("""(\d+)\s*/\s*(\d+)""").find(p)
                if (m != null) {
                    page = m.groupValues[1].toIntOrNull()
                    total = m.groupValues[2].toIntOrNull()
                } else {
                    p.trimEnd('%').toFloatOrNull()?.let { f -> progress = if (f > 1f) f / 100f else f }
                }
            }
            val t = total
            val pg = page
            if (progress == null && pg != null && t != null && t > 0) progress = pg.toFloat() / t
            meta[path] = BooxStore.BookMeta(
                title = row.text("title", "name"),
                page = pg,
                total = t,
                progress = progress,
                lastOpened = row.number("lastAccess", "lastAccessTime", "lastOpenTime") ?: 0L,
            )
        }

        // Bookshelves. The Library doesn't erase a bookshelf you delete: it marks it
        // (status other than 0) and hides it, along with everything inside it. reBooxable
        // hides the same ones, so it shows exactly the bookshelves the Library shows.
        val allShelves = (table(context, "Library") ?: emptyList()).mapNotNull { row ->
            val id = row.text("idString", "uniqueId") ?: row.number("_id", "id")?.toString() ?: return@mapNotNull null
            val name = row.text("name", "title") ?: return@mapNotNull null
            val deleted = (row.number("status") ?: 0L) != 0L
            Pair(Shelf(id, name, row.text("parentUniqueId", "parentId")?.takeIf { it != id }), deleted)
        }
        val byId = allShelves.associateBy { it.first.id }
        fun visible(id: String, depth: Int = 0): Boolean {
            val (shelf, deleted) = byId[id] ?: return false
            if (deleted || depth > 32) return false
            val parent = shelf.parentId ?: return true
            return visible(parent, depth + 1)
        }
        val shelves = allShelves.map { it.first }.filter { visible(it.id) }
        val hidden = allShelves.size - shelves.size
        if (hidden > 0) problems.add("Info: $hidden deleted bookshelves (or ones inside them) hidden, as the Library does.")
        val shelfIds = shelves.map { it.id }.toHashSet()

        // Which book is on which shelf.
        val byPath = HashMap<String, MutableSet<String>>()
        for (row in table(context, "MetadataCollection") ?: emptyList()) {
            val shelf = row.text("libraryUniqueId", "libraryId", "libraryIdString")
                ?: row.number("libraryUniqueId", "libraryId")?.toString() ?: continue
            if (shelf !in shelfIds) continue
            // A book taken off a shelf can also be marked rather than erased.
            if ((row.number("status") ?: 0L) != 0L) continue
            val doc = row.text("documentUniqueId", "metadataUniqueId", "documentId", "metadataIdString")
                ?: row.number("documentUniqueId", "metadataId")?.toString() ?: continue
            val path = pathById[doc] ?: continue
            byPath.getOrPut(path) { HashSet() }.add(shelf)
        }
        return Data(shelves, byPath, meta)
    }
}
