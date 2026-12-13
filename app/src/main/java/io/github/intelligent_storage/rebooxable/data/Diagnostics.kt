package io.github.intelligent_storage.rebooxable.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes a plain-text report to Download/reBooxable-diagnostics.txt describing what
 * the app can see: folder names, database field names, and BOOX app screens.
 * It lists field names and value types, not your note titles or book text.
 */
object Diagnostics {
    fun write(context: Context, library: LibraryData): File {
        val sb = StringBuilder()
        fun line(s: String = "") = sb.append(s).append('\n')
        line("reBooxable ${Apps.versionName(context)} diagnostics, ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}")
        line("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), build ${Build.DISPLAY}")
        line("All files access: ${Environment.isExternalStorageManager()}")
        line()
        line("Loaded: ${library.folders.size} folders, ${library.notebooks.size} notebooks, ${library.books.size} books")
        library.problems.forEach { line("Problem: $it") }
        line()
        line(".ksync: ${BooxStore.ksync.list()?.sorted()?.joinToString() ?: "(can't list)"}")
        line(".ksync/couch: ${File(BooxStore.ksync, "couch").list()?.sorted()?.joinToString() ?: "(can't list)"}")
        line("Accounts: ${BooxStore.accounts().joinToString()}")
        line()

        for (account in BooxStore.accounts()) {
            for (suffix in listOf(BooxStore.NOTES_SUFFIX, BooxStore.LIBRARY_SUFFIX)) {
                val name = account + suffix
                line("== $name")
                val docs = try { BooxStore.readDatabase(context, name) } catch (e: Exception) { line("  error: $e"); null } ?: continue
                line("  ${docs.size} documents")
                val fieldCounts = HashMap<String, Int>()
                docs.forEach { d -> d.body.keys.forEach { fieldCounts[it] = (fieldCounts[it] ?: 0) + 1 } }
                line("  fields: " + fieldCounts.entries.sortedByDescending { it.value }.joinToString { "${it.key}(${it.value})" })
                val samples = if (suffix == BooxStore.NOTES_SUFFIX) docs.filter { it.has("pageNameList") }.take(2) + docs.filter { it.long("type") == 0L }.take(1)
                else docs.filter { it.has("nativeAbsolutePath") }.take(3) +
                    // One example of each other kind of record (bookshelves live here too).
                    docs.filter { !it.has("nativeAbsolutePath") }.distinctBy { it.body.keys.sorted() }.take(6)
                for (d in samples) {
                    line("  sample:")
                    for ((k, v) in d.body.toSortedMap()) line("    $k = ${describe(k, v)}")
                }
            }
        }
        line()
        line("== BOOX Library provider (${BooxLibrary.AUTHORITY}): available=${BooxLibrary.isAvailable(context)}")
        for (t in BooxLibrary.TABLES) {
            val rows = BooxLibrary.table(context, t)
            if (rows == null) { line("  $t: (can't read)"); continue }
            line("  $t: ${rows.size} rows; columns: ${rows.firstOrNull()?.keys?.sorted()?.joinToString() ?: "-"}")
            for (r in rows.take(2)) line("    sample: " + r.toSortedMap().entries.joinToString { "${it.key}=${describe(it.key, it.value)}" })
        }
        // Every bookshelf and every book-on-shelf link, so the ones reBooxable made can be
        // compared with ones the Library made itself. Ids are shortened; names are lengths.
        val created = Prefs(context).createdShelves
        fun short(v: Any?) = (v as? String)?.take(6) ?: v?.toString() ?: "null"
        BooxLibrary.table(context, "Library")?.let { rows ->
            line("  All bookshelves (id, parent, then every other column):")
            for (r in rows) {
                val idStr = r["idString"] as? String
                val rest = r.toSortedMap().filterKeys { it != "idString" && it != "parentUniqueId" && it != "name" }
                    .entries.joinToString { "${it.key}=${describe(it.key, it.value)}" }
                line("    ${short(idStr)} in ${short(r["parentUniqueId"])}, name=${describe("name", r["name"])}" +
                    (if (idStr != null && idStr in created) " [made by reBooxable]" else "") + "; $rest")
            }
        }
        val metadataRows = BooxLibrary.table(context, "Metadata") ?: emptyList()
        BooxLibrary.table(context, "MetadataCollection")?.let { rows ->
            line("  All book-on-shelf links:")
            for (r in rows) {
                val doc = r["documentUniqueId"] as? String
                val book = metadataRows.firstOrNull { m -> m["idString"] == doc || m["nativeAbsolutePath"] == doc }
                val match = when {
                    book == null -> "no Metadata row"
                    book["idString"] == doc -> "matches Metadata.idString"
                    else -> "matches Metadata.nativeAbsolutePath only"
                }
                val rest = r.toSortedMap().filterKeys { it != "documentUniqueId" && it != "libraryUniqueId" }
                    .entries.joinToString { "${it.key}=${describe(it.key, it.value)}" }
                line("    shelf ${short(r["libraryUniqueId"])}" +
                    (if ((r["libraryUniqueId"] as? String) in created) " [reBooxable shelf]" else "") +
                    ", book .${doc?.substringAfterLast('.', "") ?: "?"} ($match); $rest")
            }
        }
        metadataRows.firstOrNull()?.let { line("  Metadata columns: ${it.keys.sorted().joinToString()}") }
        val libProblems = ArrayList<String>()
        val lib = BooxLibrary.read(context, libProblems)
        line("  read: ${lib.shelves.size} shelves, ${lib.shelvesByPath.size} books on shelves, ${lib.meta.size} books with progress")
        libProblems.forEach { line("  problem: $it") }
        line()
        line("== BOOX apps")
        val pm = context.packageManager
        val launchables = Apps.launchables(context)
        launchables.filter { it.component.packageName.startsWith("com.onyx") }
            .forEach { line("  launcher: ${it.label} -> ${it.component.flattenToShortString()}") }
        Apps.otherHomeScreens(context).forEach { line("  home: ${it.label} -> ${it.component.flattenToShortString()}") }
        Apps.booxEntryScreens(context).sortedBy { it.component.flattenToShortString() }
            .forEach { line("  entry screen: ${it.label} -> ${it.component.flattenToShortString()}") }
        for (app in Apps.BooxApp.entries) line("  ${app.label} resolves to: ${Apps.find(context, app)?.flattenToShortString()}")
        val words = listOf("note", "library", "shop", "store", "storage")
        val drawables = Apps.launcherDrawableNames(context)
        line("  launcher drawables: ${drawables.size}; matching: " +
            drawables.map { it.first }.filter { n -> words.any { n.lowercase().contains(it) } }.take(120).joinToString())
        for (app in Apps.BooxApp.entries) line("  ${app.label} menu icon found: ${Apps.menuIcon(context, app, Apps.find(context, app)) != null}")
        line("  Notes writing screen: ${Apps.scribbleComponent(context)?.flattenToShortString() ?: "(not found or not exported)"}")
        line("  Open notebooks directly: ${Prefs(context).directNotes}")
        line("  Last book opened via: ${Prefs(context).lastOpenMethod}")
        val booxPackages = pm.getInstalledPackages(0).map { it.packageName }
            .filter { it == "com.onyx" || it.startsWith("com.onyx.") }.sorted()
        for (pkg in booxPackages) {
            try {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                line("  $pkg ${info.versionName}: exported screens:")
                info.activities?.filter { it.exported }?.forEach { line("    ${it.name}") }
            } catch (e: PackageManager.NameNotFoundException) {
                line("  $pkg not installed")
            }
        }

        // Version numbers of the BOOX apps reBooxable works with, in case an update changes them.
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        line()
        for (pkg in listOf(Apps.NOTES_PACKAGE, "com.onyx", "com.onyx.kreader")) {
            val version = runCatching { pm.getPackageInfo(pkg, 0).versionName }.getOrNull()
            line("$pkg version: ${version ?: "not installed"}")
        }

        CrashLog.last(context)?.let { line(""); line("Last crash:"); line(it.take(6000)) }

        val out = File(downloads, "reBooxable-diagnostics.txt")
        out.writeText(sb.toString())
        return out
    }

    /** Field values without personal text: numbers and booleans as-is, text as its length. */
    private fun describe(key: String, v: Any?): String = when (v) {
        null -> "null"
        is Number, is Boolean -> v.toString()
        is String -> when {
            // File paths name your books, so only the file type is kept.
            v.startsWith("/") || v.startsWith("file:") || key.contains("Path", ignoreCase = true) ->
                "\"…${v.substringAfterLast('.', "")}\" (path)"
            key == "name" || key == "title" -> "text(${v.length})"
            key == "progress" || key.endsWith("Id") || key == "uniqueId" || v.length <= 4 -> "\"$v\""
            else -> "text(${v.length})"
        }
        is ByteArray -> "binary(${v.size})"
        is List<*> -> "list(${v.size})" + (v.firstOrNull()?.let { " first=" + describe(key, it) } ?: "")
        is Map<*, *> -> "{" + v.entries.joinToString { "${it.key}=${describe(it.key.toString(), it.value)}" } + "}"
        else -> v.javaClass.simpleName
    }
}
