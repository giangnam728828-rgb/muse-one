package com.giangnam728828.museone.ui.reserved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.giangnam728828.museone.coreui.component.MuseGlassCard
import com.giangnam728828.museone.coreui.theme.MuseSpacing

@Composable
fun ReservedScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MuseSpacing.lg)
            .padding(top = MuseSpacing.xl, bottom = MuseSpacing.lg)
            .testTag(RESERVED_SCREEN_TEST_TAG),
        verticalArrangement = Arrangement.spacedBy(MuseSpacing.lg),
    ) {
        Text(
            text = "功能模块预留",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        MuseGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "此页面用于验证 Navigation Compose 导航框架，后续音乐页面将在此扩展。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "返回首页")
        }
    }
}

const val RESERVED_SCREEN_TEST_TAG = "reserved_screen"
