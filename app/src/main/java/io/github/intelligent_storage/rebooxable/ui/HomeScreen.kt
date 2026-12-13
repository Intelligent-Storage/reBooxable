@file:OptIn(ExperimentalLayoutApi::class)

package io.github.intelligent_storage.rebooxable.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import io.github.intelligent_storage.rebooxable.data.TrashItem
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.intelligent_storage.rebooxable.AllAppsActivity
import io.github.intelligent_storage.rebooxable.HomeViewModel
import io.github.intelligent_storage.rebooxable.UiState
import io.github.intelligent_storage.rebooxable.WifiState
import io.github.intelligent_storage.rebooxable.data.Apps
import io.github.intelligent_storage.rebooxable.data.Book
import io.github.intelligent_storage.rebooxable.data.Diagnostics
import io.github.intelligent_storage.rebooxable.data.Entry
import io.github.intelligent_storage.rebooxable.data.Folder
import io.github.intelligent_storage.rebooxable.data.Kind
import io.github.intelligent_storage.rebooxable.data.LibraryData
import io.github.intelligent_storage.rebooxable.data.Notebook
import io.github.intelligent_storage.rebooxable.data.Scope
import io.github.intelligent_storage.rebooxable.data.ShowMode
import io.github.intelligent_storage.rebooxable.data.SortOrder
import io.github.intelligent_storage.rebooxable.data.Thumbnails
import io.github.intelligent_storage.rebooxable.data.ViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: HomeViewModel) {
    val context = LocalContext.current
    val lib by vm.library.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val hasAccess by vm.hasAccess.collectAsStateWithLifecycle()
    val homePresses by vm.homePresses.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val booxIcons by vm.booxIcons.collectAsStateWithLifecycle()

    var drawerOpen by remember { mutableStateOf(false) }
    // The Apps page sits to the right of My files (swipe left to reach it).
    var appsPage by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var moveTarget by remember { mutableStateOf<Entry?>(null) }
    val busy by vm.busy.collectAsStateWithLifecycle()
    var renameTarget by remember { mutableStateOf<Entry?>(null) }
    var deleteTarget by remember { mutableStateOf<Entry?>(null) }
    var deleteFolder by remember { mutableStateOf<Folder?>(null) }
    var renameFolder by remember { mutableStateOf<Folder?>(null) }
    var moveFolder by remember { mutableStateOf<Folder?>(null) }
    // Select mode: the keys of the selected notebooks and books, or null when not selecting.
    var selection by remember { mutableStateOf<Set<String>?>(null) }
    var moveSelected by remember { mutableStateOf(false) }
    var deleteSelected by remember { mutableStateOf(false) }
    var trashOpen by remember { mutableStateOf(false) }
    // Follows the slider live; saved when the slider is let go.
    var liveSize by remember { mutableFloatStateOf(ui.thumbSize) }
    val scope = rememberCoroutineScope()

    // Home always comes back to the top of My files, with nothing else open.
    LaunchedEffect(homePresses) {
        drawerOpen = false
        searchOpen = false
        appsPage = false
        showNewFolder = false
        moveTarget = null
        renameTarget = null
        deleteTarget = null
        deleteFolder = null
        renameFolder = null
        moveFolder = null
        selection = null
        moveSelected = false
        deleteSelected = false
        trashOpen = false
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            vm.updateStatus()
        }
    }
    // Moving between Calendar Memo, My files and Apps. A swipe near the screen's edge
    // can be seen twice, once by this screen and once by Android as a Back gesture,
    // so a second page change straight after the first is ignored.
    var lastPageChange by remember { mutableLongStateOf(0L) }
    fun pageChangeAllowed(): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastPageChange < 900) return false
        lastPageChange = now
        return true
    }
    fun toApps() { if (pageChangeAllowed()) { appsPage = true; searchOpen = false } }
    fun toFiles() { if (pageChangeAllowed()) appsPage = false }
    fun toCalendar() { if (pageChangeAllowed()) Apps.openBoox(context, Apps.BooxApp.CALENDAR) }

    // Back, including Android's edge-swipe Back gesture. On the top level of My files,
    // a swipe in from the right edge goes to Apps and one from the left edge to
    // Calendar Memo, so swipes near the edges work like swipes anywhere else.
    PredictiveBackHandler { progress ->
        var edge = -1
        try {
            progress.collect { edge = it.swipeEdge }
        } catch (e: CancellationException) {
            return@PredictiveBackHandler // the gesture was let go of without going back
        }
        when {
            drawerOpen -> drawerOpen = false
            selection != null -> selection = null
            trashOpen -> trashOpen = false
            appsPage -> if (edge != BackEventCompat.EDGE_RIGHT) toFiles()
            searchOpen -> { searchOpen = false; vm.setQuery(null) }
            ui.query != null || ui.path.isNotEmpty() -> vm.back()
            edge == BackEventCompat.EDGE_RIGHT -> toApps()
            edge == BackEventCompat.EDGE_LEFT -> toCalendar()
            else -> Unit // Back button on the top level of a home screen: nothing to do
        }
    }

    fun open(entry: Entry) {
        vm.markOpened(entry)
        when (entry) {
            is Book -> Apps.openBook(context, entry)
            is Notebook -> vm.openNotebook(entry)
        }
    }


    Box(Modifier.fillMaxSize().background(Paper)) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                val selected = selection
                if (selected != null && !appsPage && !trashOpen) {
                    val chosen = (lib.notebooks + lib.books).filter { it.key in selected }
                    SelectionBar(
                        count = chosen.size,
                        onMove = { if (chosen.isNotEmpty()) moveSelected = true },
                        onDelete = { if (chosen.isNotEmpty()) deleteSelected = true },
                        onDone = { selection = null },
                    )
                } else TopBar(
                    onMenu = { drawerOpen = true },
                    onMenuHold = {
                        scope.launch {
                            val message = withContext(Dispatchers.IO) {
                                try {
                                    "Diagnostics saved to Download/${Diagnostics.write(context, lib).name}"
                                } catch (e: Exception) {
                                    "Couldn't save diagnostics: ${e.message}"
                                }
                            }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    },
                    onNotebook = { vm.newNotebook() },
                    onFolder = { showNewFolder = true },
                    onSearch = {
                        searchOpen = !searchOpen
                        if (!searchOpen) vm.setQuery(null)
                    },
                    showActions = !appsPage && !trashOpen,
                )
                if (searchOpen && !appsPage) SearchField(ui.query ?: "", onChange = { vm.setQuery(it) })

                if (appsPage) {
                    AppsPage(Modifier.weight(1f), onBack = { toFiles() })
                } else if (trashOpen) {
                    TrashPage(
                        trash = lib.trash,
                        busy = busy,
                        modifier = Modifier.weight(1f),
                        onRestore = vm::restore,
                        onPurge = vm::purge,
                        onClose = { trashOpen = false },
                    )
                } else if (!hasAccess) {
                    AccessScreen(Modifier.weight(1f))
                } else {
                    TitleRow(
                        crumbs = if (ui.query != null) listOf("Search") else listOf(ui.scope.label) + ui.path.map { it.name },
                        onCrumb = { depth -> vm.goToDepth(depth) },
                        ui = ui,
                        onSort = vm::setSort,
                        onShow = vm::setShow,
                        onView = vm::setView,
                    )
                    busy?.let { Text(it, color = Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 24.dp, bottom = 6.dp)) }
                    // Swipe right for Calendar Memo (its own swipe brings you back),
                    // swipe left for the Apps page.
                    Box(
                        Modifier.weight(1f).fillMaxWidth().swipe(
                            onLeft = { toApps() },
                            onRight = { toCalendar() },
                        ),
                    ) {
                        Content(
                            lib = lib,
                            compute = { capacity -> vm.visible(lib, ui, capacity) },
                            topFolders = vm.topFolderCount(lib, ui),
                            ui = ui,
                            size = liveSize,
                            onFolder = vm::openFolder,
                            folderActions = FolderActions(
                                onRename = { renameFolder = it },
                                onMove = { moveFolder = it },
                                onDelete = { deleteFolder = it },
                            ),
                            onOpen = ::open,
                            actions = ItemActions(
                                onFavorite = vm::toggleFavorite,
                                onMove = { moveTarget = it },
                                onRename = { renameTarget = it },
                                onDelete = { deleteTarget = it },
                                onSelect = { selection = setOf(it.key) },
                            ),
                            selection = selection,
                            onToggle = { e ->
                                val now = selection ?: emptySet()
                                selection = if (e.key in now) now - e.key else now + e.key
                            },
                        )
                    }
                }
                StatusStrip(
                    slider = if (!appsPage && hasAccess && ui.view == ViewMode.GRID) {
                        { SizeSlider(liveSize, onSize = { liveSize = it }, onSizeDone = { vm.setThumbSize(liveSize) }, modifier = Modifier.fillMaxWidth()) }
                    } else null,
                    page = if (appsPage) 2 else 1,
                    onPage = { p ->
                        when (p) {
                            0 -> Apps.openBoox(context, Apps.BooxApp.CALENDAR)
                            1 -> { appsPage = false; trashOpen = false }
                            else -> { appsPage = true; searchOpen = false }
                        }
                    },
                    percent = status.batteryPercent,
                    charging = status.charging,
                    wifi = status.wifi,
                    onBattery = { Apps.openBatterySettings(context) },
                    onWifi = { Apps.openWifiSettings(context) },
                )
            }

            if (drawerOpen) {
                Drawer(
                    scope = ui.scope,
                    booxIcons = booxIcons,
                    onScope = { vm.setScope(it); drawerOpen = false; trashOpen = false; appsPage = false },
                    trashCount = lib.trash.size,
                    trashOpen = trashOpen,
                    onTrash = { drawerOpen = false; trashOpen = true; appsPage = false; selection = null; searchOpen = false },
                    onBoox = { drawerOpen = false; Apps.openBoox(context, it) },
                    onAllApps = { drawerOpen = false; context.startActivity(Intent(context, AllAppsActivity::class.java)) },
                    onSettings = { drawerOpen = false; Apps.openSettings(context) },
                    onClose = { drawerOpen = false },
                )
            }

            notice?.let { message ->
                AlertDialog(
                    onDismissRequest = vm::dismissNotice,
                    containerColor = Paper,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
                    title = { Text("reBooxable", fontFamily = FontFamily.Serif, color = Ink) },
                    text = { Text(message, color = Ink, fontSize = 17.sp) },
                    confirmButton = { TextButton(onClick = vm::dismissNotice) { Text("OK", color = Ink) } },
                )
            }

            renameTarget?.let { entry ->
                RenameDialog(
                    entry = entry,
                    onRename = { name ->
                        val error = when (entry) {
                            is Book -> vm.renameBook(entry, name)
                            is Notebook -> vm.renameNotebook(entry, name)
                        }
                        if (error == null) renameTarget = null
                        error
                    },
                    onDismiss = { renameTarget = null },
                )
            }

            deleteTarget?.let { entry ->
                DeleteDialog(
                    entry = entry,
                    toTrash = remember(entry) { entry !is Book || vm.canTrash(entry) },
                    onDelete = {
                        deleteTarget = null
                        when (entry) {
                            is Book -> vm.deleteBook(entry)?.let { vm.showNotice("Couldn't delete “${entry.title}”: $it") }
                            is Notebook -> {
                                vm.deleteNotebook(entry)
                                Toast.makeText(context, "Moving “${entry.title}” to the BOOX Notes recycle bin…", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDismiss = { deleteTarget = null },
                )
            }

            deleteFolder?.let { folder ->
                DeleteFolderDialog(
                    folder = folder,
                    contents = remember(folder, lib) { vm.folderContents(folder) },
                    parentName = folder.parentId?.let { id -> lib.folders.firstOrNull { it.id == id }?.name } ?: "My files",
                    onDelete = { withContents ->
                        deleteFolder = null
                        vm.deleteFolder(folder, withContents)
                    },
                    onDismiss = { deleteFolder = null },
                )
            }

            if (showNewFolder) {
                NewFolderDialog(
                    where = (listOf("My files") + ui.path.filterNot { it.virtual }.map { it.name }).joinToString(" › "),
                    onCreate = { name -> vm.createFolder(name).also { if (it == null) showNewFolder = false } },
                    onDismiss = { showNewFolder = false },
                )
            }

            moveTarget?.let { entry ->
                MoveDialog(
                    title = "Move “${entry.title}”",
                    here = entry.folderIds,
                    tree = remember(lib) { vm.folderTree() },
                    onMove = { folderId -> moveTarget = null; vm.move(entry, folderId) },
                    onDismiss = { moveTarget = null },
                )
            }

            renameFolder?.let { folder ->
                NameDialog(
                    title = "Rename folder",
                    start = folder.name,
                    note = "Renames the folder in BOOX Notes and the bookshelf in the BOOX Library.",
                    confirm = "Rename",
                    onConfirm = { name -> vm.renameFolder(folder, name).also { if (it == null) renameFolder = null } },
                    onDismiss = { renameFolder = null },
                )
            }

            moveFolder?.let { folder ->
                MoveDialog(
                    title = "Move “${folder.name}”",
                    here = setOfNotNull(folder.parentId),
                    tree = remember(lib) { vm.folderTree() },
                    excluded = remember(folder, lib) { vm.folderAndInside(folder) },
                    onMove = { folderId -> moveFolder = null; vm.moveFolder(folder, folderId) },
                    onDismiss = { moveFolder = null },
                )
            }

            val chosen = selection?.let { keys -> (lib.notebooks + lib.books).filter { it.key in keys } } ?: emptyList()
            if (moveSelected) {
                MoveDialog(
                    title = "Move ${chosen.size} items",
                    // Marks "here now" only when every selected item is in the same place.
                    here = chosen.map { it.folderIds }.distinct().singleOrNull() ?: setOf(""),
                    tree = remember(lib) { vm.folderTree() },
                    onMove = { folderId -> moveSelected = false; selection = null; vm.moveMany(chosen, folderId) },
                    onDismiss = { moveSelected = false },
                )
            }
            if (deleteSelected) {
                DeleteManyDialog(
                    notebooks = chosen.count { it is Notebook },
                    books = chosen.count { it is Book },
                    onDelete = { deleteSelected = false; selection = null; vm.deleteMany(chosen) },
                    onDismiss = { deleteSelected = false },
                )
            }
        }

        // Pull-down markers, right against the top edge of the screen: only a hint that
        // BOOX's notifications (center) and Control Center (top right) can be pulled
        // down from there. They don't take touches; the system handles the pull.
        // About 3 cm left of center, over where the notifications pull-down starts.
        PullMarker(Modifier.align(Alignment.TopCenter).offset(x = (-189).dp))
        PullMarker(Modifier.align(Alignment.TopEnd).padding(end = 28.dp))
    }
}

// ---------------------------------------------------------------------- top bar

/** A thin rounded bar at the top edge, like a tab you can pull down. Visual only. */
@Composable
private fun PullMarker(modifier: Modifier) {
    Box(
        modifier
            .size(width = 44.dp, height = 8.dp)
            .background(Muted, RoundedCornerShape(50)),
    )
}

@Composable
private fun TopBar(
    onMenu: () -> Unit,
    onMenuHold: () -> Unit,
    onNotebook: () -> Unit,
    onFolder: () -> Unit,
    onSearch: () -> Unit,
    /** False on the Apps page, which only keeps the menu button. */
    showActions: Boolean = true,
) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        IconTap(Icons.Outlined.Menu, "Menu", Modifier.align(Alignment.CenterStart), onLongClick = onMenuHold, onClick = onMenu)
        if (showActions) {
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("Notebook", Icons.Outlined.Add, onClick = onNotebook)
                Pill("Folder", Icons.Outlined.CreateNewFolder, onClick = onFolder)
            }
            IconTap(Icons.Outlined.Search, "Search", Modifier.align(Alignment.CenterEnd), onClick = onSearch)
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp)
            .border(1.dp, Ink, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = Muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search notebooks and books", color = Muted, fontSize = 19.sp)
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 19.sp),
                cursorBrush = SolidColor(Ink),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) IconTap(Icons.Outlined.Close, "Clear search", size = 18) { onChange("") }
    }
}

// ---------------------------------------------------------------------- title row

@Composable
private fun TitleRow(
    crumbs: List<String>,
    onCrumb: (Int) -> Unit,
    ui: UiState,
    onSort: (SortOrder) -> Unit,
    onShow: (ShowMode) -> Unit,
    onView: (ViewMode) -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Breadcrumbs(crumbs, onCrumb, Modifier.weight(1f))
        Box {
            Row(
                Modifier.tap { sortMenu = true }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(ui.sort.label, color = Ink, fontSize = 19.sp)
                Icon(Icons.Outlined.ExpandMore, null, tint = Ink, modifier = Modifier.size(22.dp))
            }
            InkMenu(sortMenu, onDismiss = { sortMenu = false }) {
                for (order in SortOrder.entries) {
                    MenuRow(order.label, null, checked = ui.sort == order) { sortMenu = false; onSort(order) }
                }
                HorizontalDivider(color = Ink, thickness = 1.dp, modifier = Modifier.padding(vertical = 4.dp))
                Text("Show on My files", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp))
                for (mode in ShowMode.entries) {
                    MenuRow(mode.label, null, checked = ui.show == mode) { sortMenu = false; onShow(mode) }
                }
                HorizontalDivider(color = Ink, thickness = 1.dp, modifier = Modifier.padding(vertical = 4.dp))
                MenuRow("Grid view", Icons.Outlined.GridView, checked = ui.view == ViewMode.GRID) { sortMenu = false; onView(ViewMode.GRID) }
                MenuRow("List view", Icons.AutoMirrored.Outlined.List, checked = ui.view == ViewMode.LIST) { sortMenu = false; onView(ViewMode.LIST) }
            }
        }
    }
}

/**
 * Where you are: "My files › Journal › 2021". Tap an earlier part to jump back to
 * it. Long paths scroll sideways, always showing the current folder.
 */
@Composable
private fun Breadcrumbs(crumbs: List<String>, onCrumb: (Int) -> Unit, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(crumbs) { scroll.scrollTo(scroll.maxValue) }
    Row(
        modifier.horizontalScroll(scroll).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { i, name ->
            val last = i == crumbs.lastIndex
            if (i > 0) Text("  ›  ", color = Muted, fontSize = 24.sp, fontFamily = FontFamily.Serif)
            Text(
                name,
                fontFamily = FontFamily.Serif,
                fontSize = if (last) 30.sp else 24.sp,
                color = if (last) Ink else Muted,
                maxLines = 1,
                modifier = if (last) Modifier else Modifier.tap { onCrumb(i) },
            )
        }
    }
}

/** The thumbnail-size slider, at the bottom right of the screen. */
@Composable
private fun SizeSlider(size: Float, onSize: (Float) -> Unit, onSizeDone: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Image, "Smaller thumbnails", tint = Ink, modifier = Modifier.size(14.dp))
        Slider(
            value = size,
            onValueChange = onSize,
            onValueChangeFinished = onSizeDone,
            valueRange = 80f..240f,
            colors = SliderDefaults.colors(thumbColor = Ink, activeTrackColor = Ink, inactiveTrackColor = Rule),
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        Icon(Icons.Outlined.Image, "Larger thumbnails", tint = Ink, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun InkMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Paper).border(1.dp, Ink),
    ) { content() }
}

@Composable
internal fun MenuRow(label: String, icon: ImageVector?, checked: Boolean = false, onClick: () -> Unit) {
    val leading: (@Composable () -> Unit)? = if (icon != null) {
        { Icon(icon, null, tint = Ink) }
    } else null
    val trailing: (@Composable () -> Unit)? = if (checked) {
        { Icon(Icons.Outlined.Check, "Selected", tint = Ink) }
    } else null
    DropdownMenuItem(
        text = { Text(label, color = Ink, fontSize = 19.sp) },
        onClick = onClick,
        leadingIcon = leading,
        trailingIcon = trailing,
    )
}

// ---------------------------------------------------------------------- content

@Composable
private fun Content(
    lib: LibraryData,
    compute: (Int) -> HomeViewModel.Visible,
    topFolders: Int,
    ui: UiState,
    size: Float,
    onFolder: (Folder) -> Unit,
    folderActions: FolderActions,
    onOpen: (Entry) -> Unit,
    actions: ItemActions,
    selection: Set<String>?,
    onToggle: (Entry) -> Unit,
) {
    if (!lib.loaded) {
        Text("Loading…", color = Muted, fontSize = 20.sp, modifier = Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // How many items fit on one screen, so "Recent" shows exactly a screenful.
        val w = maxWidth.value
        val h = maxHeight.value
        val folderPerRow = maxOf(1, ((w - 40f + 10f) / 200f).toInt())
        val folderRows = (topFolders + folderPerRow - 1) / folderPerRow
        val folderHeight = if (topFolders > 0) folderRows * 47f + 10f else 0f
        val capacity = if (ui.view == ViewMode.GRID) {
            val columns = maxOf(1, ((w - 40f + 16f) / (size + 16f)).toInt())
            val tileWidth = (w - 40f - 16f * (columns - 1)) / columns
            val rowHeight = tileWidth / 0.75f + 30f + 20f
            columns * maxOf(1, ((h - folderHeight - (if (topFolders > 0) 20f else 0f)) / rowHeight).toInt())
        } else {
            maxOf(1, ((h - folderHeight - 34f - 20f) / 53f).toInt())
        }
        val visible = remember(lib, ui, capacity) { compute(capacity) }

        if (visible.folders.isEmpty() && visible.entries.isEmpty()) {
            val message = when {
                ui.query != null -> "Nothing matches “${ui.query}”."
                ui.scope == Scope.FAVORITES -> "Hold any notebook or book to add it to your favorites."
                ui.path.isNotEmpty() -> "This folder is empty."
                else -> "Your notebooks from BOOX Notes and the books in your Books folder will appear here."
            }
            Text(message, color = Muted, fontSize = 20.sp, modifier = Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center)
            return@BoxWithConstraints
        }
        val side = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)
        if (ui.view == ViewMode.GRID) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(size.dp),
                contentPadding = side,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (visible.folders.isNotEmpty()) {
                    item(key = "folders", span = { GridItemSpan(maxLineSpan) }) { FolderGrid(visible.folders, onFolder, folderActions) }
                }
                items(visible.entries, key = { it.key }) { e ->
                    Tile(e, favorite = e.key in ui.favorites, onOpen = { if (selection != null) onToggle(e) else onOpen(e) }, actions = actions, selected = selection?.let { e.key in it })
                }
            }
        } else {
            LazyColumn(contentPadding = side, modifier = Modifier.fillMaxSize()) {
                if (visible.folders.isNotEmpty()) item(key = "folders") { FolderGrid(visible.folders, onFolder, folderActions) }
                item(key = "header") { ListHeader(ui.sort) }
                items(visible.entries, key = { it.key }) { e ->
                    ListRow(e, ui.sort, favorite = e.key in ui.favorites, onOpen = { if (selection != null) onToggle(e) else onOpen(e) }, actions = actions, selected = selection?.let { e.key in it })
                }
            }
        }
    }
}

@Composable
private fun FolderGrid(folders: List<Folder>, onFolder: (Folder) -> Unit, actions: FolderActions) {
    FlowRow(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (f in folders) {
            var menu by remember(f.id) { mutableStateOf(false) }
            Row(
                Modifier
                    .width(190.dp)
                    .tapOrHold(onClick = { onFolder(f) }, onLongClick = { if (!f.virtual) menu = true })
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkMenu(menu, onDismiss = { menu = false }) {
                    MenuRow("Rename", Icons.Outlined.DriveFileRenameOutline) {
                        menu = false
                        actions.onRename(f)
                    }
                    MenuRow("Move to…", Icons.Outlined.DriveFileMove) {
                        menu = false
                        actions.onMove(f)
                    }
                    MenuRow("Delete folder", Icons.Outlined.Delete) {
                        menu = false
                        actions.onDelete(f)
                    }
                }
                Icon(
                    if (f.virtual) Icons.Outlined.Inbox else Icons.Outlined.Folder,
                    contentDescription = if (f.virtual) "Unsorted items" else "Folder",
                    tint = Ink,
                    modifier = Modifier.size(27.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(f.name, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Tile(e: Entry, favorite: Boolean, onOpen: () -> Unit, actions: ItemActions, selected: Boolean? = null) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.tapOrHold(onClick = onOpen, onLongClick = { if (selected != null) onOpen() else menu = true })) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .border(1.dp, Ink)
                .background(Paper),
        ) {
            Thumb(e, Modifier.fillMaxSize().padding(1.dp))
            if (e is Book) progressText(e, short = true)?.let { p ->
                Text(
                    p,
                    color = Ink,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .background(Paper, RoundedCornerShape(3.dp))
                        .border(0.5.dp, Ink, RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            if (favorite) {
                Icon(
                    Icons.Filled.Star, "Favorite", tint = Ink,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(Paper, RoundedCornerShape(50)).size(16.dp),
                )
            }
            if (selected != null) SelectMark(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
            HoldMenu(menu, e, favorite, onDismiss = { menu = false }, actions = actions)
        }
        Text(
            e.title,
            color = Ink,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Thumb(e: Entry, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap: Bitmap? by produceState(Thumbnails.cached(e), e.key, e.stamp) { value = Thumbnails.load(context, e) }
    val b = bitmap
    when {
        b != null -> Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            contentScale = if (e is Book) ContentScale.Crop else ContentScale.Fit,
            modifier = modifier,
        )
        e is Book -> PlainCover(e, modifier)
        else -> Box(modifier.background(Paper))
    }
}

/** For books with no cover image: the title on a gray card. */
@Composable
private fun PlainCover(book: Book, modifier: Modifier) {
    Box(modifier.background(CoverGray).padding(10.dp)) {
        Text(book.title, fontFamily = FontFamily.Serif, fontSize = 19.sp, color = Ink, maxLines = 6, overflow = TextOverflow.Ellipsis)
        Text(book.extension.uppercase(), fontSize = 13.sp, color = Muted, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun ListHeader(sort: SortOrder) {
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(32.dp))
            Text("Name", color = Muted, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("Size", color = Muted, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(90.dp))
            Text("Page", color = Muted, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(124.dp))
            Text(if (sort == SortOrder.OPENED) "Opened" else "Modified", color = Muted, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(110.dp))
        }
        HorizontalDivider(color = Ink, thickness = 1.dp)
    }
}

@Composable
private fun ListRow(e: Entry, sort: SortOrder, favorite: Boolean, onOpen: () -> Unit, actions: ItemActions, selected: Boolean? = null) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Column {
        Box {
            Row(
                Modifier.fillMaxWidth().tapOrHold(onClick = onOpen, onLongClick = { if (selected != null) onOpen() else menu = true }).padding(vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected != null) SelectMark(selected, Modifier)
                else Icon(
                    if (e is Notebook) Icons.Outlined.EditNote else Icons.AutoMirrored.Outlined.MenuBook,
                    null, tint = Ink, modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.title, color = Ink, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (favorite) Icon(Icons.Filled.Star, "Favorite", tint = Ink, modifier = Modifier.padding(start = 6.dp).size(13.dp))
                }
                Text(Formatter.formatShortFileSize(context, e.sizeBytes), color = Muted, fontSize = 17.sp, textAlign = TextAlign.End, modifier = Modifier.width(90.dp))
                Text(pageText(e), color = Muted, fontSize = 17.sp, textAlign = TextAlign.End, modifier = Modifier.width(124.dp))
                val time = if (sort == SortOrder.OPENED && e.opened > 0) e.opened else e.modified
                Text(shortDate(time), color = Muted, fontSize = 17.sp, textAlign = TextAlign.End, modifier = Modifier.width(110.dp))
            }
            HoldMenu(menu, e, favorite, onDismiss = { menu = false }, actions = actions)
        }
        HorizontalDivider(color = Rule, thickness = 0.5.dp)
    }
}

private fun pageText(e: Entry): String = when (e) {
    is Notebook -> if (e.pages.size == 1) "1 page" else "${e.pages.size} pages"
    is Book -> progressText(e, short = false) ?: "—"
}

private fun progressText(b: Book, short: Boolean): String? = when {
    b.page != null && b.totalPages != null && b.totalPages > 0 ->
        if (short) "${(100f * b.page / b.totalPages).toInt().coerceIn(0, 100)}%" else "${b.page} of ${b.totalPages}"
    b.progress != null -> "${(b.progress * 100).toInt().coerceIn(0, 100)}%"
    !short && b.totalPages != null -> "${b.totalPages} pages"
    else -> null
}

private fun shortDate(time: Long): String {
    if (time <= 0) return "—"
    val then = Calendar.getInstance().apply { timeInMillis = time }
    val now = Calendar.getInstance()
    val pattern = if (then.get(Calendar.YEAR) == now.get(Calendar.YEAR)) "MMM d" else "MMM d, yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
}

// ---------------------------------------------------------------------- status strip

@Composable
private fun StatusStrip(slider: (@Composable () -> Unit)?, page: Int, onPage: (Int) -> Unit, percent: Int, charging: Boolean, wifi: WifiState, onBattery: () -> Unit, onWifi: () -> Unit) {
    Column {
        HorizontalDivider(color = Ink, thickness = 1.dp)
        Row(
            Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: battery and Wi-Fi. Same width as the right side, so the dots stay centered.
            Row(Modifier.width(SIDE_WIDTH), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.tap(onClick = onBattery), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (charging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd, "Battery", tint = Ink, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (percent >= 0) "$percent%" else "—", color = Ink, fontSize = 15.sp)
                }
                Spacer(Modifier.width(18.dp))
                Row(Modifier.tap(onClick = onWifi), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (wifi == WifiState.OFF) Icons.Outlined.WifiOff else Icons.Outlined.Wifi, "Wi-Fi", tint = Ink, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(wifi.label, color = Ink, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            // Where you are: Calendar Memo, My files, Apps. Tap a dot to go there.
            for (i in 0..2) {
                Box(
                    Modifier
                        .tap { onPage(i) }
                        .padding(7.dp)
                        .size(12.dp)
                        .border(1.dp, Ink, CircleShape)
                        .background(if (i == page) Ink else Paper, CircleShape),
                )
            }
            Spacer(Modifier.weight(1f))
            // Right: the thumbnail-size slider (grid view only).
            Box(Modifier.width(SIDE_WIDTH), contentAlignment = Alignment.CenterEnd) { slider?.invoke() }
        }
    }
}

private val SIDE_WIDTH = 220.dp

// ---------------------------------------------------------------------- side menu

/** Shown in the About box (tap the name and version at the bottom of the side menu). */
const val CREDIT = "Design by Intelligent Storage using Claude Opus 5.5, Effort: High"

@Composable
private fun Drawer(
    scope: Scope,
    booxIcons: Map<Apps.BooxApp, Bitmap?>,
    onScope: (Scope) -> Unit,
    onBoox: (Apps.BooxApp) -> Unit,
    onAllApps: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
    trashCount: Int,
    trashOpen: Boolean,
    onTrash: () -> Unit,
) {
    val scope = if (trashOpen) null else scope
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(255.dp).fillMaxHeight().background(Paper)) {
            Text("Menu", fontFamily = FontFamily.Serif, fontSize = 30.sp, color = Ink, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 12.dp))
            DrawerItem("My files", Icons.Outlined.Folder, scope == Scope.ALL) { onScope(Scope.ALL) }
            DrawerItem("Notebooks", Icons.Outlined.EditNote, scope == Scope.NOTEBOOKS) { onScope(Scope.NOTEBOOKS) }
            DrawerItem("Books", Icons.AutoMirrored.Outlined.MenuBook, scope == Scope.BOOKS) { onScope(Scope.BOOKS) }
            DrawerItem("Favorites", Icons.Outlined.StarBorder, scope == Scope.FAVORITES) { onScope(Scope.FAVORITES) }
            Text("BOOX apps", color = Muted, fontSize = 17.sp, modifier = Modifier.padding(start = 22.dp, top = 20.dp, bottom = 4.dp))
            DrawerItem("Notes", Icons.Outlined.EditNote, image = booxIcons[Apps.BooxApp.NOTES]) { onBoox(Apps.BooxApp.NOTES) }
            DrawerItem("Library", Icons.AutoMirrored.Outlined.LibraryBooks, image = booxIcons[Apps.BooxApp.LIBRARY]) { onBoox(Apps.BooxApp.LIBRARY) }
            DrawerItem("Calendar Memo", Icons.Outlined.CalendarMonth, image = booxIcons[Apps.BooxApp.CALENDAR]) { onBoox(Apps.BooxApp.CALENDAR) }
            DrawerItem("Store", Icons.Outlined.Storefront, image = booxIcons[Apps.BooxApp.STORE]) { onBoox(Apps.BooxApp.STORE) }
            DrawerItem("Storage", Icons.Outlined.FolderOpen, image = booxIcons[Apps.BooxApp.STORAGE]) { onBoox(Apps.BooxApp.STORAGE) }
            DrawerItem("All apps", Icons.Outlined.Apps, onClick = onAllApps)
            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = Ink, thickness = 1.dp)
            DrawerItem(if (trashCount > 0) "Trash ($trashCount)" else "Trash", Icons.Outlined.Delete, trashOpen, onClick = onTrash)
            DrawerItem("Settings", Icons.Outlined.Settings, onClick = onSettings)
            // Name and version; tapping them shows the About box with the credit.
            val context = LocalContext.current
            val version = remember { Apps.versionName(context) }
            var about by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .tap { about = true }
                    .padding(start = 22.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
            ) {
                Text("reBooxable", fontFamily = FontFamily.Serif, fontSize = 17.sp, color = Ink)
                Text("Version $version", color = Muted, fontSize = 13.sp)
            }
            if (about) AboutDialog(version, onDismiss = { about = false })
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Ink))
        // Tapping outside the menu closes it.
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0x14000000)).tap(onClick = onClose))
    }
}

@Composable
private fun DrawerItem(label: String, icon: ImageVector, selected: Boolean = false, image: Bitmap? = null, onClick: () -> Unit) {
    val fg = if (selected) Paper else Ink
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) Ink else Paper)
            .tap(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // BOOX apps show their own colored icons; everything else uses line icons.
        if (image != null) {
            Image(image.asImageBitmap(), contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Icon(icon, null, tint = fg, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(if (image != null) 14.dp else 20.dp))
        Text(label, color = fg, fontSize = 22.sp)
    }
}

// ---------------------------------------------------------------------- hold menu

/** What holding a notebook or book can do. */
class ItemActions(
    val onFavorite: (Entry) -> Unit,
    val onMove: (Entry) -> Unit,
    val onRename: (Entry) -> Unit,
    val onDelete: (Entry) -> Unit,
    val onSelect: (Entry) -> Unit,
)

class FolderActions(
    val onRename: (Folder) -> Unit,
    val onMove: (Folder) -> Unit,
    val onDelete: (Folder) -> Unit,
)

@Composable
private fun HoldMenu(expanded: Boolean, e: Entry, favorite: Boolean, onDismiss: () -> Unit, actions: ItemActions) {
    InkMenu(expanded, onDismiss = onDismiss) {
        MenuRow(if (favorite) "Remove from favorites" else "Add to favorites", if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder) {
            onDismiss()
            actions.onFavorite(e)
        }
        MenuRow("Move to…", Icons.Outlined.DriveFileMove) {
            onDismiss()
            actions.onMove(e)
        }
        MenuRow("Rename", Icons.Outlined.DriveFileRenameOutline) {
            onDismiss()
            actions.onRename(e)
        }
        MenuRow("Delete", Icons.Outlined.Delete) {
            onDismiss()
            actions.onDelete(e)
        }
        MenuRow("Select", Icons.Outlined.CheckCircle) {
            onDismiss()
            actions.onSelect(e)
        }
    }
}

@Composable
private fun RenameDialog(entry: Entry, onRename: (String) -> String?, onDismiss: () -> Unit) {
    val start = if (entry is Book) java.io.File(entry.path).nameWithoutExtension else entry.title
    var name by remember { mutableStateOf(start) }
    var error by remember { mutableStateOf<String?>(null) }
    val note = when (entry) {
        is Book -> "Renames the file${if (entry.extension.isNotEmpty()) " (it stays a .${entry.extension})" else ""}. " +
            "The BOOX Library may treat it as a new book, so its reading position there could reset."
        is Notebook -> "BOOX Notes renames the notebook. The new name shows here a moment later."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text("Rename", fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it; error = null }, singleLine = true, textStyle = TextStyle(fontSize = 19.sp))
                Text(note, color = Muted, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(it, color = Ink, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onRename(name) }) { Text("Rename", color = Ink, fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

@Composable
private fun DeleteDialog(entry: Entry, toTrash: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val message = when {
        entry is Notebook -> "It goes to the Trash (BOOX Notes' recycle bin). You can restore it from ☰ › Trash."
        toTrash -> "It goes to the Trash (the BOOX Library's recycle bin). You can restore it from ☰ › Trash."
        else -> "The BOOX Library hasn't seen this book yet, so it can't go to the Trash. " +
            "This permanently deletes the file from your tablet. It can't be undone."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text("Delete “${entry.title}”?", fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp) },
        text = { Text(message, color = Ink, fontSize = 18.sp) },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = Ink, fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

/**
 * Deleting a folder. An empty one just asks to confirm. One with things in it offers
 * to move them out first, or (after a second, explicit confirmation) to delete them too.
 */
@Composable
private fun DeleteFolderDialog(
    folder: Folder,
    contents: HomeViewModel.FolderContents,
    parentName: String,
    onDelete: (deleteContents: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmAll by remember { mutableStateOf(false) }
    fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
    val what = listOfNotNull(
        contents.notebooks.size.takeIf { it > 0 }?.let { count(it, "notebook", "notebooks") },
        contents.books.size.takeIf { it > 0 }?.let { count(it, "book", "books") },
        contents.folders.size.takeIf { it > 0 }?.let { count(it, "folder", "folders") },
    ).joinToString(", ")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text("Delete “${folder.name}”?", fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    contents.isEmpty -> Text(
                        "This folder is empty. Its BOOX Notes folder and Library bookshelf are both removed.",
                        color = Ink, fontSize = 18.sp,
                    )
                    !confirmAll -> {
                        Text("This folder contains $what.", color = Ink, fontSize = 18.sp)
                        if (contents.notebooks.isNotEmpty() || contents.books.isNotEmpty()) {
                            DialogChoice("Move everything to “$parentName”, then delete the folder") { onDelete(false) }
                        } else {
                            DialogChoice("Delete the folder and the empty folders inside it") { onDelete(false) }
                        }
                        DialogChoice("Delete the folder and everything in it…") { confirmAll = true }
                    }
                    else -> {
                        val parts = buildList {
                            if (contents.notebooks.isNotEmpty()) add(
                                "${count(contents.notebooks.size, "notebook goes", "notebooks go")} to the Trash, where you can restore them (☰ › Trash)."
                            )
                            if (contents.books.isNotEmpty()) add(
                                "${count(contents.books.size, "book goes", "books go")} to the Trash too. A book the BOOX Library hasn't seen yet is deleted permanently instead."
                            )
                        }
                        Text(parts.joinToString("\n\n").ifEmpty { "Everything inside is removed." }, color = Ink, fontSize = 18.sp)
                        DialogChoice("Delete everything") { onDelete(true) }
                    }
                }
            }
        },
        confirmButton = {
            if (contents.isEmpty) TextButton(onClick = { onDelete(false) }) { Text("Delete", color = Ink, fontSize = 18.sp) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

/** A full-width outlined choice inside a dialog. */
@Composable
private fun DialogChoice(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Ink,
        fontSize = 18.sp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Ink, RoundedCornerShape(6.dp))
            .tap(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}

// ---------------------------------------------------------------------- dialogs and first run

@Composable
private fun NewFolderDialog(where: String, onCreate: (String) -> String?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text("New folder", fontFamily = FontFamily.Serif, color = Ink, fontSize = 26.sp) },
        text = {
            Column {
                Text("In $where", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null }, singleLine = true,
                    placeholder = { Text("Folder name") }, textStyle = TextStyle(fontSize = 19.sp),
                )
                Text(
                    "Makes a folder in BOOX Notes and a bookshelf in the BOOX Library with this name, so notebooks and books can both go in it.",
                    color = Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp),
                )
                error?.let { Text(it, color = Ink, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onCreate(name) }) { Text("Create", color = Ink, fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

/** "Move to…": pick a folder (or none) for a notebook or book. */
@Composable
private fun MoveDialog(
    title: String,
    here: Set<String>,
    tree: List<Pair<Folder, Int>>,
    onMove: (String?) -> Unit,
    onDismiss: () -> Unit,
    /** Folders that can't be picked (a folder and the folders inside it, when moving a folder). */
    excluded: Set<String> = emptySet(),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text(title, fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                item {
                    MoveRow("My files (no folder)", Icons.Outlined.Home, depth = 0, current = here.isEmpty()) { onMove(null) }
                }
                items(tree.filter { it.first.id !in excluded }, key = { it.first.id }) { (f, depth) ->
                    MoveRow(f.name, Icons.Outlined.Folder, depth, current = f.id in here) { onMove(f.id) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

@Composable
private fun MoveRow(name: String, icon: ImageVector, depth: Int, current: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tap(onClick = onClick)
            .padding(start = (depth * 22).dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Ink, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(name, color = Ink, fontSize = 18.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (current) Text("here now", color = Muted, fontSize = 14.sp)
    }
}

@Composable
private fun AccessScreen(modifier: Modifier) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxWidth().padding(36.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Allow access to your files", fontFamily = FontFamily.Serif, fontSize = 28.sp, color = Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text(
            "reBooxable needs \"All files access\" to show your books and the notebooks from BOOX Notes. " +
                "Changes to notebooks are always made by BOOX Notes itself.",
            fontSize = 18.sp, color = Ink, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = { requestAllFilesAccess(context) }) { Text("Allow access", fontSize = 18.sp) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { context.startActivity(Intent(context, AllAppsActivity::class.java)) }) { Text("All apps", color = Ink) }
    }
}

private fun requestAllFilesAccess(context: Context) {
    val direct = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
    try {
        context.startActivity(direct)
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

/**
 * A sideways swipe anywhere on this area. Vertical scrolling inside still works;
 * only a clear left or right drag counts.
 */
private fun Modifier.swipe(onLeft: (() -> Unit)? = null, onRight: (() -> Unit)? = null): Modifier =
    pointerInput(onLeft != null, onRight != null) {
        // Watches the finger before the folders, tiles and list underneath see it, so a
        // swipe counts wherever it starts. Once a move is clearly sideways, it's taken
        // over (so it doesn't also open the item it started on). Mostly-vertical moves
        // are left alone for scrolling.
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dx = 0f
            var dy = 0f
            var sideways = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                dx += change.position.x - change.previousPosition.x
                dy += change.position.y - change.previousPosition.y
                if (!sideways && abs(dx) > slop * 2 && abs(dx) > abs(dy) * 1.5f) sideways = true
                if (sideways) change.consume()
                if (!change.pressed) break
            }
            if (sideways && abs(dx) > 120f) {
                if (dx < 0) onLeft?.invoke() else onRight?.invoke()
            }
        }
    }

/** The page to the right of My files: every app, with pinned ones on top. */
@Composable
private fun AppsPage(modifier: Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    val apps = rememberAllApps()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp).swipe(onRight = onBack),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTap(Icons.AutoMirrored.Outlined.ArrowBack, "Back to My files", size = 24, onClick = onBack)
            Text("Apps", fontFamily = FontFamily.Serif, fontSize = 30.sp, color = Ink)
            Spacer(Modifier.weight(1f))
            Text("Hold an app to pin or uninstall", color = Muted, fontSize = 17.sp, modifier = Modifier.padding(end = 8.dp))
        }
        HorizontalDivider(color = Ink, thickness = 1.dp)
        AppsGrid(apps, Modifier.weight(1f), onSwipePastStart = onBack) { app -> Apps.launch(context, app.component) }
    }
}

// ---------------------------------------------------------------------- select mode

/** Replaces the top bar while selecting: how many are selected, and what to do with them. */
@Composable
private fun SelectionBar(count: Int, onMove: () -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTap(Icons.Outlined.Close, "Stop selecting", onClick = onDone)
        Text(
            if (count == 1) "1 selected" else "$count selected",
            color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif,
            modifier = Modifier.padding(start = 8.dp).weight(1f),
        )
        Pill("Move to…", Icons.Outlined.DriveFileMove, onClick = onMove)
        Spacer(Modifier.width(12.dp))
        Pill("Delete", Icons.Outlined.Delete, onClick = onDelete)
    }
}

/** The round check mark on items while selecting. */
@Composable
private fun SelectMark(selected: Boolean, modifier: Modifier) {
    Icon(
        if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
        contentDescription = if (selected) "Selected" else "Not selected",
        tint = Ink,
        modifier = modifier.background(Paper, RoundedCornerShape(50)).size(26.dp),
    )
}

@Composable
private fun DeleteManyDialog(notebooks: Int, books: Int, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val total = notebooks + books
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text("Delete $total ${if (total == 1) "item" else "items"}?", fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp) },
        text = {
            Text(
                "They go to the Trash (BOOX Notes' and the BOOX Library's recycle bins). You can restore them from ☰ › Trash. " +
                    "A book the BOOX Library hasn't seen yet can't go to the Trash and is deleted permanently.",
                color = Ink, fontSize = 18.sp,
            )
        },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = Ink, fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

/** Asks for a name: used to rename folders. Returns an error from [onConfirm] to show, or null to close. */
@Composable
private fun NameDialog(title: String, start: String, note: String, confirm: String, onConfirm: (String) -> String?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(start) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text(title, fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it; error = null }, singleLine = true, textStyle = TextStyle(fontSize = 19.sp))
                Text(note, color = Muted, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(it, color = Ink, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onConfirm(name) }) { Text(confirm, color = Ink, fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
    )
}

// ---------------------------------------------------------------------- trash

/**
 * The Trash: notebooks in BOOX Notes' recycle bin and books in the BOOX Library's,
 * newest first. Tap an item to restore it or delete it for good.
 */
@Composable
private fun TrashPage(
    trash: List<TrashItem>,
    busy: String?,
    modifier: Modifier,
    onRestore: (List<TrashItem>) -> Unit,
    onPurge: (List<TrashItem>) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirmPurge by remember { mutableStateOf<List<TrashItem>?>(null) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTap(Icons.AutoMirrored.Outlined.ArrowBack, "Back to My files", size = 24, onClick = onClose)
            Text("Trash", fontFamily = FontFamily.Serif, fontSize = 30.sp, color = Ink, modifier = Modifier.weight(1f))
            if (trash.isNotEmpty()) {
                Pill("Restore all", Icons.Outlined.Restore, onClick = { onRestore(trash) })
                Spacer(Modifier.width(12.dp))
                Pill("Empty trash", Icons.Outlined.DeleteForever, onClick = { confirmPurge = trash })
            }
        }
        HorizontalDivider(color = Ink, thickness = 1.dp)
        busy?.let { Text(it, color = Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 24.dp, top = 6.dp)) }
        if (trash.isEmpty()) {
            Text(
                "The Trash is empty. Deleted notebooks and books wait here until you restore them or delete them for good.",
                color = Muted, fontSize = 20.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(32.dp),
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
                items(trash, key = { it.key }) { item ->
                    Column {
                        Box {
                            Row(
                                Modifier.fillMaxWidth().tapOrHold(onClick = { menuFor = item.key }, onLongClick = { menuFor = item.key }).padding(vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (item.kind == Kind.NOTE) Icons.Outlined.EditNote else Icons.AutoMirrored.Outlined.MenuBook,
                                    null, tint = Ink, modifier = Modifier.size(24.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(item.title, color = Ink, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(Formatter.formatShortFileSize(context, item.sizeBytes), color = Muted, fontSize = 17.sp, textAlign = TextAlign.End, modifier = Modifier.width(90.dp))
                                Text("Deleted ${shortDate(item.deletedAt)}", color = Muted, fontSize = 17.sp, textAlign = TextAlign.End, modifier = Modifier.width(170.dp))
                            }
                            InkMenu(menuFor == item.key, onDismiss = { menuFor = null }) {
                                MenuRow("Restore", Icons.Outlined.Restore) {
                                    menuFor = null
                                    onRestore(listOf(item))
                                }
                                MenuRow("Delete for good", Icons.Outlined.DeleteForever) {
                                    menuFor = null
                                    confirmPurge = listOf(item)
                                }
                            }
                        }
                        HorizontalDivider(color = Rule, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
    confirmPurge?.let { list ->
        AlertDialog(
            onDismissRequest = { confirmPurge = null },
            containerColor = Paper,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
            title = {
                Text(
                    if (list.size == 1) "Delete “${list[0].title}” for good?" else "Delete ${list.size} items for good?",
                    fontFamily = FontFamily.Serif, color = Ink, fontSize = 24.sp,
                )
            },
            text = { Text("This can't be undone.", color = Ink, fontSize = 18.sp) },
            confirmButton = { TextButton(onClick = { confirmPurge = null; onPurge(list) }) { Text("Delete for good", color = Ink, fontSize = 18.sp) } },
            dismissButton = { TextButton(onClick = { confirmPurge = null }) { Text("Cancel", color = Ink, fontSize = 18.sp) } },
        )
    }
}

/** About reBooxable: stays open until you tap outside it. */
@Composable
private fun AboutDialog(version: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, Ink, RoundedCornerShape(8.dp)),
        title = { Text("reBooxable", fontFamily = FontFamily.Serif, color = Ink, fontSize = 26.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Version $version", color = Muted, fontSize = 17.sp)
                Text(CREDIT, color = Ink, fontSize = 18.sp)
                Text("Free and open source under the MIT license.", color = Muted, fontSize = 16.sp)
            }
        },
        confirmButton = {},
    )
}
