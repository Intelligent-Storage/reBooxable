package io.github.intelligent_storage.rebooxable.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Asks BOOX Notes itself to rename or delete a notebook, so its database, change
 * history and cloud sync all stay consistent. reBooxable never edits that data.
 *
 * BOOX Notes runs an exported service (com.onyx.android.note.note.NoteService)
 * that its own screens send commands to. Read from BOOX Notes 4.3.1:
 *  - interface com.onyx.android.sdk.note.INoteContentService,
 *    call 1 = sendMessageAction(Bundle)
 *  - the Bundle holds SERVICE_ACTION (a command name) and note_service_bean (JSON)
 *  - DELETE_NOTE moves notebooks to the Notes recycle bin (RESTORE is separate);
 *    RENAME_NOTE renames one.
 */
object BooxNotesService {
    private val SERVICE = ComponentName("com.onyx.android.note", "com.onyx.android.note.note.NoteService")
    private const val DESCRIPTOR = "com.onyx.android.sdk.note.INoteContentService"
    private const val SEND_MESSAGE_ACTION = IBinder.FIRST_CALL_TRANSACTION // 1

    /** Moves the notebook to BOOX Notes' recycle bin. */
    suspend fun delete(context: Context, notebook: Notebook) {
        val model = JSONObject()
            .put("uniqueId", notebook.id)
            .put("title", notebook.title)
            .put("type", 1)
            .put("status", 1)
            .put("parentUniqueId", notebook.folderId ?: "")
        val bean = JSONObject().put("noteModelList", JSONArray().put(model))
        send(context, "DELETE_NOTE", bean)
    }

    /** Renames the notebook. */
    suspend fun rename(context: Context, notebook: Notebook, title: String) {
        val noteBean = JSONObject()
            .put("documentId", notebook.id)
            .put("title", title)
            .put("parentUniqueId", notebook.folderId ?: "")
        send(context, "RENAME_NOTE", JSONObject().put("noteBean", noteBean))
    }

    /**
     * Creates a folder, the way BOOX Notes' own "New folder" does (LibraryCreateAction):
     * CREATE_NOTE with the folder's name and parent, and no notebooks to move into it.
     */
    suspend fun createFolder(context: Context, name: String, parentId: String?) {
        val noteBean = JSONObject()
            .put("title", name)
            .put("parentUniqueId", parentId ?: JSONObject.NULL)
            .put("associationType", 0)
        send(context, "CREATE_NOTE", JSONObject().put("noteModelList", JSONArray()).put("noteBean", noteBean))
    }

    /** Moves a notebook into a folder ([folderId]), or to the top level when null. */
    suspend fun move(context: Context, notebook: Notebook, folderId: String?) =
        moveAll(context, listOf(notebook), folderId)

    /** Moves several notebooks into one folder in a single command. */
    suspend fun moveAll(context: Context, notebooks: List<Notebook>, folderId: String?) {
        if (notebooks.isEmpty()) return
        val models = JSONArray()
        for (nb in notebooks) {
            models.put(
                JSONObject()
                    .put("uniqueId", nb.id)
                    .put("title", nb.title)
                    .put("type", 1)
                    .put("status", 1)
            )
        }
        val bean = JSONObject()
            .put("noteModelList", models)
            .put("newParentUniqueId", folderId ?: JSONObject.NULL)
        send(context, "MOVE_NOTE", bean)
    }

    /**
     * Deletes a folder the way BOOX Notes' own Delete does (LibraryRemoveRequest): the
     * folder and everything still inside it, including folders within it, go to the
     * recycle bin.
     */
    suspend fun deleteFolder(context: Context, folderId: String, name: String, parentId: String?) {
        val model = JSONObject()
            .put("uniqueId", folderId)
            .put("title", name)
            .put("type", 0)
            .put("status", 1)
            .put("parentUniqueId", parentId ?: "")
        send(context, "DELETE_NOTE", JSONObject().put("noteModelList", JSONArray().put(model)))
    }

    /** Renames a folder. BOOX Notes renames folders and notebooks with the same command. */
    suspend fun renameFolder(context: Context, folderId: String, title: String, parentId: String?) {
        val noteBean = JSONObject()
            .put("documentId", folderId)
            .put("title", title)
            .put("parentUniqueId", parentId ?: "")
        send(context, "RENAME_NOTE", JSONObject().put("noteBean", noteBean))
    }

    /** Moves a folder (with everything in it) into another folder, or to the top level. */
    suspend fun moveFolder(context: Context, folderId: String, name: String, newParentId: String?) {
        val model = JSONObject()
            .put("uniqueId", folderId)
            .put("title", name)
            .put("type", 0)
            .put("status", 1)
        val bean = JSONObject()
            .put("noteModelList", JSONArray().put(model))
            .put("newParentUniqueId", newParentId ?: JSONObject.NULL)
        send(context, "MOVE_NOTE", bean)
    }

    /** Moves several notebooks to BOOX Notes' recycle bin in one command. */
    suspend fun deleteAll(context: Context, notebooks: List<Notebook>) {
        if (notebooks.isEmpty()) return
        send(context, "DELETE_NOTE", JSONObject().put("noteModelList", models(notebooks.map { it.id to it.title })))
    }

    /** Brings notebooks back from the recycle bin (BOOX Notes' RESTORE_REMOVE_NOTE). */
    suspend fun restore(context: Context, items: List<Pair<String, String>>) {
        if (items.isEmpty()) return
        send(context, "RESTORE_REMOVE_NOTE", JSONObject().put("noteModelList", models(items, status = 0)))
    }

    /** Deletes notebooks from the recycle bin for good (BOOX Notes' DELETE_REMOVE_NOTE). */
    suspend fun purge(context: Context, items: List<Pair<String, String>>) {
        if (items.isEmpty()) return
        send(context, "DELETE_REMOVE_NOTE", JSONObject().put("noteModelList", models(items, status = 0)))
    }

    /** Notebook models (id, title) as BOOX Notes' commands expect them. */
    private fun models(items: List<Pair<String, String>>, status: Int = 1): JSONArray {
        val list = JSONArray()
        for ((id, title) in items) {
            list.put(JSONObject().put("uniqueId", id).put("title", title).put("type", 1).put("status", status))
        }
        return list
    }

    private suspend fun send(context: Context, action: String, bean: JSONObject) {
        val bundle = Bundle().apply {
            putString("SERVICE_ACTION", action)
            putString("note_service_bean", bean.toString())
            putBoolean("USE_FILE_PASS_ARGS", false)
        }
        val app = context.applicationContext
        var connection: ServiceConnection? = null
        try {
            val binder = withTimeout(8_000) {
                suspendCancellableCoroutine<IBinder> { cont ->
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, service: IBinder) {
                            if (cont.isActive) cont.resume(service)
                        }
                        override fun onServiceDisconnected(name: ComponentName?) {}
                    }
                    connection = conn
                    val ok = app.bindService(Intent().setComponent(SERVICE), conn, Context.BIND_AUTO_CREATE)
                    if (!ok && cont.isActive) cont.cancel(IllegalStateException("BOOX Notes' service isn't available."))
                }
            }
            withContext(Dispatchers.IO) {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeInt(1) // the Bundle follows
                    bundle.writeToParcel(data, 0)
                    binder.transact(SEND_MESSAGE_ACTION, data, reply, 0)
                    reply.readException()
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
            // Notes handles the command in the background; stay connected while it does,
            // or Android may stop the service before it finishes.
            delay(5_000)
        } finally {
            connection?.let { runCatching { app.unbindService(it) } }
        }
    }
}
