package io.github.intelligent_storage.rebooxable.data

/**
 * Builds the single folder tree reBooxable shows from BOOX Notes' folders and the
 * BOOX Library's bookshelves. Folders with the same path in both apps become one
 * folder: "Journal › 2021" in Notes and "journal › 2021 " in the Library match,
 * because names are compared ignoring capital letters and extra spaces.
 */
object Folders {
    class Tree(
        val folders: List<Folder>,
        /** BOOX Notes folder id -> reBooxable folder id. */
        val byNoteId: Map<String, String>,
        /** BOOX Library bookshelf id -> reBooxable folder id. */
        val byShelfId: Map<String, String>,
    )

    /** How a folder name is compared: case and extra spaces don't matter. */
    fun normalize(name: String): String = name.trim().replace(Regex("""\s+"""), " ").lowercase()

    /** The reBooxable folder id for a child named [name] inside [parentId] (null = top level). */
    fun childId(parentId: String?, name: String): String =
        if (parentId == null) normalize(name) else parentId + "/" + normalize(name)

    fun merge(noteFolders: List<RawFolder>, shelves: List<RawFolder>): Tree {
        val result = LinkedHashMap<String, Folder>()
        val byNote = HashMap<String, String>()
        val byShelf = HashMap<String, String>()

        fun add(raws: List<RawFolder>, isNote: Boolean, ids: MutableMap<String, String>) {
            val byId = raws.associateBy { it.id }
            val memo = HashMap<String, String?>()
            // Path of a raw folder, following its parents (and ignoring broken or circular links).
            fun keyOf(raw: RawFolder, depth: Int): String? {
                memo[raw.id]?.let { return it }
                if (depth > 32) return null
                val parent = raw.parentId?.let { byId[it] }
                val parentKey = if (parent == null) null else keyOf(parent, depth + 1) ?: return null
                val key = childId(parentKey, raw.name)
                memo[raw.id] = key
                val existing = result[key]
                result[key] = if (existing == null) {
                    Folder(key, raw.name.trim(), parentKey, if (isNote) raw.id else null, if (isNote) null else raw.id)
                } else if (isNote && existing.noteId == null) {
                    existing.copy(noteId = raw.id)
                } else if (!isNote && existing.shelfId == null) {
                    existing.copy(shelfId = raw.id)
                } else existing
                return key
            }
            for (raw in raws) keyOf(raw, 0)?.let { ids[raw.id] = it }
        }

        // Notes first, so its spelling of a name is the one shown.
        add(noteFolders, isNote = true, byNote)
        add(shelves, isNote = false, byShelf)
        return Tree(result.values.toList(), byNote, byShelf)
    }
}
