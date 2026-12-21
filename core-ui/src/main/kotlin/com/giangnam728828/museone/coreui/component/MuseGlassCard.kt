package com.giangnam728828.museone.coreui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.giangnam728828.museone.coreui.theme.MuseGlassTokens
import com.giangnam728828.museone.coreui.theme.MuseRadius
import com.giangnam728828.museone.coreui.theme.MuseSpacing

/**
 * 基础磨砂玻璃卡片：使用半透明表面 + 细描边模拟霜面玻璃质感，
 * 不引入额外大型 UI 库，颜色统一取自 MaterialTheme。
 */
@Composable
fun MuseGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MuseRadius.large),
    contentPadding: PaddingValues = PaddingValues(MuseSpacing.lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = MuseGlassTokens.SURFACE_ALPHA),
        border = BorderStroke(
            width = MuseGlassTokens.borderWidth,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = MuseGlassTokens.BORDER_ALPHA),
        ),
        tonalElevation = 0.dp,
        shadowElevation = MuseGlassTokens.elevation,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}
