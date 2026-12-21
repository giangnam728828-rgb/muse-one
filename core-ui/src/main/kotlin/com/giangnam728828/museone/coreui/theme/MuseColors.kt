package com.giangnam728828.museone.coreui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * MUSE ONE 首版色彩 Token：Crystal Frost Glass + Emerald Green。
 * 页面不得散落硬编码颜色，应通过 MaterialTheme.colorScheme 引用。
 */
object MuseColors {
    val Emerald = Color(0xFF0E8F6A)
    val EmeraldDark = Color(0xFF0A6B50)
    val EmeraldLight = Color(0xFF6FDDB6)
    val EmeraldContainerLight = Color(0xFFB9F3DE)
    val EmeraldContainerDark = Color(0xFF00513A)

    val FrostLight = Color(0xFFF3F8F6)
    val FrostSurfaceLight = Color(0xFFF8FCFA)
    val FrostDark = Color(0xFF07110F)
    val FrostSurfaceDark = Color(0xFF0C1714)

    val InkLight = Color(0xFF171D1A)
    val InkDark = Color(0xFFDCE5E0)
    val MistOutline = Color(0xFF707973)
    val MistOutlineDark = Color(0xFF88938E)
}

val MuseLightColorScheme = lightColorScheme(
    primary = MuseColors.Emerald,
    onPrimary = Color.White,
    primaryContainer = MuseColors.EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF4B635A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFE9DE),
    onSecondaryContainer = Color(0xFF092017),
    tertiary = Color(0xFF3E6374),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC3E8FC),
    onTertiaryContainer = Color(0xFF001F2A),
    background = MuseColors.FrostLight,
    onBackground = MuseColors.InkLight,
    surface = MuseColors.FrostSurfaceLight,
    onSurface = MuseColors.InkLight,
    surfaceVariant = Color(0xFFDCE5E0),
    onSurfaceVariant = Color(0xFF404943),
    outline = MuseColors.MistOutline,
    outlineVariant = Color(0xFFBFC9C3),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

val MuseDarkColorScheme = darkColorScheme(
    primary = MuseColors.EmeraldLight,
    onPrimary = Color(0xFF003826),
    primaryContainer = MuseColors.EmeraldContainerDark,
    onPrimaryContainer = Color(0xFF8AF8CF),
    secondary = Color(0xFFB2CCC1),
    onSecondary = Color(0xFF1D352C),
    secondaryContainer = Color(0xFF334C42),
    onSecondaryContainer = Color(0xFFCEE8DC),
    tertiary = Color(0xFFA6CCE0),
    onTertiary = Color(0xFF073543),
    tertiaryContainer = Color(0xFF254B5B),
    onTertiaryContainer = Color(0xFFC3E8FC),
    background = MuseColors.FrostDark,
    onBackground = MuseColors.InkDark,
    surface = MuseColors.FrostSurfaceDark,
    onSurface = MuseColors.InkDark,
    surfaceVariant = Color(0xFF3E4A45),
    onSurfaceVariant = Color(0xFFBEC9C3),
    outline = MuseColors.MistOutlineDark,
    outlineVariant = Color(0xFF3E4A45),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)
