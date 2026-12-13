package io.github.intelligent_storage.rebooxable.data

import java.io.File

/** Finds books in the Books folder (and its subfolders), plus books the BOOX Library knows elsewhere. */
object Books {
    val EXTENSIONS = setOf(
        "epub", "pdf", "mobi", "azw", "azw3", "fb2", "txt", "djvu", "djv",
        "cbz", "cbr", "chm", "rtf", "doc", "docx",
    )

    /** The Books folder, whatever its capitalization. */
    val booksRoot: File
        get() = BooxStore.storageRoot.listFiles()?.firstOrNull { it.isDirectory && it.name.equals("Books", ignoreCase = true) }
            ?: File(BooxStore.storageRoot, "Books")

    private val pdfPages = HashMap<String, Int?>()

    class Result(val books: List<Book>)

    fun scan(meta: Map<String, BooxStore.BookMeta>, prefs: Prefs, shelvesByPath: Map<String, Set<String>> = emptyMap()): Result {
        val books = ArrayList<Book>()
        val seen = HashSet<String>()

        fun bookFor(file: File, folderId: String?): Book {
            val m = meta[BooxStore.normalizePath(file.path)]
            val key = "book:${file.path}"
            // PDFs have fixed pages, so their page count is exact even before the reader saves one.
            val total = m?.total ?: if (file.extension.equals("pdf", true)) {
                pdfPages.getOrPut("${file.path}@${file.lastModified()}") { Thumbnails.pdfPageCount(file) }
            } else null
            return Book(
                path = file.path,
                title = m?.title?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension,
                folderId = folderId,
                modified = file.lastModified(),
                opened = maxOf(prefs.openedAt(key), m?.lastOpened ?: 0L),
                sizeBytes = file.length(),
                page = m?.page,
                totalPages = total,
                progress = m?.progress,
                shelves = shelvesByPath[BooxStore.normalizePath(file.path)] ?: emptySet(),
            )
        }

        // Books in subfolders of Books are found too. The subfolders themselves aren't
        // shown as folders: reBooxable's folders are BOOX Notes folders and Library
        // bookshelves, so each item lives in exactly one place.
        fun walk(dir: File, depth: Int) {
            if (depth > 12) return
            for (f in dir.listFiles() ?: return) {
                if (f.name.startsWith(".")) continue
                if (f.isDirectory) {
                    walk(f, depth + 1)
                } else if (f.extension.lowercase() in EXTENSIONS) {
                    books.add(bookFor(f, null))
                    seen.add(BooxStore.normalizePath(f.path))
                }
            }
        }
        walk(booksRoot, 0)

        // Books the BOOX library knows about elsewhere (e.g. Download) show at the top level.
        for (path in meta.keys) {
            if (path in seen) continue
            val f = File(path)
            if (f.isFile && f.extension.lowercase() in EXTENSIONS && !f.path.contains("/.")) {
                books.add(bookFor(f, null))
                seen.add(path)
            }
        }
        return Result(books)
    }

    /** Renames a book's file, keeping its extension. Returns the new path, or throws with a message. */
    fun rename(book: Book, newName: String): String {
        val clean = newName.trim().replace(Regex("""[\\/:*?"<>|]"""), "")
        require(clean.isNotEmpty() && !clean.startsWith(".")) { "Enter a name." }
        val file = File(book.path)
        val ext = file.extension
        val target = File(file.parentFile, if (ext.isEmpty()) clean else "$clean.$ext")
        if (target.path == file.path) return file.path
        require(!target.exists()) { "A file with that name already exists." }
        require(file.renameTo(target)) { "Couldn't rename the file. Is \"All files access\" on?" }
        return target.path
    }

    /** Deletes a book's file. Returns null on success, or an error message. */
    fun delete(book: Book): String? =
        if (File(book.path).delete()) null else "Couldn't delete the file. Is \"All files access\" on?"
}
