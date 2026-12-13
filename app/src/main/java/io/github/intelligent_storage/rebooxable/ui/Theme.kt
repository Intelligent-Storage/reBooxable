@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.intelligent_storage.rebooxable.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF111111)
val Paper = Color(0xFFFFFFFF)
val Muted = Color(0xFF555555)
val Rule = Color(0xFFBDBDBD)
val CoverGray = Color(0xFFE6E4DE)

/** Black on white, and no ripple animations: on E Ink they only cause ghosting. */
@Composable
fun InkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink, onPrimary = Paper,
            primaryContainer = Ink, onPrimaryContainer = Paper,
            secondary = Ink, onSecondary = Paper,
            secondaryContainer = CoverGray, onSecondaryContainer = Ink,
            background = Paper, onBackground = Ink,
            surface = Paper, onSurface = Ink,
            surfaceVariant = Paper, onSurfaceVariant = Ink,
            surfaceContainer = Paper, surfaceContainerLow = Paper, surfaceContainerLowest = Paper,
            surfaceContainerHigh = Paper, surfaceContainerHighest = Paper,
            outline = Ink, outlineVariant = Rule,
        ),
    ) {
        CompositionLocalProvider(LocalRippleConfiguration provides null) { content() }
    }
}

/** A tap with no visual animation. */
fun Modifier.tap(role: Role = Role.Button, onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, role = role, onClick = onClick)

fun Modifier.tapOrHold(onClick: () -> Unit, onLongClick: () -> Unit): Modifier =
    combinedClickable(interactionSource = null, indication = null, onLongClick = onLongClick, onClick = onClick)

@Composable
fun IconTap(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: Int = 28,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val m = if (onLongClick != null) modifier.tapOrHold(onClick, onLongClick) else modifier.tap(onClick = onClick)
    Box(m.padding(8.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = Ink, modifier = Modifier.size(size.dp))
    }
}

/** The rounded outline buttons in the top bar. */
@Composable
fun Pill(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .border(1.dp, Ink, RoundedCornerShape(50))
            .tap(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
        Text(label, color = Ink, fontSize = 19.sp)
    }
}
