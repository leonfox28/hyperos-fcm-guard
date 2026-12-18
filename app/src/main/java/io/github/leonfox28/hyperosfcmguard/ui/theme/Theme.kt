package io.github.leonfox28.hyperosfcmguard.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF0B57D0),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD3E3FD),
        onPrimaryContainer = Color(0xFF041E49),
        secondary = Color(0xFF006A60),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFF9DF2E5),
        onSecondaryContainer = Color(0xFF00201C),
        tertiary = Color(0xFF7D5700),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDEA6),
        onTertiaryContainer = Color(0xFF271900),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF8F9FC),
        onBackground = Color(0xFF1A1C1E),
        surface = Color(0xFFF8F9FC),
        onSurface = Color(0xFF1A1C1E),
        surfaceVariant = Color(0xFFE1E6F0),
        onSurfaceVariant = Color(0xFF44474E),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFA8C7FA),
        onPrimary = Color(0xFF062E6F),
        primaryContainer = Color(0xFF0842A0),
        onPrimaryContainer = Color(0xFFD3E3FD),
        secondary = Color(0xFF81D5C9),
        onSecondary = Color(0xFF003731),
        secondaryContainer = Color(0xFF005048),
        onSecondaryContainer = Color(0xFF9DF2E5),
        tertiary = Color(0xFFF4BF4F),
        onTertiary = Color(0xFF422C00),
        tertiaryContainer = Color(0xFF5F4100),
        onTertiaryContainer = Color(0xFFFFDEA6),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF111318),
        onBackground = Color(0xFFE2E2E9),
        surface = Color(0xFF111318),
        onSurface = Color(0xFFE2E2E9),
        surfaceVariant = Color(0xFF282B33),
        onSurfaceVariant = Color(0xFFC4C6D0),
    )

object StatusPalette {
    val HealthyLight = Color(0xFF146C2E)
    val HealthyContainerLight = Color(0xFFD7F5DD)
    val HealthyDark = Color(0xFF80DA9A)
    val HealthyContainerDark = Color(0xFF0F5223)

    val WarningLight = Color(0xFF8A5000)
    val WarningContainerLight = Color(0xFFFFE5B8)
    val WarningDark = Color(0xFFFFC971)
    val WarningContainerDark = Color(0xFF663B00)
}

@Composable
fun HyperOsFcmGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColors
            else -> LightColors
        }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
