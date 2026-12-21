package com.giangnam728828.museone.coreui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
fun MuseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MuseDarkColorScheme else MuseLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = MuseTypography,
        shapes = MuseShapes,
        content = content,
    )
}
