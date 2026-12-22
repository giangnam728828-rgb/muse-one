package com.giangnam728828.museone.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.giangnam728828.museone.coreui.component.MuseGlassCard
import com.giangnam728828.museone.coreui.theme.MuseSpacing

@Composable
fun HomeScreen(
    onOpenFavorites: () -> Unit,
    onOpenLocalAudio: () -> Unit,
    onOpenReserved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MuseSpacing.lg)
            .padding(top = MuseSpacing.xl, bottom = MuseSpacing.lg)
            .testTag(HOME_SCREEN_TEST_TAG),
        verticalArrangement = Arrangement.spacedBy(MuseSpacing.lg),
    ) {
        Text(
            text = "MUSE ONE",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Crystal Frost Glass · Emerald Green",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        MuseGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "应用基础架构已就绪",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(MuseSpacing.sm))
            Text(
                text = "Compose 主题、Navigation 与领域契约已完成基础装配。音乐功能将在后续任务书中接入。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = onOpenFavorites,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "查看本地收藏")
        }

        Button(
            onClick = onOpenLocalAudio,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "本地音频库")
        }

        OutlinedButton(
            onClick = onOpenReserved,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "查看架构预留页")
        }
    }
}

const val HOME_SCREEN_TEST_TAG = "home_screen"
