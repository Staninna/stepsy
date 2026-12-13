package com.nvllz.stepsy.fork.theme

import android.app.Activity
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.nvllz.stepsy.ui.theme.StepsyTheme

/** True when the fork theme is dark. Read it instead of isSystemInDarkTheme(): the app has its own theme setting. */
val LocalForkDark = staticCompositionLocalOf { false }

/**
 * Material 3 Expressive theme for every fork screen.
 *
 * Same parameters as upstream's [StepsyTheme], so an upstream `StepsyTheme(...) {` line becomes a
 * one-line hook. Upstream's theme still runs underneath, because upstream components that the
 * fork keeps (toasts, a few dialogs) read its colors.
 *
 * Colors come from the wallpaper on Android 12+, with a green fallback below that.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ForkTheme(
    uiModeOverride: Int? = null,
    drawBackground: Boolean = true,
    content: @Composable () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val mode = uiModeOverride ?: (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
    val dark = mode == Configuration.UI_MODE_NIGHT_YES
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> FallbackDark
        else -> FallbackLight
    }
    StepsyTheme(uiModeOverride = uiModeOverride, drawBackground = false) {
        CompositionLocalProvider(LocalForkDark provides dark) {
            MaterialExpressiveTheme(
                colorScheme = scheme,
                motionScheme = MotionScheme.expressive(),
                shapes = ForkShapes,
                typography = forkTypography(),
            ) {
                if (drawBackground) {
                    val view = LocalView.current
                    DisposableEffect(dark) {
                        (view.context as? Activity)?.window?.let { window ->
                            val controller = WindowInsetsControllerCompat(window, view)
                            controller.isAppearanceLightStatusBars = !dark
                            controller.isAppearanceLightNavigationBars = !dark
                        }
                        onDispose { }
                    }
                    Surface(color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface, content = content)
                } else {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
                }
            }
        }
    }
}

val ForkShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** Baseline type scale with tighter, heavier display sizes for the big step numbers. */
private fun forkTypography(): Typography {
    val t = Typography()
    return t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.Medium, fontSize = 72.sp, lineHeight = 76.sp, letterSpacing = (-1.5).sp),
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = (-1).sp),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Medium),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Medium),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Medium),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Medium),
    )
}

/** The scheme used below Android 12 and in screenshot tests. Exposed for widgets that pick the same colors. */
val FallbackLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF2F6A3F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB2F1BB),
    onPrimaryContainer = Color(0xFF14512A),
    secondary = Color(0xFF506352),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3E8D3),
    onSecondaryContainer = Color(0xFF394B3B),
    tertiary = Color(0xFF3A656F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBEEAF6),
    onTertiaryContainer = Color(0xFF214D56),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF6FBF3),
    onBackground = Color(0xFF181D18),
    surface = Color(0xFFF6FBF3),
    onSurface = Color(0xFF181D18),
    surfaceVariant = Color(0xFFDDE5DA),
    onSurfaceVariant = Color(0xFF414941),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5ED),
    surfaceContainer = Color(0xFFEAEFE7),
    surfaceContainerHigh = Color(0xFFE5EAE2),
    surfaceContainerHighest = Color(0xFFDFE4DC),
    outline = Color(0xFF717970),
    outlineVariant = Color(0xFFC1C9BE),
    inverseSurface = Color(0xFF2D322C),
    inverseOnSurface = Color(0xFFEDF2EA),
    inversePrimary = Color(0xFF97D5A0),
)

val FallbackDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF97D5A0),
    onPrimary = Color(0xFF003916),
    primaryContainer = Color(0xFF14512A),
    onPrimaryContainer = Color(0xFFB2F1BB),
    secondary = Color(0xFFB7CCB8),
    onSecondary = Color(0xFF223526),
    secondaryContainer = Color(0xFF394B3B),
    onSecondaryContainer = Color(0xFFD3E8D3),
    tertiary = Color(0xFFA2CED9),
    onTertiary = Color(0xFF02363F),
    tertiaryContainer = Color(0xFF214D56),
    onTertiaryContainer = Color(0xFFBEEAF6),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101510),
    onBackground = Color(0xFFDFE4DC),
    surface = Color(0xFF101510),
    onSurface = Color(0xFFDFE4DC),
    surfaceVariant = Color(0xFF414941),
    onSurfaceVariant = Color(0xFFC1C9BE),
    surfaceContainerLowest = Color(0xFF0B0F0B),
    surfaceContainerLow = Color(0xFF181D18),
    surfaceContainer = Color(0xFF1C211C),
    surfaceContainerHigh = Color(0xFF262B26),
    surfaceContainerHighest = Color(0xFF313631),
    outline = Color(0xFF8B9389),
    outlineVariant = Color(0xFF414941),
    inverseSurface = Color(0xFFDFE4DC),
    inverseOnSurface = Color(0xFF2D322C),
    inversePrimary = Color(0xFF2F6A3F),
)
