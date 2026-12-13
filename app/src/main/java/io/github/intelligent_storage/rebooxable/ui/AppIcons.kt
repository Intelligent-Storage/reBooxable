package io.github.intelligent_storage.rebooxable.ui

import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import io.github.intelligent_storage.rebooxable.data.Apps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** App icons, loaded once and kept for the life of the app. */
private object IconCache {
    val icons = HashMap<String, ImageBitmap?>()
}

/** An app's own icon (BOOX's colored ones included), or [fallback] while loading or if it has none. */
@Composable
fun AppIcon(component: ComponentName?, size: Dp, fallback: ImageVector? = null) {
    val context = LocalContext.current
    val key = component?.flattenToString()
    val image: ImageBitmap? by produceState(key?.let { IconCache.icons[it] }, key) {
        if (component == null || key == null) return@produceState
        if (IconCache.icons.containsKey(key)) {
            value = IconCache.icons[key]
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) {
            try {
                Apps.icon(context, component)?.toBitmap(144, 144)?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
        IconCache.icons[key] = loaded
        value = loaded
    }
    val img = image
    when {
        img != null -> Image(img, contentDescription = null, modifier = Modifier.size(size))
        fallback != null -> Icon(fallback, contentDescription = null, tint = Ink, modifier = Modifier.size(size))
        else -> Box(Modifier.size(size))
    }
}
