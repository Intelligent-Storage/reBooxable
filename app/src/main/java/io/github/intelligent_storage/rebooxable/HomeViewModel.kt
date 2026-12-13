package io.github.intelligent_storage.rebooxable

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.intelligent_storage.rebooxable.data.Apps
import io.github.intelligent_storage.rebooxable.data.Book
import io.github.intelligent_storage.rebooxable.data.Books
import io.github.intelligent_storage.rebooxable.data.BooxLibrary
import io.github.intelligent_storage.rebooxable.data.BooxNotesService
import io.github.intelligent_storage.rebooxable.data.BooxStore
import io.github.intelligent_storage.rebooxable.data.Entry
import io.github.intelligent_storage.rebooxable.data.Folder
import io.github.intelligent_storage.rebooxable.data.Folders
import io.github.intelligent_storage.rebooxable.data.RawFolder
import io.github.intelligent_storage.rebooxable.data.Kind
import io.github.intelligent_storage.rebooxable.data.TrashItem
import io.github.intelligent_storage.rebooxable.data.LibraryData
import io.github.intelligent_storage.rebooxable.data.Notebook
import io.github.intelligent_storage.rebooxable.data.Prefs
import io.github.intelligent_storage.rebooxable.data.Scope
import io.github.intelligent_storage.rebooxable.data.ShowMode
import io.github.intelligent_storage.rebooxable.data.SortOrder
import io.github.intelligent_storage.rebooxable.data.ViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class DeviceStatus(val batteryPercent: Int = -1, val charging: Boolean = false, val wifi: WifiState = WifiState.OFF)

enum class WifiState(val label: String) { OFF("Off"), ON("Not connected"), CONNECTED("Connected") }

data class UiState(
    val scope: Scope = Scope.ALL,
    /** Folders opened from the current scope's top level, innermost last. */
    val path: List<Folder> = emptyList(),
    val query: String? = null,
    val sort: SortOrder = SortOrder.MODIFIED,
    val view: ViewMode = ViewMode.GRID,
    val thumbSize: Float = 120f,
    val favorites: Set<String> = emptySet(),
    val show: ShowMode = ShowMode.RECENT,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val loadLock = Mutex()

    private val _library = MutableStateFlow(LibraryData())
    val library: StateFlow<LibraryData> = _library.asStateFlow()

    private val _ui = MutableStateFlow(
        UiState(sort = prefs.sort, view = prefs.view, thumbSize = prefs.thumbSize, favorites = prefs.favorites, show = prefs.show)
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _status = MutableStateFlow(DeviceStatus())
    val status: StateFlow<DeviceStatus> = _status.asStateFlow()

    private val _booxApps = MutableStateFlow<Map<Apps.BooxApp, ComponentName?>>(emptyMap())
    /** Where each BOOX screen in the side menu lives on this firmware (null = not found). */
    val booxApps: StateFlow<Map<Apps.BooxApp, ComponentName?>> = _booxApps.asStateFlow()

    private val _booxIcons = MutableStateFlow<Map<Apps.BooxApp, Bitmap?>>(emptyMap())
    /** Colored icons for the BOOX entries in the side menu. */
    val booxIcons: StateFlow<Map<Apps.BooxApp, Bitmap?>> = _booxIcons.asStateFlow()

    private val _hasAccess = MutableStateFlow(Environment.isExternalStorageManager())
    val hasAccess: StateFlow<Boolean> = _hasAccess.asStateFlow()

    // ------------------------------------------------------------------ watching for changes

    /**
     * Files copied over USB (or deleted, or added by another app) show up in
     * Android's media index, and the BOOX Library announces its own changes. Either
     * one triggers a refresh, so the home screen updates without pressing Home.
     */
    private var pendingRefresh: kotlinx.coroutines.Job? = null
    private val changes = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            // Copies arrive as bursts of changes; wait for them to settle.
            pendingRefresh?.cancel()
            pendingRefresh = viewModelScope.launch {
                delay(2_000)
                refresh()
            }
        }
    }

    init {
        val resolver = app.contentResolver
        runCatching {
            resolver.registerContentObserver(android.provider.MediaStore.Files.getContentUri("external"), true, changes)
        }
        runCatching {
            resolver.registerContentObserver(android.net.Uri.parse("content://${BooxLibrary.AUTHORITY}"), true, changes)
        }
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(changes) }
        super.onCleared()
    }

    // ------------------------------------------------------------------ loading

    @Volatile private var reloadAgain = false

    /** Re-reads notes and books. Called whenever the home screen comes back. */
    fun refresh() {
        _hasAccess.value = Environment.isExternalStorageManager()
        updateStatus()
        if (!_hasAccess.value) return
        viewModelScope.launch(Dispatchers.IO) {
            // If a load is already running, it may have missed this change (a file still
            // copying over USB, say), so ask it to load once more when it finishes.
            if (loadLock.isLocked) { reloadAgain = true; return@launch }
            do {
                reloadAgain = false
                reload()
            } while (reloadAgain)
        }
    }

    /** Reads everything again and waits until it's done. */
    private suspend fun reload() = withContext(Dispatchers.IO) {
            loadLock.withLock {
                val context = getApplication<Application>()
                _booxApps.value = Apps.BooxApp.entries.associateWith { runCatching { Apps.find(context, it) }.getOrNull() }
                if (_booxIcons.value.isEmpty()) {
                    _booxIcons.value = Apps.BooxApp.entries.associateWith { app ->
                        runCatching { Apps.menuIcon(context, app, _booxApps.value[app])?.toBitmap(144, 144) }.getOrNull()
                    }
                }
                val problems = ArrayList<String>()
                val notes = try {
                    BooxStore.readNotes(context, prefs)
                } catch (e: Exception) {
                    problems.add("Notes: $e"); null
                }
                notes?.problems?.let { problems.addAll(it) }
                val ksyncMeta = try {
                    BooxStore.readLibrary(context, notes?.account, problems)
                } catch (e: Exception) {
                    problems.add("Library: $e"); emptyMap()
                }
                // The BOOX Library itself: reading progress and bookshelves.
                val library = try {
                    BooxLibrary.read(context, problems)
                } catch (e: Exception) {
                    problems.add("BOOX Library: $e"); BooxLibrary.Data()
                }
                val meta = ksyncMeta + library.meta
                val books = try {
                    Books.scan(meta, prefs, library.shelvesByPath)
                } catch (e: Exception) {
                    problems.add("Books: $e"); null
                }
                // One folder tree from BOOX Notes' folders and the Library's bookshelves.
                val tree = Folders.merge(
                    notes?.folders ?: emptyList(),
                    library.shelves.map { RawFolder(it.id, it.name, it.parentId) },
                )
                val notebooks = (notes?.notebooks ?: emptyList()).map { nb ->
                    nb.copy(folderId = nb.folderId?.let { tree.byNoteId[it] })
                }
                val bookList = (books?.books ?: emptyList()).map { b ->
                    b.copy(shelves = b.shelves.mapNotNull { tree.byShelfId[it] }.toSet())
                }
                notes?.notebooks?.let { checkDirectOpen(it) }
                liveNoteFolders = (notes?.folders ?: emptyList()).map { it.id }.toHashSet()
                val trashedBooks = runCatching { BooxLibrary.trashedBooks(context) }.getOrElse {
                    problems.add("Recycle bin: $it"); emptyList()
                }
                trashedBookRecords = trashedBooks.associateBy { it.uuid }
                val trash = (notes?.trashed ?: emptyList()).map {
                    TrashItem("trash-note:${it.id}", it.title, Kind.NOTE, it.deletedAt, it.sizeBytes, it.id, it.parentId)
                } + trashedBooks.map {
                    TrashItem("trash-book:${it.uuid}", it.title, Kind.BOOK, it.deletedAt, it.sizeBytes, it.uuid, it.originalPath)
                }
                _library.value = LibraryData(
                    trash = trash.sortedByDescending { it.deletedAt },
                    folders = tree.folders,
                    notebooks = notebooks,
                    books = bookList,
                    problems = problems,
                    loaded = true,
                )
            }
    }

    fun updateStatus() {
        val context = getApplication<Application>()
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifi = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> WifiState.CONNECTED
            wifiManager?.isWifiEnabled == true -> WifiState.ON
            else -> WifiState.OFF
        }
        _status.value = DeviceStatus(if (level >= 0 && scale > 0) level * 100 / scale else -1, plugged, wifi)
    }

    // ------------------------------------------------------------------ navigation and settings

    fun setScope(scope: Scope) = _ui.update { it.copy(scope = scope, path = emptyList(), query = null) }

    fun openFolder(folder: Folder) = _ui.update { it.copy(path = it.path + folder, query = null) }

    /** Returns false when already at the top, so the system Back does nothing on a home screen. */
    fun back(): Boolean {
        val s = _ui.value
        return when {
            s.query != null -> { _ui.update { it.copy(query = null) }; true }
            s.path.isNotEmpty() -> { _ui.update { it.copy(path = it.path.dropLast(1)) }; true }
            else -> false
        }
    }

    /** Jumps back to a point on the folder path: 0 = the top, 1 = the first folder, ... */
    fun goToDepth(depth: Int) = _ui.update { it.copy(path = it.path.take(depth), query = null) }

    fun goHome() = _ui.update { it.copy(scope = Scope.ALL, path = emptyList(), query = null) }

    private val _homePresses = MutableStateFlow(0)
    /** Goes up by one each time Home is pressed while this screen is showing. */
    val homePresses: StateFlow<Int> = _homePresses.asStateFlow()

    fun onHomePressed() {
        goHome()
        _homePresses.value++
    }

    fun setQuery(q: String?) = _ui.update { it.copy(query = q) }

    fun setSort(sort: SortOrder) { prefs.sort = sort; _ui.update { it.copy(sort = sort) } }

    fun setShow(show: ShowMode) { prefs.show = show; _ui.update { it.copy(show = show, path = emptyList()) } }

    fun setView(view: ViewMode) { prefs.view = view; _ui.update { it.copy(view = view) } }

    fun setThumbSize(size: Float) { prefs.thumbSize = size; _ui.update { it.copy(thumbSize = size) } }

    fun toggleFavorite(entry: Entry) {
        val favs = _ui.value.favorites.toMutableSet()
        if (!favs.add(entry.key)) favs.remove(entry.key)
        prefs.favorites = favs
        _ui.update { it.copy(favorites = favs) }
    }

    fun markOpened(entry: Entry) = prefs.markOpened(entry.key)

    // ------------------------------------------------------------------ opening notebooks

    private val _notice = MutableStateFlow<String?>(null)
    /** A one-off message for the user, shown as a dialog. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun dismissNotice() { _notice.value = null }

    fun showNotice(message: String) { _notice.value = message }

    /** Opens this exact notebook in BOOX Notes, or the Notes app if that isn't possible. */
    fun openNotebook(notebook: Notebook) {
        val context = getApplication<Application>()
        prefs.markOpened(notebook.key)
        if (prefs.directNotes) {
            prefs.pendingCheck = Prefs.PendingCheck(notebook.title, true, System.currentTimeMillis(), knownNotebookIds())
            if (Apps.openNoteDirectly(context, notebook.id, notebook.title)) return
            prefs.pendingCheck = null
        }
        Apps.openBoox(context, Apps.BooxApp.NOTES)
    }

    /**
     * Starts a new notebook straight in the writing screen. Inside a folder, it goes
     * into that folder's BOOX Notes folder, which is created first if the folder so
     * far only exists as a bookshelf.
     */
    fun newNotebook() {
        val context = getApplication<Application>()
        val folder = _ui.value.path.lastOrNull()?.takeUnless { it.virtual }
        if (!prefs.directNotes) {
            Apps.openBoox(context, Apps.BooxApp.NOTES)
            return
        }
        viewModelScope.launch {
            val notesFolder = if (folder == null) null else try {
                ensureNoteFolder(folder.id)
            } catch (e: Exception) {
                _notice.value = "Couldn't make the “${folder.name}” folder in BOOX Notes (${e.message}). The notebook goes in My files instead."
                null
            }
            val title = "Notebook " + java.text.SimpleDateFormat("yyyy-MM-dd HH.mm", java.util.Locale.getDefault()).format(java.util.Date())
            prefs.pendingCheck = Prefs.PendingCheck(title, false, System.currentTimeMillis(), knownNotebookIds())
            if (Apps.openNoteDirectly(context, null, title, notesFolder)) return@launch
            prefs.pendingCheck = null
            Apps.openBoox(context, Apps.BooxApp.NOTES)
        }
    }

    // ------------------------------------------------------------------ folders

    private val _busy = MutableStateFlow<String?>(null)
    /** A short "Creating folder…" style message while BOOX does something for us. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private fun folder(id: String): Folder? = _library.value.folders.firstOrNull { it.id == id }

    /** The BOOX Notes folder behind a reBooxable folder, creating it (and its parents) if needed. */
    private suspend fun ensureNoteFolder(id: String): String {
        val f = folder(id) ?: throw IllegalStateException("that folder no longer exists")
        f.noteId?.let { return it }
        val parent = f.parentId?.let { ensureNoteFolder(it) }
        BooxNotesService.createFolder(getApplication(), f.name, parent)
        reload()
        return folder(id)?.noteId ?: throw IllegalStateException("BOOX Notes didn't create it")
    }

    /** The Library bookshelf behind a reBooxable folder, creating it (and its parents) if needed. */
    private suspend fun ensureShelf(id: String): String {
        val f = folder(id) ?: throw IllegalStateException("that folder no longer exists")
        f.shelfId?.let { return it }
        val parent = f.parentId?.let { ensureShelf(it) }
        withContext(Dispatchers.IO) { BooxLibrary.createShelf(getApplication(), f.name, parent) }
        reload()
        return folder(id)?.shelfId ?: throw IllegalStateException("the BOOX Library didn't create it")
    }

    /**
     * Makes a folder in the current place, as both a BOOX Notes folder and a Library
     * bookshelf with the same name. Returns an error to show in the dialog, or null.
     */
    fun createFolder(name: String): String? {
        val clean = name.trim().replace(Regex("""\s+"""), " ")
        if (clean.isEmpty()) return "Enter a folder name."
        if (clean.contains('/')) return "Folder names can't contain “/”."
        val parent = _ui.value.path.lastOrNull()?.takeUnless { it.virtual }
        val id = Folders.childId(parent?.id, clean)
        if (folder(id) != null) return "There's already a folder called “$clean” here."
        viewModelScope.launch {
            _busy.value = "Creating “$clean”…"
            val problems = ArrayList<String>()
            try {
                try {
                    val notesParent = parent?.let { ensureNoteFolder(it.id) }
                    BooxNotesService.createFolder(getApplication(), clean, notesParent)
                } catch (e: Exception) {
                    problems.add("BOOX Notes: ${e.message}")
                }
                try {
                    val shelfParent = parent?.let { ensureShelf(it.id) }
                    withContext(Dispatchers.IO) { BooxLibrary.createShelf(getApplication(), clean, shelfParent) }
                } catch (e: Exception) {
                    problems.add("BOOX Library: ${e.message}")
                }
                reload()
                val made = folder(id)
                val missing = buildList {
                    if (made?.noteId == null) add("a folder in BOOX Notes")
                    if (made?.shelfId == null) add("a bookshelf in the BOOX Library")
                }
                if (missing.isNotEmpty()) {
                    _notice.value = "“$clean” couldn't be made as ${missing.joinToString(" or ")}." +
                        (if (problems.isNotEmpty()) "\n\n" + problems.joinToString("\n") else "") +
                        (if (made != null) "\n\nThe folder still works in reBooxable; the missing part is created when something goes in." else "")
                }
            } finally {
                _busy.value = null
            }
        }
        return null
    }

    /** Moves a notebook or book into a folder ([folderId]), or out of all folders when null. */
    fun move(entry: Entry, folderId: String?) {
        val target = folderId?.let { folder(it) }
        viewModelScope.launch {
            _busy.value = "Moving “${entry.title}”…"
            try {
                when (entry) {
                    is Notebook -> {
                        val notesFolder = target?.let { ensureNoteFolder(it.id) }
                        BooxNotesService.move(getApplication(), entry, notesFolder)
                    }
                    is Book -> {
                        val shelf = target?.let { ensureShelf(it.id) }
                        withContext(Dispatchers.IO) { BooxLibrary.setShelf(getApplication(), entry.path, shelf) }
                    }
                }
                reload()
                val now = (_library.value.notebooks + _library.value.books).firstOrNull { it.key == entry.key }
                if (now != null && now.folderIds != setOfNotNull(folderId)) {
                    _notice.value = "“${entry.title}” didn't move. " +
                        if (entry is Notebook) "You can move it in BOOX Notes instead." else "You can move it in the BOOX Library instead."
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't move “${entry.title}”: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------------ deleting folders

    /** Everything inside a folder, including inside the folders within it. */
    class FolderContents(val notebooks: List<Notebook>, val books: List<Book>, val folders: List<Folder>) {
        val isEmpty get() = notebooks.isEmpty() && books.isEmpty() && folders.isEmpty()
    }

    fun folderContents(folder: Folder): FolderContents {
        val lib = _library.value
        val children = lib.folders.groupBy { it.parentId }
        val inside = ArrayList<Folder>()
        fun walk(id: String, depth: Int) {
            if (depth > 32) return
            for (c in children[id].orEmpty()) { inside.add(c); walk(c.id, depth + 1) }
        }
        walk(folder.id, 0)
        val ids = inside.map { it.id }.toHashSet() + folder.id
        return FolderContents(
            notebooks = lib.notebooks.filter { it.folderId in ids },
            books = lib.books.filter { b -> b.folderIds.any { it in ids } },
            folders = inside,
        )
    }

    /**
     * Deletes a folder: its BOOX Notes folder and its Library bookshelf (and any folders
     * within it). With [deleteContents] false, the notebooks and books inside are first
     * moved to the folder's parent (or My files); with true, notebooks go to BOOX Notes'
     * recycle bin and book files are deleted.
     */
    fun deleteFolder(target: Folder, deleteContents: Boolean) {
        if (target.virtual) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Deleting “${target.name}”…"
            try {
                val contents = folderContents(target)
                val parent = target.parentId?.let { folder(it) }
                val problems = ArrayList<String>()

                if (!deleteContents) {
                    // Move everything up one level first, so nothing is lost with the folder.
                    if (contents.notebooks.isNotEmpty()) {
                        val notesParent = parent?.let { ensureNoteFolder(it.id) }
                        BooxNotesService.moveAll(context, contents.notebooks, notesParent)
                    }
                    if (contents.books.isNotEmpty()) {
                        val shelf = parent?.let { ensureShelf(it.id) }
                        withContext(Dispatchers.IO) {
                            for (b in contents.books) BooxLibrary.setShelf(context, b.path, shelf)
                        }
                    }
                    reload()
                    val left = folder(target.id)?.let { folderContents(it) }
                    if (left != null && (left.notebooks.isNotEmpty() || left.books.isNotEmpty())) {
                        _notice.value = "Couldn't move everything out of “${target.name}”, so it wasn't deleted. " +
                            "${left.notebooks.size} notebooks and ${left.books.size} books are still inside."
                        return@launch
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        for (b in contents.books) {
                            val error = removeBook(context, b)
                            if (error != null) problems.add("“${b.title}”: $error") else replaceFavorite(b.key, null)
                        }
                    }
                }

                // The folder and the folders within it, as BOOX Notes and the Library know them.
                val now = folder(target.id) ?: target
                val all = folderContents(now).folders + now
                now.noteId?.let { noteId ->
                    try {
                        BooxNotesService.deleteFolder(context, noteId, now.name, parent?.noteId)
                    } catch (e: Exception) {
                        problems.add("BOOX Notes: ${e.message}")
                    }
                }
                val shelves = all.mapNotNull { it.shelfId }
                if (shelves.isNotEmpty()) {
                    try {
                        withContext(Dispatchers.IO) { BooxLibrary.deleteShelves(context, shelves) }
                    } catch (e: Exception) {
                        problems.add("BOOX Library: ${e.message}")
                    }
                }
                if (deleteContents) contents.notebooks.forEach { replaceFavorite(it.key, null) }
                reload()

                _ui.update { s -> s.copy(path = s.path.takeWhile { it.id != target.id }) }
                val still = folder(target.id)
                if (still != null || problems.isNotEmpty()) {
                    val parts = buildList {
                        if (still?.noteId != null) add("its BOOX Notes folder")
                        if (still?.shelfId != null) add("its Library bookshelf")
                    }
                    _notice.value = "“${target.name}” wasn't fully deleted" +
                        (if (parts.isNotEmpty()) " (${parts.joinToString(" and ")} is still there)" else "") + "." +
                        (if (problems.isNotEmpty()) "\n\n" + problems.joinToString("\n") else "")
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't delete “${target.name}”: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------------ rename and delete

    /** The notebook as BOOX Notes knows it: its parent is the Notes folder id, not reBooxable's folder key. */
    private fun asNotes(notebook: Notebook): Notebook =
        notebook.copy(folderId = notebook.folderId?.let { folder(it)?.noteId })

    private fun replaceFavorite(oldKey: String, newKey: String?) {
        val favs = _ui.value.favorites
        if (oldKey !in favs) return
        val updated = favs - oldKey + listOfNotNull(newKey)
        prefs.favorites = updated
        _ui.update { it.copy(favorites = updated) }
    }

    /** Renames a book's file. Returns an error to show in the dialog, or null. */
    fun renameBook(book: Book, name: String): String? {
        val newPath = try {
            Books.rename(book, name)
        } catch (e: Exception) {
            return e.message ?: "Couldn't rename the file."
        }
        if (newPath == book.path) return null
        replaceFavorite(book.key, "book:$newPath")
        val shelf = book.folderIds.firstOrNull()?.let { folder(it)?.shelfId }
        viewModelScope.launch {
            // The Library tracks bookshelves by file path, so put the renamed file back on its shelf.
            if (shelf != null) {
                runCatching { withContext(Dispatchers.IO) { BooxLibrary.setShelf(getApplication(), newPath, shelf) } }
            }
            reload()
        }
        return null
    }

    /** Asks BOOX Notes to rename a notebook. Returns an error to show in the dialog, or null. */
    fun renameNotebook(notebook: Notebook, name: String): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return "Enter a name."
        if (clean == notebook.title) return null
        viewModelScope.launch {
            _busy.value = "Renaming “${notebook.title}”…"
            try {
                BooxNotesService.rename(getApplication(), asNotes(notebook), clean)
                reload()
                val now = _library.value.notebooks.firstOrNull { it.id == notebook.id }
                if (now != null && now.title != clean) {
                    _notice.value = "BOOX Notes didn't rename “${notebook.title}”. You can rename it in BOOX Notes instead."
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't rename “${notebook.title}”: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
        return null
    }

    /** True if a book can go to the Library's recycle bin (the Library knows it). */
    fun canTrash(book: Book): Boolean =
        runCatching { BooxLibrary.canTrash(getApplication(), book.path) }.getOrDefault(false)

    /** Sends a book to the Library's recycle bin, or deletes the file if the Library doesn't know it. */
    private fun removeBook(context: Application, book: Book): String? {
        if (canTrash(book)) {
            try {
                BooxLibrary.trashBook(context, book.path)
                return null
            } catch (e: Exception) {
                return e.message ?: "Couldn't move it to the recycle bin."
            }
        }
        return Books.delete(book)
    }

    /** Deletes a book: to the recycle bin when possible. Returns an error message, or null. */
    fun deleteBook(book: Book): String? {
        removeBook(getApplication(), book)?.let { return it }
        replaceFavorite(book.key, null)
        viewModelScope.launch {
            reload()
        }
        return null
    }

    /** Asks BOOX Notes to move a notebook to its recycle bin. */
    fun deleteNotebook(notebook: Notebook) {
        viewModelScope.launch {
            _busy.value = "Deleting “${notebook.title}”…"
            try {
                BooxNotesService.delete(getApplication(), asNotes(notebook))
                reload()
                if (_library.value.notebooks.any { it.id == notebook.id }) {
                    _notice.value = "BOOX Notes didn't delete “${notebook.title}”. You can delete it in BOOX Notes instead."
                } else {
                    replaceFavorite(notebook.key, null)
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't delete “${notebook.title}”: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------------ renaming and moving folders

    /** Folder ids inside [folder], at any depth, plus the folder itself. */
    fun folderAndInside(folder: Folder): Set<String> = folderContents(folder).folders.map { it.id }.toHashSet() + folder.id

    /** After a folder's id changes (renamed or moved), keeps the folder path on screen pointing at it. */
    private fun remapPath(oldId: String, newId: String) {
        _ui.update { s ->
            val path = s.path.map { f ->
                if (f.virtual) f
                else {
                    val id = if (f.id == oldId) newId else if (f.id.startsWith("$oldId/")) newId + f.id.removePrefix(oldId) else f.id
                    folder(id) ?: f.copy(id = id)
                }
            }
            s.copy(path = path.takeWhile { it.virtual || folder(it.id) != null })
        }
    }

    /** Renames both halves of a folder. Returns an error to show in the dialog, or null. */
    fun renameFolder(target: Folder, name: String): String? {
        val clean = name.trim().replace(Regex("""\s+"""), " ")
        if (clean.isEmpty()) return "Enter a folder name."
        if (clean.contains('/')) return "Folder names can't contain “/”."
        if (clean == target.name) return null
        val newId = Folders.childId(target.parentId, clean)
        if (newId != target.id && folder(newId) != null) return "There's already a folder called “$clean” here."
        val parent = target.parentId?.let { folder(it) }
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Renaming “${target.name}”…"
            val problems = ArrayList<String>()
            try {
                target.noteId?.let { id ->
                    try { BooxNotesService.renameFolder(context, id, clean, parent?.noteId) } catch (e: Exception) { problems.add("BOOX Notes: ${e.message}") }
                }
                target.shelfId?.let { id ->
                    try { withContext(Dispatchers.IO) { BooxLibrary.renameShelf(context, id, clean) } } catch (e: Exception) { problems.add("BOOX Library: ${e.message}") }
                }
                reload()
                remapPath(target.id, newId)
                val now = folder(newId)
                val notRenamed = buildList {
                    if (target.noteId != null && now?.noteId != target.noteId) add("BOOX Notes")
                    if (target.shelfId != null && now?.shelfId != target.shelfId) add("the BOOX Library")
                }
                if (notRenamed.isNotEmpty() || problems.isNotEmpty()) {
                    _notice.value = "“${target.name}” wasn't renamed in ${notRenamed.joinToString(" or ").ifEmpty { "every app" }}." +
                        (if (problems.isNotEmpty()) "\n\n" + problems.joinToString("\n") else "")
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't rename “${target.name}”: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
        return null
    }

    /**
     * Moves a folder, with everything in it, into [destinationId] (null = top level).
     * Both halves move; a missing half of the destination is created if needed.
     */
    fun moveFolder(target: Folder, destinationId: String?) {
        if (target.virtual || destinationId == target.parentId) return
        val destination = destinationId?.let { folder(it) }
        if (destinationId != null && destination == null) return
        if (destinationId != null && destinationId in folderAndInside(target)) {
            _notice.value = "A folder can't go inside itself."
            return
        }
        val newId = Folders.childId(destinationId, target.name)
        if (folder(newId) != null) {
            _notice.value = "There's already a folder called “${target.name}” in ${destination?.name?.let { "“$it”" } ?: "My files"}."
            return
        }
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Moving “${target.name}”…"
            val problems = ArrayList<String>()
            try {
                target.noteId?.let { id ->
                    try {
                        val notesParent = destinationId?.let { ensureNoteFolder(it) }
                        BooxNotesService.moveFolder(context, id, target.name, notesParent)
                    } catch (e: Exception) { problems.add("BOOX Notes: ${e.message}") }
                }
                target.shelfId?.let { id ->
                    try {
                        val shelfParent = destinationId?.let { ensureShelf(it) }
                        withContext(Dispatchers.IO) { BooxLibrary.moveShelf(context, id, shelfParent) }
                    } catch (e: Exception) { problems.add("BOOX Library: ${e.message}") }
                }
                reload()
                remapPath(target.id, newId)
                val now = folder(newId)
                val notMoved = buildList {
                    if (target.noteId != null && now?.noteId != target.noteId) add("BOOX Notes")
                    if (target.shelfId != null && now?.shelfId != target.shelfId) add("the BOOX Library")
                }
                if (notMoved.isNotEmpty() || problems.isNotEmpty()) {
                    _notice.value = "“${target.name}” didn't move in ${notMoved.joinToString(" or ").ifEmpty { "every app" }}." +
                        (if (problems.isNotEmpty()) "\n\n" + problems.joinToString("\n") else "")
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't move “${target.name}”: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------------ several items at once

    /** Moves several notebooks and books into one folder (null = out of all folders). */
    fun moveMany(entries: List<Entry>, folderId: String?) {
        if (entries.isEmpty()) return
        val target = folderId?.let { folder(it) }
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Moving ${entries.size} items…"
            try {
                val notebooks = entries.filterIsInstance<Notebook>()
                val books = entries.filterIsInstance<Book>()
                if (notebooks.isNotEmpty()) {
                    BooxNotesService.moveAll(context, notebooks, target?.let { ensureNoteFolder(it.id) })
                }
                if (books.isNotEmpty()) {
                    val shelf = target?.let { ensureShelf(it.id) }
                    withContext(Dispatchers.IO) { for (b in books) BooxLibrary.setShelf(context, b.path, shelf) }
                }
                reload()
                val want = setOfNotNull(folderId)
                val all = _library.value.notebooks + _library.value.books
                val stuck = entries.count { e -> all.firstOrNull { it.key == e.key }?.let { it.folderIds != want } == true }
                if (stuck > 0) _notice.value = "$stuck of ${entries.size} items didn't move."
            } catch (e: Exception) {
                _notice.value = "Couldn't move them: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    /** Deletes several items: notebooks to BOOX Notes' recycle bin, books to the Library's. */
    fun deleteMany(entries: List<Entry>) {
        if (entries.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Deleting ${entries.size} items…"
            val problems = ArrayList<String>()
            try {
                val notebooks = entries.filterIsInstance<Notebook>()
                if (notebooks.isNotEmpty()) BooxNotesService.deleteAll(context, notebooks.map { asNotes(it) })
                withContext(Dispatchers.IO) {
                    for (b in entries.filterIsInstance<Book>()) removeBook(context, b)?.let { problems.add("“${b.title}”: $it") }
                }
                reload()
                val keys = (_library.value.notebooks + _library.value.books).map { it.key }.toHashSet()
                for (e in entries) if (e.key !in keys) replaceFavorite(e.key, null)
                val left = entries.count { it.key in keys }
                if (left > 0 || problems.isNotEmpty()) {
                    _notice.value = "$left of ${entries.size} items weren't deleted." +
                        (if (problems.isNotEmpty()) "\n\n" + problems.joinToString("\n") else "")
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't delete them: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------------ trash

    /** BOOX Notes folder ids that exist (not in the recycle bin), from the last load. */
    @Volatile private var liveNoteFolders: Set<String> = emptySet()
    @Volatile private var trashedBookRecords: Map<String, BooxLibrary.TrashedBook> = emptyMap()

    /** Puts items back where they were. */
    fun restore(items: List<TrashItem>) {
        if (items.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Restoring ${if (items.size == 1) "“${items[0].title}”" else "${items.size} items"}…"
            val problems = ArrayList<String>()
            try {
                val notes = items.filter { it.kind == Kind.NOTE }
                if (notes.isNotEmpty()) {
                    BooxNotesService.restore(context, notes.map { it.id to it.title })
                    // A notebook whose folder was deleted too comes back at the top level, so it can be seen.
                    val orphans = notes.filter { it.origin != null && it.origin !in liveNoteFolders }
                    if (orphans.isNotEmpty()) {
                        reload()
                        val back = _library.value.notebooks.filter { nb -> orphans.any { it.id == nb.id } }
                        if (back.isNotEmpty()) BooxNotesService.moveAll(context, back.map { asNotes(it).copy(folderId = null) }, null)
                    }
                }
                withContext(Dispatchers.IO) {
                    for (item in items.filter { it.kind == Kind.BOOK }) {
                        val record = trashedBookRecords[item.id] ?: continue
                        try { BooxLibrary.restoreBook(context, record) } catch (e: Exception) { problems.add("“${item.title}”: ${e.message}") }
                    }
                }
                reload()
                val still = _library.value.trash.map { it.key }.toHashSet()
                val left = items.count { it.key in still }
                if (left > 0 || problems.isNotEmpty()) {
                    _notice.value = "$left of ${items.size} items weren't restored." +
                        (if (problems.isNotEmpty()) "\n\n" + problems.joinToString("\n") else "")
                }
            } catch (e: Exception) {
                _notice.value = "Couldn't restore: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    /** Deletes items from the Trash for good. */
    fun purge(items: List<TrashItem>) {
        if (items.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _busy.value = "Deleting ${if (items.size == 1) "“${items[0].title}”" else "${items.size} items"} for good…"
            try {
                BooxNotesService.purge(context, items.filter { it.kind == Kind.NOTE }.map { it.id to it.title })
                withContext(Dispatchers.IO) {
                    for (item in items.filter { it.kind == Kind.BOOK }) {
                        trashedBookRecords[item.id]?.let { runCatching { BooxLibrary.purgeBook(context, it) } }
                    }
                }
                reload()
                val still = _library.value.trash.map { it.key }.toHashSet()
                val left = items.count { it.key in still }
                if (left > 0) _notice.value = "$left of ${items.size} items couldn't be deleted."
            } catch (e: Exception) {
                _notice.value = "Couldn't delete: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    /** Every real folder, in tree order, with its depth, for the "Move to" list. */
    fun folderTree(): List<Pair<Folder, Int>> {
        val folders = _library.value.folders
        val children = folders.groupBy { it.parentId }
        val out = ArrayList<Pair<Folder, Int>>()
        fun walk(parent: String?, depth: Int) {
            for (f in children[parent].orEmpty().sortedBy { it.name.lowercase() }) {
                out.add(f to depth)
                if (depth < 32) walk(f.id, depth + 1)
            }
        }
        walk(null, 0)
        return out
    }

    private fun knownNotebookIds(): Set<String> = _library.value.notebooks.map { it.id }.toSet()

    /**
     * After opening an existing notebook directly: if a new notebook with the same
     * title appeared, this firmware made a copy instead of opening it. Stop doing
     * that and tell the user which blank notebook to delete.
     */
    private fun checkDirectOpen(notebooks: List<Notebook>) {
        val pending = prefs.pendingCheck ?: return
        if (pending.knownIds.isEmpty()) { prefs.pendingCheck = null; return }
        val appeared = notebooks.filter { it.id !in pending.knownIds }
        if (pending.existing && appeared.any { it.title == pending.title }) {
            prefs.directNotes = false
            prefs.pendingCheck = null
            _notice.value = "Opening notebooks directly doesn't work on this BOOX firmware: BOOX Notes made a new, " +
                "blank notebook called “${pending.title}” instead. You can delete that copy in BOOX Notes.\n\n" +
                "From now on, tapping a notebook opens the Notes app."
            return
        }
        // BOOX Notes can take a moment to save; keep checking for ten minutes.
        if (System.currentTimeMillis() - pending.at > 10 * 60 * 1000L) prefs.pendingCheck = null
    }

    // ------------------------------------------------------------------ what to show

    class Visible(val folders: List<Folder>, val entries: List<Entry>)

    /**
     * What to show right now. [recentCapacity] is how many items fit on the screen,
     * which is how many "Recent" shows at the top level.
     */
    fun visible(lib: LibraryData, s: UiState, recentCapacity: Int): Visible {
        val kindFilter: Kind? = when (s.scope) {
            Scope.NOTEBOOKS -> Kind.NOTE
            Scope.BOOKS -> Kind.BOOK
            else -> null
        }
        val all: List<Entry> = (lib.notebooks + lib.books).filter { kindFilter == null || it.kind == kindFilter }
        val known = lib.folders.map { it.id }.toHashSet()
        // Folder ids an item is in (ignoring folders that no longer exist).
        fun inFolders(e: Entry): Set<String> = e.folderIds.filterTo(HashSet()) { it in known }
        fun parentOf(f: Folder): String? = f.parentId?.takeIf { it in known }
        fun byRecency(list: List<Entry>) = list.sortedByDescending { it.lastUsed }

        val current = s.path.lastOrNull()
        var folders: List<Folder>
        var entries: List<Entry>
        val q = s.query?.trim()?.lowercase()
        // In Recent, the newest items that fit on screen; the other unfiled ones go in Unsorted.
        val recent = if (s.show == ShowMode.RECENT) byRecency(all).take(recentCapacity.coerceAtLeast(1)) else emptyList()
        val recentKeys = recent.map { it.key }.toHashSet()
        val unsorted = all.filter { inFolders(it).isEmpty() && it.key !in recentKeys }

        when {
            !q.isNullOrEmpty() -> {
                folders = lib.folders.filter { it.name.lowercase().contains(q) }
                entries = all.filter { it.title.lowercase().contains(q) }
                if (s.scope == Scope.FAVORITES) { folders = emptyList(); entries = entries.filter { it.key in s.favorites } }
            }
            current?.id == Folder.UNSORTED_ID -> {
                folders = emptyList()
                entries = unsorted
            }
            current != null -> {
                folders = lib.folders.filter { parentOf(it) == current.id }
                entries = all.filter { current.id in inFolders(it) }
            }
            s.scope == Scope.FAVORITES -> {
                folders = emptyList()
                entries = all.filter { it.key in s.favorites }
            }
            else -> {
                folders = lib.folders.filter { parentOf(it) == null }
                entries = when (s.show) {
                    ShowMode.ALL -> all
                    ShowMode.UNFILED -> all.filter { inFolders(it).isEmpty() }
                    ShowMode.RECENT -> recent
                }
            }
        }
        val comparator: Comparator<Entry> = when (s.sort) {
            SortOrder.MODIFIED -> compareByDescending<Entry> { it.modified }
            SortOrder.OPENED -> compareByDescending<Entry> { if (it.opened > 0) it.opened else it.modified }
            SortOrder.NAME -> compareBy<Entry> { it.title.lowercase() }
            SortOrder.SIZE -> compareByDescending<Entry> { it.sizeBytes }
        }
        folders = folders.sortedBy { it.name.lowercase() }
        // "Unsorted" goes last, and only where Recent left something out.
        if (q.isNullOrEmpty() && current == null && s.scope != Scope.FAVORITES && s.show == ShowMode.RECENT && unsorted.isNotEmpty()) {
            folders = folders + Folder.UNSORTED
        }
        return Visible(folders, entries.sortedWith(comparator))
    }

    /** How many folders the top level shows (for working out how many items fit). */
    fun topFolderCount(lib: LibraryData, s: UiState): Int =
        lib.folders.count { it.parentId == null } + if (s.show == ShowMode.RECENT) 1 else 0

}
