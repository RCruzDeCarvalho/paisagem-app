package pt.ricardo.paisagem

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Verde-azulado de fim de tarde e um laranja de pôr-do-sol
private val Light = lightColorScheme(
    primary = Color(0xFF2E5E5A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6E1),
    onPrimaryContainer = Color(0xFF0B2B28),
    secondary = Color(0xFFB4552C),
    secondaryContainer = Color(0xFFFFDBCB),
    onSecondaryContainer = Color(0xFF3A1200),
    background = Color(0xFFF7F4EF),
    onBackground = Color(0xFF1C1E1D),
    surface = Color(0xFFF7F4EF),
    onSurface = Color(0xFF1C1E1D),
    surfaceVariant = Color(0xFFE6E1D9),
    onSurfaceVariant = Color(0xFF4A4F4C),
    surfaceContainer = Color(0xFFEFEBE4),
    outline = Color(0xFF7D827F),
    outlineVariant = Color(0xFFCAC5BD),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8CCFC6),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF1F4A46),
    onPrimaryContainer = Color(0xFFCFE6E1),
    secondary = Color(0xFFF0A27E),
    secondaryContainer = Color(0xFF6E2E10),
    onSecondaryContainer = Color(0xFFFFDBCB),
    background = Color(0xFF121514),
    onBackground = Color(0xFFE2E5E3),
    surface = Color(0xFF121514),
    onSurface = Color(0xFFE2E5E3),
    surfaceVariant = Color(0xFF2A2F2D),
    onSurfaceVariant = Color(0xFFC0C6C3),
    surfaceContainer = Color(0xFF1B1F1E),
    outline = Color(0xFF8A908D),
    outlineVariant = Color(0xFF3F4542),
)

private val Type = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    )
}

@Composable
fun PaisagemTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}

/** Respeita "remover animações" das definições de acessibilidade. */
@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
