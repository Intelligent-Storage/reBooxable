package io.github.intelligent_storage.rebooxable.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Opens books, notebooks, the BOOX apps and everything else. */
object Apps {
    const val NOTES_PACKAGE = "com.onyx.android.note"
    const val READER_PACKAGE = "com.onyx.kreader"
    /** The BOOX reader's only exported screen on firmware 4.3, which handles opening files. */
    private const val READER_SCREEN = "com.onyx.kreader.ui.ReaderHomeActivity"

    /**
     * The BOOX screens in the side menu. [labels] are names they may show under,
     * [hints] are words that may appear in their screen (class) names. Only BOOX's
     * own apps (com.onyx...) are ever matched, never a same-named app from elsewhere.
     */
    enum class BooxApp(
        val label: String,
        val labels: List<String>,
        val packages: List<String>,
        val hints: List<String>,
        /** Section name for the BOOX launcher's "open module" request (OnyxAndroidDemo, OpenKcbActivity). */
        val module: String?,
        /** Words that may appear in the BOOX launcher's own icon for this screen. */
        val iconWords: List<String>,
    ) {
        NOTES("Notes", listOf("Notes", "Note", "Notebook"), listOf(NOTES_PACKAGE), listOf("notemanager", "notehome", "notelist"), "OPEN_NOTE", listOf("note")),
        LIBRARY("Library", listOf("Library"), emptyList(), listOf("library"), "OPEN_LIBRARY", listOf("library")),
        STORE("Store", listOf("Store", "Bookstore", "BOOX Store", "Shop"), emptyList(), listOf("shopcontainer", "bookstore", "shop"), "OPEN_SHOP", listOf("shop", "store")),
        STORAGE("Storage", listOf("Storage", "File Manager"), emptyList(), listOf("storagecontainer", "storage", "filemanager"), "OPEN_STORAGE", listOf("storage")),
        CALENDAR("Calendar Memo", listOf("Calendar Memo", "Calendar"), emptyList(), listOf("calendar"), null, emptyList()),
    }

    private fun isBoox(pkg: String) = pkg == "com.onyx" || pkg.startsWith("com.onyx.")

    /** Screens seen on the Note Air6 C (firmware 4.3.1) diagnostics, tried first. */
    // Library and Storage aren't listed: their standalone screens (LibraryActivity,
    // StorageContainerActivity) open blank, so those go through the launcher instead.
    private val KNOWN: Map<BooxApp, List<String>> = mapOf(
        BooxApp.CALENDAR to listOf("com.onyx.mail/com.onyx.mail.calendar.ui.CalendarActivity"),
        BooxApp.STORE to listOf(
            "com.onyx/com.onyx.common.shop.ui.ShopContainerActivity",
            "com.onyx.appmarket/com.onyx.appmarket.activity.AppMarketActivity",
        ),
    )

    /** The BOOX launcher's main screens, which accept an "open this section" request. */
    private val LAUNCHER_MAINS = listOf(
        "com.onyx/com.onyx.tablet.main.ui.TabletMainActivity",
        "com.onyx/com.onyx.main.ui.MainActivity",
    )

    private fun exported(context: Context, c: ComponentName): Boolean =
        runCatching { context.packageManager.getActivityInfo(c, 0).exported }.getOrDefault(false)

    /** Asks the BOOX launcher to open one of its sections (Notes, Storage, ...). */
    private fun openModule(context: Context, action: String): Boolean {
        val json = org.json.JSONObject().put("action", action).put("jumpPath", "").toString()
        for (flat in LAUNCHER_MAINS) {
            val c = ComponentName.unflattenFromString(flat) ?: continue
            if (!exported(context, c)) continue
            // Notes, Library and Storage are all the same BOOX screen, which only reads
            // which section to show when it first starts. Reusing a copy that's already
            // open would show whichever section opened first, so the old one is closed
            // (CLEAR_TASK) and a fresh one starts on the section asked for.
            val intent = Intent().setComponent(c).putExtra("json", json)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (start(context, intent, quiet = true)) return true
        }
        return false
    }

    private fun isTestScreen(c: ComponentName) =
        c.className.contains(".test.") || c.className.substringAfterLast('.').contains("Test")

    /** This app's version, e.g. "0.1.0". */
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

    data class AppEntry(val label: String, val component: ComponentName)

    /** Apps the user installed can be uninstalled; ones built into the tablet can't. */
    fun canUninstall(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName) return false
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Shows Android's own "Uninstall this app?" confirmation. */
    fun uninstall(context: Context, packageName: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            appInfo(context, packageName)
        }
    }

    /** The app's page in Android Settings (storage, permissions, force stop, uninstall). */
    fun appInfo(context: Context, packageName: String) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't open the app's settings.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchables(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
            .sortedBy { it.label.lowercase() }
    }

    /** The BOOX home screen (or any other home app), so it's always one tap away. */
    fun otherHomeScreens(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.packageName != "com.android.settings" }
            .map { AppEntry(it.loadLabel(pm).toString() + " home screen", ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
    }

    fun launch(context: Context, component: ComponentName) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        start(context, intent)
    }

    /** Screens in BOOX apps that are meant to be opened directly (they handle the MAIN action). */
    fun booxEntryScreens(context: Context): List<AppEntry> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN), PackageManager.MATCH_ALL)
            .filter { isBoox(it.activityInfo.packageName) && it.activityInfo.exported }
            .map { AppEntry(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
            .distinctBy { it.component }
    }

    /** Finds a BOOX screen: known names, the app's own launcher entry, then by name. */
    fun find(context: Context, app: BooxApp): ComponentName? {
        val pm = context.packageManager
        for (flat in KNOWN[app].orEmpty()) {
            val c = ComponentName.unflattenFromString(flat) ?: continue
            if (exported(context, c)) return c
        }
        for (pkg in app.packages) {
            pm.getLaunchIntentForPackage(pkg)?.component?.let { return it }
        }
        val launcherEntries = launchables(context).filter { isBoox(it.component.packageName) }
        for (label in app.labels) {
            launcherEntries.firstOrNull { it.label.equals(label, ignoreCase = true) }?.let { return it.component }
        }
        // Skip BOOX's internal test screens (e.g. Notes' TestActivity).
        val entries = booxEntryScreens(context).filterNot { isTestScreen(it.component) }
        for (label in app.labels) {
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) }?.let { return it.component }
        }
        // Screen names, e.g. "...LibraryActivity". Never the note-writing screen.
        val inPackage = if (app.packages.isNotEmpty()) entries.filter { it.component.packageName in app.packages } else entries
        for (hint in app.hints) {
            inPackage.firstOrNull {
                val simple = it.component.className.substringAfterLast('.').lowercase()
                simple.contains(hint) && !simple.contains("scribble")
            }?.let { return it.component }
        }
        return null
    }

    /** The app's own icon (BOOX's colored ones), or null if it can't be loaded. */
    fun icon(context: Context, component: ComponentName): android.graphics.drawable.Drawable? =
        try { context.packageManager.getActivityIcon(component) } catch (e: Exception) { null }

    fun openBoox(context: Context, app: BooxApp) {
        // Notes, Library and Storage live inside the BOOX launcher, so ask it for that section.
        // (Store and Calendar Memo have working screens of their own, found below.)
        if (app != BooxApp.STORE && app.module != null && openModule(context, app.module)) return
        val component = find(context, app)
        if (component != null) {
            val intent = Intent().setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (start(context, intent, quiet = true)) return
        }
        if (app == BooxApp.STORE && app.module != null && openModule(context, app.module)) return
        val home = otherHomeScreens(context).firstOrNull()
        if (home != null) {
            Toast.makeText(context, "Couldn't open ${app.label} on its own, so opening the BOOX home screen.", Toast.LENGTH_LONG).show()
            start(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(home.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            Toast.makeText(context, "Couldn't find ${app.label}.", Toast.LENGTH_LONG).show()
        }
    }

    /** The icon for a BOOX entry in the side menu: BOOX's own colored one, else the app's icon. */
    fun menuIcon(context: Context, app: BooxApp, component: ComponentName?): android.graphics.drawable.Drawable? {
        // Calendar Memo is its own app, so its own icon is the right one.
        if (app == BooxApp.CALENDAR) return component?.let { icon(context, it) }
        booxIcon(context, app)?.let { return it }
        if (app == BooxApp.NOTES) {
            runCatching { context.packageManager.getApplicationIcon(NOTES_PACKAGE) }.getOrNull()?.let { return it }
        }
        // Screens inside the BOOX launcher would just show the launcher's own icon, so skip those.
        if (component != null && component.packageName != "com.onyx") return icon(context, component)
        return null
    }

    // ------------------------------------------------------------------ BOOX's own colored icons

    private var launcherDrawables: List<Pair<String, Int>>? = null

    /**
     * Names and ids of every drawable in the BOOX launcher app. Android has no
     * "list resources" call, so this walks the resource id range once.
     */
    fun launcherDrawableNames(context: Context): List<Pair<String, Int>> {
        launcherDrawables?.let { return it }
        val out = ArrayList<Pair<String, Int>>()
        val res = try { context.packageManager.getResourcesForApplication("com.onyx") } catch (e: Exception) { null }
        if (res != null) {
            for (type in 1..0x3f) {
                val base = 0x7f000000 or (type shl 16)
                val typeName = try { res.getResourceTypeName(base) } catch (e: Exception) { null } ?: continue
                if (typeName != "drawable" && typeName != "mipmap") continue
                var misses = 0
                var entry = 0
                while (misses < 64 && entry < 0x10000) {
                    val id = base or entry
                    try {
                        out.add(res.getResourceEntryName(id) to id)
                        misses = 0
                    } catch (e: Exception) {
                        misses++
                    }
                    entry++
                }
            }
        }
        launcherDrawables = out
        return out
    }

    /** The BOOX launcher's own icons for each screen, as named on firmware 4.3.1. */
    private val ICON_NAMES = mapOf(
        BooxApp.NOTES to listOf("app_note", "function_icon_note_vector", "home_note"),
        BooxApp.LIBRARY to listOf("app_library", "function_app_library_vector", "home_library"),
        BooxApp.STORE to listOf("app_shop", "function_icon_shop_vector", "home_shop"),
        BooxApp.STORAGE to listOf("app_storage", "home_storage"),
    )

    /** The colored icon the BOOX home screen uses for [app], if one can be found. */
    fun booxIcon(context: Context, app: BooxApp): android.graphics.drawable.Drawable? {
        val res = try { context.packageManager.getResourcesForApplication("com.onyx") } catch (e: Exception) { null }
        if (res != null) {
            for (name in ICON_NAMES[app].orEmpty()) {
                for (type in listOf("drawable", "mipmap")) {
                    @Suppress("DiscouragedApi")
                    val id = res.getIdentifier(name, type, "com.onyx")
                    if (id != 0) runCatching { res.getDrawable(id, null) }.getOrNull()?.let { return it }
                }
            }
        }
        // A firmware with different names: fall back to searching all of them.
        val names = launcherDrawableNames(context)
        fun score(name: String): Int {
            val n = name.lowercase()
            if (app.iconWords.none { n.contains(it) }) return -1
            var s = 0
            if (n.startsWith("ic_") || n.startsWith("icon")) s += 4
            if (n.contains("tablet") || n.contains("desktop") || n.contains("app") || n.contains("func")) s += 3
            if (n.contains("color") || n.contains("colour")) s += 2
            for (bad in listOf("select", "press", "disable", "gray", "grey", "small", "bg", "shadow", "tab_", "arrow", "empty", "guide", "tutorial", "dialog", "menu")) if (n.contains(bad)) s -= 5
            return s
        }
        val best = names.map { it to score(it.first) }.filter { it.second >= 4 }.maxByOrNull { it.second } ?: return null
        return try {
            context.packageManager.getResourcesForApplication("com.onyx").getDrawable(best.first.second, null)
        } catch (e: Exception) {
            null
        }
    }

    fun openSettings(context: Context) = start(context, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openWifiSettings(context: Context) = start(context, Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openBatterySettings(context: Context) = start(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    // ------------------------------------------------------------------ BOOX Notes, directly

    /** Documented in BOOX's OnyxAndroidDemo (NoteConstants / NoteDemoActivity). */
    private const val SCRIBBLE_ACTIVITY = "com.onyx.android.note.note.ui.ScribbleActivity"
    private const val OPEN_NOTE_BEAN = "OPEN_NOTE_BEAN"

    /**
     * The Notes app's writing screen. Uses the documented class if it's still
     * exported, otherwise any exported screen whose name ends in ScribbleActivity
     * (in case a firmware update moved it).
     */
    fun scribbleComponent(context: Context): ComponentName? {
        val info = try {
            context.packageManager.getPackageInfo(NOTES_PACKAGE, PackageManager.GET_ACTIVITIES)
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val exported = info.activities?.filter { it.exported } ?: return null
        val match = exported.firstOrNull { it.name == SCRIBBLE_ACTIVITY }
            ?: exported.firstOrNull { it.name.endsWith(".ScribbleActivity") }
            ?: return null
        return ComponentName(NOTES_PACKAGE, match.name)
    }

    /**
     * Opens one notebook in BOOX Notes. [documentId] is the notebook's uniqueId,
     * or null to start a new notebook called [title]. Returns false if the writing
     * screen couldn't be started (the caller then opens the Notes app instead).
     */
    fun openNoteDirectly(context: Context, documentId: String?, title: String, folderId: String? = null): Boolean {
        val component = scribbleComponent(context) ?: return false
        val bean = org.json.JSONObject()
            .put("title", title)
            .put("jumpBackToNote", false)
        if (documentId != null) bean.put("documentId", documentId)
        // A new notebook goes into this BOOX Notes folder.
        if (documentId == null && folderId != null) bean.put("parentUniqueId", folderId)
        val intent = Intent()
            .setComponent(component)
            .putExtra(OPEN_NOTE_BEAN, bean.toString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(context, intent, quiet = true)
    }

    fun openBook(context: Context, book: Book) {
        val file = File(book.path)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(book.extension)
            ?: when (book.extension) {
                "epub" -> "application/epub+zip"
                "mobi", "azw", "azw3" -> "application/x-mobipocket-ebook"
                "fb2" -> "application/x-fictionbook+xml"
                "djvu", "djv" -> "image/vnd.djvu"
                "cbz" -> "application/vnd.comicbook+zip"
                else -> "application/octet-stream"
            }
        // The BOOX reader keeps progress per file path, so it must get the book's real path.
        // Handing it a shared copy instead makes it save that copy in Download and keep
        // progress on the copy, so that's only a last resort for books BOOX can't open.
        val prefs = Prefs(context)
        val readerInstalled = try {
            context.packageManager.getPackageInfo(READER_PACKAGE, 0); true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
        if (readerInstalled) {
            val fileUri = Uri.fromFile(file)
            // 1. The reader's screen that opens files, named directly (as in BOOX's sample).
            val readerScreen = ComponentName(READER_PACKAGE, READER_SCREEN)
            if (exported(context, readerScreen)) {
                val direct = Intent(Intent.ACTION_VIEW).setDataAndType(fileUri, mime).setComponent(readerScreen)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (start(context, direct, quiet = true)) { prefs.lastOpenMethod = "reader screen, file path"; return }
            }
            // 2. Any reader screen that accepts the file path.
            val byPath = Intent(Intent.ACTION_VIEW).setDataAndType(fileUri, mime).setPackage(READER_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (start(context, byPath, quiet = true)) { prefs.lastOpenMethod = "reader, file path"; return }
            // 3. The file's entry in Android's media index, which still points at the real file.
            mediaStoreUri(context, file)?.let { media ->
                val byMedia = Intent(Intent.ACTION_VIEW).setDataAndType(media, mime).setPackage(READER_PACKAGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (start(context, byMedia, quiet = true)) { prefs.lastOpenMethod = "reader, media index"; return }
            }
        }
        // 4. Last resort: let the user pick an app (that app may make its own copy).
        prefs.lastOpenMethod = "shared copy (other app)"
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        start(context, intent)
    }

    /** The book's content:// address in Android's media index, if it's indexed. */
    private fun mediaStoreUri(context: Context, file: File): Uri? = try {
        val files = android.provider.MediaStore.Files.getContentUri("external")
        @Suppress("DEPRECATION")
        context.contentResolver.query(
            files, arrayOf(android.provider.MediaStore.MediaColumns._ID),
            "${android.provider.MediaStore.MediaColumns.DATA} = ?", arrayOf(file.path), null,
        )?.use { c -> if (c.moveToFirst()) android.content.ContentUris.withAppendedId(files, c.getLong(0)) else null }
    } catch (e: Exception) {
        null
    }

    private fun start(context: Context, intent: Intent, quiet: Boolean = false): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        if (!quiet) Toast.makeText(context, "No app can open this.", Toast.LENGTH_LONG).show()
        false
    } catch (e: SecurityException) {
        if (!quiet) Toast.makeText(context, "Android blocked opening this.", Toast.LENGTH_LONG).show()
        false
    } catch (e: RuntimeException) {
        // e.g. FileUriExposedException if file:// links aren't allowed; the caller falls back.
        if (!quiet) Toast.makeText(context, "Couldn't open this: ${e.message}", Toast.LENGTH_LONG).show()
        false
    }
}
