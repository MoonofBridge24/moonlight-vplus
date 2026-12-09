package com.limelight.preferences

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.colorResource
import androidx.compose.foundation.isSystemInDarkTheme
import com.limelight.R
import com.limelight.utils.appAccentColor
import com.limelight.utils.appAccentSoftColor

/**
 * Shared design tokens for the Crown Store Compose surfaces.
 *
 * Crown uses the same shell and dialog roles as the rest of the app so the
 * store remains legible when it is opened from a streamed Crown session.
 */
@Composable
internal fun CrownTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val primary = appAccentColor()
    // 深强调色底上压白字，亮底压深墨，和 View 侧 UiHelper.onAccent 同一套判定。
    val onPrimary = if (androidx.core.graphics.ColorUtils.calculateLuminance(primary.toArgb()) > 0.45f) {
        colorResource(R.color.ui_shell_text_primary)
    } else {
        Color.White
    }
    val background = colorResource(R.color.settings_page_background)
    val surface = colorResource(R.color.ui_shell_surface_elevated)
    val surfaceVariant = colorResource(R.color.crown_surface_raised)
    val outline = colorResource(R.color.ui_shell_outline)
    val onSurface = colorResource(R.color.ui_shell_text_primary)
    val onSurfaceVariant = colorResource(R.color.ui_shell_text_secondary)

    val colors = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = appAccentSoftColor(),
            onPrimaryContainer = onSurface,
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = outline,
            outlineVariant = colorResource(R.color.ui_shell_outline_strong)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = appAccentSoftColor(),
            onPrimaryContainer = onSurface,
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = outline,
            outlineVariant = colorResource(R.color.ui_shell_outline_strong)
        )
    }

    MaterialTheme(colorScheme = colors, content = content)
}
