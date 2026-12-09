package com.harsh.desicrics.ui.system

import android.app.Activity
import android.provider.Settings
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.harsh.desicrics.designsystem.theme.DesiTheme

/**
 * How many composed screens currently want light icons. Screens overlap while navigating (the next one is
 * composed before the last one leaves), so only the last one out puts the theme's default back.
 */
private var lightIconRequests = 0

@Composable
actual fun LightStatusBarIcons() {
    val view = LocalView.current
    val darkTheme = DesiTheme.colors.isDark
    if (view.isInEditMode) return
    DisposableEffect(view, darkTheme) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        lightIconRequests++
        controller.isAppearanceLightStatusBars = false
        onDispose {
            lightIconRequests--
            // Back to the theme's default (dark icons on the light theme) once no dark header is left.
            if (lightIconRequests == 0) controller.isAppearanceLightStatusBars = !darkTheme
        }
    }
}

@Composable
actual fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
