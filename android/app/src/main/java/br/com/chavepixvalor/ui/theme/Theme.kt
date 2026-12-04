package br.com.chavepixvalor.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldDark,
    onPrimary = EmeraldDeep,
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldLightContainer,
    secondary = Color(0xFFB6CCBD),
    onSecondary = Color(0xFF223529),
    secondaryContainer = Color(0xFF384B3F),
    onSecondaryContainer = Color(0xFFD2E8D9),
    tertiary = Color(0xFFA5CEDB),
    onTertiary = Color(0xFF073542),
    surface = Color(0xFF101510),
    onSurface = Color(0xFFDBE5DB),
    surfaceVariant = Color(0xFF3D4940),
    onSurfaceVariant = Color(0xFFBDCABE),
    surfaceContainer = Color(0xFF1D251E),
    outline = Color(0xFF87968A),
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldLight,
    onPrimary = Color.White,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = EmeraldInk,
    secondary = Color(0xFF506455),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2E8D9),
    onSecondaryContainer = Color(0xFF0D2015),
    tertiary = Color(0xFF356573),
    onTertiary = Color.White,
    surface = Color(0xFFF6FBF5),
    onSurface = Color(0xFF192119),
    surfaceVariant = Color(0xFFD9E5DA),
    onSurfaceVariant = Color(0xFF3D4940),
    surfaceContainer = Color(0xFFEAF2EA),
    outline = Color(0xFF6D7B6F),
)

private val PixShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ChavePixValorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = PixShapes,
        typography = Typography,
        content = content,
    )
}
