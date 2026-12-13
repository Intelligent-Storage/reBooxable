package io.github.intelligent_storage.rebooxable.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.intelligent_storage.rebooxable.data.Apps
import io.github.intelligent_storage.rebooxable.data.Prefs

/**
 * Every app to show on an apps page (other home screens first), kept up to date:
 * read again whenever the screen comes back and whenever an app is installed or
 * uninstalled.
 */
@Composable
fun rememberAllApps(): List<Apps.AppEntry> {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { version++ }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return remember(version) { Apps.otherHomeScreens(context) + Apps.launchables(context) }
}

private val CELL_WIDTH = 130.dp
private val CELL_HEIGHT = 150.dp

/**
 * App icons in pages, with pinned apps in a row at the top. Hold an app to pin or
 * unpin it. Swipe sideways (or use the arrows) to turn pages; pages change
 * instantly, which suits E Ink. Swiping right on the first page calls
 * [onSwipePastStart] (the Apps page uses it to go back home).
 */
@Composable
fun AppsGrid(
    apps: List<Apps.AppEntry>,
    modifier: Modifier,
    onSwipePastStart: (() -> Unit)? = null,
    onOpen: (Apps.AppEntry) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var pinned by remember { mutableStateOf(prefs.pinnedApps) }
    var page by remember { mutableIntStateOf(0) }

    fun togglePin(app: Apps.AppEntry) {
        val key = app.component.flattenToString()
        pinned = if (key in pinned) pinned - key else pinned + key
        prefs.pinnedApps = pinned
    }

    val pinnedApps = pinned.mapNotNull { key -> apps.firstOrNull { it.component.flattenToString() == key } }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / CELL_WIDTH).toInt().coerceAtLeast(3)
        val pinnedHeight = if (pinnedApps.isEmpty()) 0.dp else CELL_HEIGHT + 48.dp
        val rows = ((maxHeight - 64.dp - 32.dp - pinnedHeight) / CELL_HEIGHT).toInt().coerceAtLeast(1)
        val perPage = columns * rows
        val pageCount = maxOf(1, (apps.size + perPage - 1) / perPage)
        val current = page.coerceIn(0, pageCount - 1)
        val onPage = apps.drop(current * perPage).take(perPage)

        Column(Modifier.fillMaxSize()) {
            if (pinnedApps.isNotEmpty()) {
                Text("Pinned", color = Muted, fontSize = 17.sp, modifier = Modifier.padding(start = 20.dp, top = 12.dp))
                Row(Modifier.fillMaxWidth().height(CELL_HEIGHT).padding(horizontal = 12.dp)) {
                    for (c in 0 until columns) {
                        val app = pinnedApps.getOrNull(c)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            if (app != null) AppCell(app, pinned = true, onPin = { togglePin(app) }) { onOpen(app) }
                        }
                    }
                }
                HorizontalDivider(color = Rule, thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
                    .pointerInput(pageCount, onSwipePastStart != null) {
                        var dragged = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragged = 0f },
                            onDragEnd = {
                                if (dragged < -100f) page = (page.coerceIn(0, pageCount - 1) + 1).coerceAtMost(pageCount - 1)
                                if (dragged > 100f) {
                                    val at = page.coerceIn(0, pageCount - 1)
                                    if (at == 0) onSwipePastStart?.invoke() else page = at - 1
                                }
                            },
                        ) { _, amount -> dragged += amount }
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth().height(CELL_HEIGHT - 8.dp)) {
                        for (c in 0 until columns) {
                            val app = onPage.getOrNull(r * columns + c)
                            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                                if (app != null) {
                                    val key = app.component.flattenToString()
                                    AppCell(app, pinned = key in pinned, onPin = { togglePin(app) }) { onOpen(app) }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = Ink, thickness = 1.dp)
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconTap(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous page", size = 30) { page = (current - 1).coerceAtLeast(0) }
                Text("Page ${current + 1} of $pageCount", color = Ink, fontSize = 18.sp)
                IconTap(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next page", size = 30) { page = (current + 1).coerceAtMost(pageCount - 1) }
            }
        }
    }
}

@Composable
private fun AppCell(app: Apps.AppEntry, pinned: Boolean, onPin: () -> Unit, onClick: () -> Unit) {
    val context = LocalContext.current
    val isHome = app.label.endsWith(" home screen")
    val pkg = app.component.packageName
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.tapOrHold(onClick = onClick, onLongClick = { menu = true }).padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(app.component, 66.dp, fallback = if (isHome) Icons.Outlined.Home else null)
            Spacer(Modifier.height(8.dp))
            Text(
                app.label,
                color = Ink,
                fontSize = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        InkMenu(menu, onDismiss = { menu = false }) {
            MenuRow(if (pinned) "Unpin" else "Pin to top", Icons.Outlined.PushPin) {
                menu = false
                onPin()
            }
            MenuRow("App info", Icons.Outlined.Info) {
                menu = false
                Apps.appInfo(context, pkg)
            }
            // Only for apps you installed; Android asks to confirm.
            if (remember(pkg, menu) { Apps.canUninstall(context, pkg) }) {
                MenuRow("Uninstall", Icons.Outlined.Delete) {
                    menu = false
                    Apps.uninstall(context, pkg)
                }
            }
        }
    }
}
