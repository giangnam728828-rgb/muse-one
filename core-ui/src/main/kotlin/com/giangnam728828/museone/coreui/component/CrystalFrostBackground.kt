package com.giangnam728828.museone.coreui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush

/**
 * Crystal Frost 背景：由主题背景色与主色容器组成柔和冷色渐变，
 * 为磨砂玻璃卡片提供统一衬底。
 */
@Composable
fun CrystalFrostBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val brush = Brush.verticalGradient(
        colors = listOf(
            colorScheme.background,
            colorScheme.primaryContainer.copy(alpha = 0.35f),
            colorScheme.background,
        ),
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush),
        content = content,
    )
}
