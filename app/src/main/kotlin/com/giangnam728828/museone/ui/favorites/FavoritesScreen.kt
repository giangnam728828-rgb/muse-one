package com.giangnam728828.museone.ui.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.component.MuseGlassCard
import com.giangnam728828.museone.coreui.theme.MuseSpacing
import com.giangnam728828.museone.coreui.theme.MuseTheme
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.result.DomainError

/**
 * 收藏页面路由：从 [FavoritesViewModel] 收集 UI 状态与一次性事件，并把用户操作委托给 ViewModel。
 */
@Composable
fun FavoritesRoute(
    viewModel: FavoritesViewModel,
    onBack: () -> Unit,
    onOpenLocalEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                FavoritesEvent.Added -> "已添加到本地收藏"
                is FavoritesEvent.Removed -> "已删除本地收藏"
                is FavoritesEvent.Failed -> "操作失败：${event.error.message}"
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    FavoritesScreen(
        uiState = uiState,
        onRemoveFavorite = viewModel::removeFavorite,
        onRetry = viewModel::retry,
        onBack = onBack,
        onOpenLocalEntry = onOpenLocalEntry,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/**
 * 本地收藏页面（无状态展示组件）。
 * 只展示本地 Room 数据库中的收藏快照，不提供任何平台同步或播放行为。
 */
@Composable
fun FavoritesScreen(
    uiState: FavoritesUiState,
    onRemoveFavorite: (Long) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onOpenLocalEntry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(FAVORITES_SCREEN_TEST_TAG),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = MuseSpacing.lg)
                .padding(top = MuseSpacing.lg, bottom = MuseSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MuseSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "本地收藏",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onBack) {
                    Text(text = "返回首页")
                }
            }
            Text(
                text = "收藏记录仅保存在本机数据库，不进行平台云端同步。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = onOpenLocalEntry,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(FAVORITES_MANUAL_ENTRY_TEST_TAG),
            ) {
                Text(text = "手动录入")
            }

            when (uiState) {
                FavoritesUiState.Loading -> LoadingContent()
                is FavoritesUiState.Success -> {
                    if (uiState.tracks.isEmpty()) {
                        EmptyContent()
                    } else {
                        FavoriteListContent(
                            tracks = uiState.tracks,
                            isPending = uiState.isPending,
                            onRemoveFavorite = onRemoveFavorite,
                        )
                    }
                }
                is FavoritesUiState.Error -> ErrorContent(
                    error = uiState.error,
                    onRetry = onRetry,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.LoadingContent() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.testTag(FAVORITES_LOADING_TEST_TAG),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MuseSpacing.md),
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text(
                text = "正在读取本地收藏…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyContent() {
    MuseGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(FAVORITES_EMPTY_TEST_TAG),
    ) {
        Text(
            text = "还没有本地收藏",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.sm))
        Text(
            text = "收藏的歌曲快照会保存在这台设备的本地数据库中，可离线查看。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ColumnScope.FavoriteListContent(
    tracks: List<FavoriteTrack>,
    isPending: Boolean,
    onRemoveFavorite: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        verticalArrangement = Arrangement.spacedBy(MuseSpacing.sm),
    ) {
        if (isPending) {
            Text(
                text = "正在处理收藏操作…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(FAVORITES_PENDING_TEST_TAG),
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag(FAVORITES_LIST_TEST_TAG),
            verticalArrangement = Arrangement.spacedBy(MuseSpacing.md),
        ) {
            items(items = tracks, key = { track -> track.favoriteId }) { track ->
                FavoriteTrackCard(
                    track = track,
                    enabled = !isPending,
                    onRemove = { onRemoveFavorite(track.favoriteId) },
                )
            }
        }
    }
}

@Composable
private fun FavoriteTrackCard(
    track: FavoriteTrack,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    MuseGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.xs))
        Text(
            text = buildArtistLine(track),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.xs))
        Text(
            text = buildMetadataLine(track),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.sm))
        OutlinedButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.testTag(favoriteRemoveTestTag(track.favoriteId)),
        ) {
            Text(text = "删除收藏")
        }
    }
}

@Composable
private fun ErrorContent(
    error: DomainError,
    onRetry: () -> Unit,
) {
    MuseGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(FAVORITES_ERROR_TEST_TAG),
    ) {
        Text(
            text = "读取本地收藏失败",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.sm))
        Text(
            text = error.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.md))
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(FAVORITES_RETRY_TEST_TAG),
        ) {
            Text(text = "重试")
        }
    }
}

internal fun buildArtistLine(track: FavoriteTrack): String {
    val album = track.album
    return if (album == null) track.artist else "${track.artist} · $album"
}

internal fun buildMetadataLine(track: FavoriteTrack): String {
    val duration = track.durationMs
    val durationPart = if (duration == null) "" else "时长 ${formatDuration(duration)} · "
    return durationPart + favoriteSourceLabel(track.source)
}

internal fun favoriteSourceLabel(source: FavoriteSource): String = when (source) {
    is FavoriteSource.Local -> "来源：本地记录（本机元数据）"
    is FavoriteSource.Provider -> "来源：平台标识 ${source.providerId.value}（本地快照，未同步）"
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1_000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

const val FAVORITES_SCREEN_TEST_TAG = "favorites_screen"
const val FAVORITES_LOADING_TEST_TAG = "favorites_loading"
const val FAVORITES_EMPTY_TEST_TAG = "favorites_empty"
const val FAVORITES_LIST_TEST_TAG = "favorites_list"
const val FAVORITES_PENDING_TEST_TAG = "favorites_pending"
const val FAVORITES_ERROR_TEST_TAG = "favorites_error"
const val FAVORITES_RETRY_TEST_TAG = "favorites_retry"
const val FAVORITES_MANUAL_ENTRY_TEST_TAG = "favorites_manual_entry_button"
const val FAVORITE_REMOVE_TAG_PREFIX = "favorite_remove_"

fun favoriteRemoveTestTag(favoriteId: Long): String = "$FAVORITE_REMOVE_TAG_PREFIX$favoriteId"

@Preview(showBackground = true)
@Composable
private fun FavoritesScreenPreview() {
    MuseTheme {
        CrystalFrostBackground {
            FavoritesScreen(
                uiState = FavoritesUiState.Success(
                    tracks = emptyList(),
                ),
                onRemoveFavorite = {},
                onRetry = {},
                onBack = {},
                onOpenLocalEntry = {},
            )
        }
    }
}
