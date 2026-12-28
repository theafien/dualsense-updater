package dev.dualsense.update.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Cores das telas desenhadas na pasta `telas`. */
object AppColors {
    val Background = Color(0xFF0F1318)
    val Surface = Color(0xFF1B2129)
    val Divider = Color(0xFF34404D)
    val Border = Color(0xFF5D6B7A)
    val Accent = Color(0xFF8CC2FF)
    val OnAccent = Color(0xFF08203A)
    val Text = Color(0xFFF3F6F9)
    val TextSecondary = Color(0xFFAEBAC6)
    val Success = Color(0xFF8FE0C4)
    val Warning = Color(0xFFFFC876)
}

private val Colors = darkColorScheme(
    primary = AppColors.Accent,
    onPrimary = AppColors.OnAccent,
    background = AppColors.Background,
    onBackground = AppColors.Text,
    surface = AppColors.Background,
    onSurface = AppColors.Text,
    surfaceVariant = AppColors.Surface,
    onSurfaceVariant = AppColors.TextSecondary,
    outline = AppColors.Border,
    outlineVariant = AppColors.Divider,
)

@Composable
fun DualSenseTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Colors, content = content)
