package io.github.intelligent_storage.rebooxable

import android.content.Intent
import android.os.Bundle
import android.os.StrictMode
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import io.github.intelligent_storage.rebooxable.data.CrashLog
import io.github.intelligent_storage.rebooxable.ui.HomeScreen
import io.github.intelligent_storage.rebooxable.ui.InkTheme

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        // Lets the BOOX reader receive a book's real file path (file://), so it
        // keeps reading progress with the same book it shows in its own Library.
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        setContent { InkTheme { HomeScreen(vm) } }
    }

    override fun onResume() {
        super.onResume()
        // Coming back from a notebook or book: pick up new pages and reading progress.
        vm.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home, from here or from any other app, comes back to the top of
        // My files (not the Apps page, a folder, or a search), like reMarkable.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }
}
