package io.github.intelligent_storage.rebooxable

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.intelligent_storage.rebooxable.data.Apps
import io.github.intelligent_storage.rebooxable.ui.AppsGrid
import io.github.intelligent_storage.rebooxable.ui.rememberAllApps
import io.github.intelligent_storage.rebooxable.ui.IconTap
import io.github.intelligent_storage.rebooxable.ui.Ink
import io.github.intelligent_storage.rebooxable.ui.InkTheme
import io.github.intelligent_storage.rebooxable.ui.Paper
import io.github.intelligent_storage.rebooxable.ui.tap

/**
 * Every app as a page of icons. Swipe left or right (or use the arrows) to turn
 * pages; pages change instantly with no scrolling, which suits E Ink.
 */
class AllAppsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        io.github.intelligent_storage.rebooxable.data.CrashLog.install(this)
        setContent {
            InkTheme {
                // The BOOX home screen comes first, so it's always easy to get back to.
                val apps = rememberAllApps()
                Column(Modifier.fillMaxSize().background(Paper).systemBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTap(Icons.AutoMirrored.Outlined.ArrowBack, "Back") { finish() }
                        Text("All apps", fontFamily = FontFamily.Serif, fontSize = 30.sp, color = Ink)
                    }
                    HorizontalDivider(color = Ink, thickness = 1.dp)
                    AppsGrid(apps, Modifier.weight(1f)) { app ->
                        Apps.launch(this@AllAppsActivity, app.component)
                        finish()
                    }
                }
            }
        }
    }
}
