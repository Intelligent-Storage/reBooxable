package io.github.intelligent_storage.rebooxable.data

import android.content.Context

/** Settings and small bits of state the app remembers between launches. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("rebooxable", Context.MODE_PRIVATE)

    var thumbSize: Float
        get() = sp.getFloat("thumbSize", 120f)
        set(v) = sp.edit().putFloat("thumbSize", v).apply()

    var sort: SortOrder
        get() = runCatching { SortOrder.valueOf(sp.getString("sort", null) ?: "") }.getOrDefault(SortOrder.MODIFIED)
        set(v) = sp.edit().putString("sort", v.name).apply()

    var view: ViewMode
        get() = runCatching { ViewMode.valueOf(sp.getString("view", null) ?: "") }.getOrDefault(ViewMode.GRID)
        set(v) = sp.edit().putString("view", v.name).apply()

    var show: ShowMode
        get() = runCatching { ShowMode.valueOf(sp.getString("show", null) ?: "") }.getOrDefault(ShowMode.RECENT)
        set(v) = sp.edit().putString("show", v.name).apply()

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("favorites", v).apply()

    /**
     * Open notebooks straight into BOOX Notes' writing screen. Switched off
     * automatically if this firmware turns out to make a new notebook instead.
     */
    var directNotes: Boolean
        get() = sp.getBoolean("directNotes", true)
        set(v) = sp.edit().putBoolean("directNotes", v).apply()

    /** Set just before opening a notebook directly, so the next refresh can check it worked. */
    class PendingCheck(val title: String, val existing: Boolean, val at: Long, val knownIds: Set<String>)

    var pendingCheck: PendingCheck?
        get() {
            val title = sp.getString("pending.title", null) ?: return null
            return PendingCheck(
                title,
                sp.getBoolean("pending.existing", true),
                sp.getLong("pending.at", 0L),
                sp.getStringSet("pending.known", emptySet())?.toSet() ?: emptySet(),
            )
        }
        set(v) {
            val e = sp.edit()
            if (v == null) {
                e.remove("pending.title").remove("pending.existing").remove("pending.at").remove("pending.known")
            } else {
                e.putString("pending.title", v.title).putBoolean("pending.existing", v.existing)
                    .putLong("pending.at", v.at).putStringSet("pending.known", v.knownIds)
            }
            e.apply()
        }

    /** How the last book was handed to the reader, for diagnostics. */
    var lastOpenMethod: String
        get() = sp.getString("lastOpenMethod", "(no book opened yet)") ?: ""
        set(v) = sp.edit().putString("lastOpenMethod", v).apply()

    /** Apps pinned to the top of the Apps page, as flattened component names, in order. */
    var pinnedApps: List<String>
        get() = (sp.getString("pinnedApps", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("pinnedApps", v.joinToString("\n")).apply()

    /** Library bookshelves reBooxable created, so diagnostics can compare them with the Library's own. */
    var createdShelves: Set<String>
        get() = sp.getStringSet("createdShelves", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("createdShelves", v).apply()

    /** When this app last opened an item, keyed by Entry.key. */
    fun openedAt(key: String): Long = sp.getLong("opened:$key", 0L)

    fun markOpened(key: String) = sp.edit().putLong("opened:$key", System.currentTimeMillis()).apply()
}
