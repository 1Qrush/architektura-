package io.github.kotchwane.arkitekturo

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** Back to the home screen (the index), from any depth; provided by the activity. */
val LocalGoHome = compositionLocalOf<(() -> Unit)?> { null }

/** The Home button of every top bar. */
@Composable
fun HomeButton(tint: Color = LocalContentColor.current) {
    val goHome = LocalGoHome.current ?: return
    IconButton(onClick = goHome) { Icon(Icons.Outlined.Home, contentDescription = tr("Accueil"), tint = tint) }
}

/** To the settings, from any screen; provided by the activity. */
val LocalOpenSettings = compositionLocalOf<(() -> Unit)?> { null }

/** The gear of every top bar, before Home: the settings (the theme above all) without going back home. */
@Composable
fun SettingsButton(tint: Color = LocalContentColor.current) {
    val open = LocalOpenSettings.current ?: return
    IconButton(onClick = open) { Icon(Icons.Outlined.Settings, contentDescription = tr("Réglages"), tint = tint) }
}
