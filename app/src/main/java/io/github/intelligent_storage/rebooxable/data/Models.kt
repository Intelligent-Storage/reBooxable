package io.github.intelligent_storage.rebooxable.data

import io.github.intelligent_storage.rebooxable.format.BooxNotePages

enum class Kind { NOTE, BOOK }

/** A folder as BOOX Notes or the BOOX Library stores it (before merging). */
data class RawFolder(
    val id: String,
    val name: String,
    val parentId: String?,
)

/**
 * One folder on the reBooxable screen. It can be backed by a BOOX Notes folder
 * ([noteId]), a BOOX Library bookshelf ([shelfId]), or both: folders with the
 * same path in both apps ("Journal › 2021") are shown as one.
 *
 * [id] is the folder's normalized path, e.g. "journal/2021".
 */
data class Folder(
    val id: String,
    val name: String,
    val parentId: String?,
    val noteId: String? = null,
    val shelfId: String? = null,
    /** True for "Unsorted", which only exists on the reBooxable screen. */
    val virtual: Boolean = false,
) {
    companion object {
        const val UNSORTED_ID = "__unsorted__"
        val UNSORTED = Folder(UNSORTED_ID, "Unsorted", null, virtual = true)
    }
}

/** Anything that shows as a tile or list row. */
sealed interface Entry {
    val key: String
    val title: String
    val kind: Kind
    val folderId: String?
    val modified: Long
    val opened: Long
    val sizeBytes: Long
    /** Changes whenever the thumbnail needs redrawing. */
    val stamp: Long
    /** The reBooxable folders (Folder ids) this item is in. Empty means unfiled. */
    val folderIds: Set<String>
    /** When it was last opened or changed, whichever is later. */
    val lastUsed: Long get() = maxOf(opened, modified)
}

data class Notebook(
    val id: String,
    override val title: String,
    override val folderId: String?,
    override val modified: Long,
    override val opened: Long,
    override val sizeBytes: Long,
    val pages: List<String>,
    val files: BooxNotePages.NoteFiles,
    /** The page shown as the thumbnail: the one last written on. */
    val coverPage: String? = pages.lastOrNull(),
) : Entry {
    override val folderIds: Set<String> get() = setOfNotNull(folderId)
    override val key get() = "note:$id"
    override val kind get() = Kind.NOTE
    override val stamp get() = files.newestModified xor (coverPage?.hashCode()?.toLong() ?: 0L)
}

data class Book(
    val path: String,
    override val title: String,
    override val folderId: String?,
    override val modified: Long,
    override val opened: Long,
    override val sizeBytes: Long,
    /** Current page and total pages, when the BOOX reader saved them. */
    val page: Int?,
    val totalPages: Int?,
    /** Reading progress from 0 to 1, when known. */
    val progress: Float?,
    /** Bookshelves it's on: BOOX Library ids when read, reBooxable folder ids once merged. */
    val shelves: Set<String> = emptySet(),
) : Entry {
    override val folderIds: Set<String> get() = shelves
    override val key get() = "book:$path"
    override val kind get() = Kind.BOOK
    override val stamp get() = modified
    val extension get() = path.substringAfterLast('.', "").lowercase()
}

/** Something in the Trash: a notebook in BOOX Notes' recycle bin or a book in the Library's. */
data class TrashItem(
    val key: String,
    val title: String,
    val kind: Kind,
    val deletedAt: Long,
    val sizeBytes: Long,
    /** BOOX Notes id for notebooks, Library uuid for books. */
    val id: String,
    /** Where a book goes back to; for notebooks, the BOOX Notes folder it was in. */
    val origin: String?,
)

data class LibraryData(
    val trash: List<TrashItem> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val notebooks: List<Notebook> = emptyList(),
    val books: List<Book> = emptyList(),
    /** Short notes about anything that could not be read, shown in diagnostics. */
    val problems: List<String> = emptyList(),
    val loaded: Boolean = false,
)

enum class Scope(val label: String) { ALL("My files"), NOTEBOOKS("Notebooks"), BOOKS("Books"), FAVORITES("Favorites") }

enum class SortOrder(val label: String) {
    MODIFIED("Last modified"), OPENED("Last opened"), NAME("Alphabetical"), SIZE("File size")
}

enum class ViewMode { GRID, LIST }

/** What the top level of My files shows. */
enum class ShowMode(val label: String) {
    RECENT("Recent"),
    UNFILED("Unfiled only"),
    ALL("All items"),
}
