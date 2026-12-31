package com.lumodsound.app.ui.theme

import com.lumodsound.app.tr
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val AccentRed = Color(0xFFFA243C)

private val DarkColors = darkColorScheme(
    primary = AccentRed,
    background = Color.Black,
    surface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFF2C2C2E),
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFF98989F)
)

private val LightColors = lightColorScheme(
    primary = AccentRed,
    background = Color.White,
    surface = Color(0xFFF7F7FA),
    surfaceVariant = Color(0xFFE9E9EE),
    onBackground = Color.Black,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF6C6C70)
)

val LumodTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

/** Modo de apariencia que elige el usuario en Configuración. */
enum class ThemeMode(private val es: String, private val en: String) {
    System("Sistema", "System"),
    Light("Claro", "Light"),
    Dark("Oscuro", "Dark");

    val label: String get() = tr(es, en)
}

/** Modo elegido, guardado en preferencias. Es estado de Compose: al cambiarlo toda la app se recompone. */
object ThemeState {
    private const val PREFS = "app_theme"
    private const val KEY = "mode"

    var mode by mutableStateOf(ThemeMode.System)
        private set

    fun init(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        mode = ThemeMode.values().firstOrNull { it.name == saved } ?: ThemeMode.System
    }

    fun set(context: Context, value: ThemeMode) {
        mode = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
    }
}

/** Si la app se está mostrando en oscuro (según el modo elegido o, en "Sistema", el del teléfono). */
@Composable
fun isAppDark(): Boolean = when (ThemeState.mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** Colores propios de la app (superficies de cristal, listas agrupadas...) que no existen en Material. */
@Immutable
class LumodSoundExtras(
    val isDark: Boolean,
    /** Fondo de las tarjetas agrupadas de Configuración. */
    val group: Color,
    val separator: Color,
    /** Capa de desenfoque de la barra inferior y el tinte de la propia barra. */
    val barBlurTint: Color,
    val barTint: Color,
    val miniTint: Color,
    val sheetTint: Color,
    val menuTint: Color,
    /** Borde fino de las superficies de cristal. */
    val hairline: Color,
    val switchOff: Color,
    val segmentSelected: Color
)

private val DarkExtras = LumodSoundExtras(
    isDark = true,
    group = Color(0xFF1C1C1E),
    separator = Color.White.copy(alpha = 0.10f),
    barBlurTint = Color(0xB8141416),
    barTint = Color(0xCC141416),
    miniTint = Color(0xBD18181B),
    sheetTint = Color(0xD9161618),
    menuTint = Color(0xB8111113),
    hairline = Color.White.copy(alpha = 0.14f),
    switchOff = Color(0xFF39393D),
    segmentSelected = Color(0xFF636366)
)

private val LightExtras = LumodSoundExtras(
    isDark = false,
    group = Color(0xFFF2F2F7),
    separator = Color.Black.copy(alpha = 0.10f),
    barBlurTint = Color(0xB8FFFFFF),
    barTint = Color(0xCCF9F9FB),
    miniTint = Color(0xBDF2F2F6),
    sheetTint = Color(0xF2FFFFFF),
    menuTint = Color(0xE6F6F6F8),
    hairline = Color.Black.copy(alpha = 0.10f),
    switchOff = Color(0xFFE5E5EA),
    segmentSelected = Color.White
)

val LocalLumodSoundExtras = staticCompositionLocalOf { DarkExtras }

@Composable
fun LumodSoundTheme(content: @Composable () -> Unit) {
    val dark = isAppDark()
    CompositionLocalProvider(LocalLumodSoundExtras provides (if (dark) DarkExtras else LightExtras)) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = LumodTypography,
            content = content
        )
    }
}
