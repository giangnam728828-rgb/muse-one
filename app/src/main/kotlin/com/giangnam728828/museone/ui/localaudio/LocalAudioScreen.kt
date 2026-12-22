package com.giangnam728828.museone.ui.localaudio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.component.MuseGlassCard
import com.giangnam728828.museone.coreui.theme.MuseSpacing
import com.giangnam728828.museone.coreui.theme.MuseTheme
import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot
import com.giangnam728828.museone.domain.playback.PlaybackStatus

/**
 * 本地音频库路由：接入 SAF 文件选择器；取消选择（null）时不调用 ViewModel、不写数据库、不显示错误。
 */
@Composable
fun LocalAudioRoute(
    viewModel: LocalAudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(OpenLocalAudioContract()) { result ->
        if (result != null) {
            viewModel.importAudio(result.toSelection())
        }
    }

    LocalAudioScreen(
        uiState = uiState,
        onPickAudio = { picker.launch(Unit) },
        onRemoveAudio = viewModel::removeAudio,
        onPlayAudio = viewModel::playAudio,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSeekTo = viewModel::seekTo,
        onStopPlayback = viewModel::stopPlayback,
        onRetryPlayback = viewModel::retryPlayback,
        onRetry = viewModel::retryLibrary,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * 本地音频库管理界面（无状态展示组件）。
 * 提供主动导入、播放/暂停/进度/停止、查看与移除资源登记能力；不提供下载或平台接入功能。
 */
@Composable
fun LocalAudioScreen(
    uiState: LocalAudioUiState,
    onPickAudio: () -> Unit,
    onRemoveAudio: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayAudio: (String) -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onStopPlayback: () -> Unit = {},
    onRetryPlayback: () -> Unit = {},
) {
    var pendingRemoval by remember { mutableStateOf<LocalAudioFile?>(null) }
    val isImporting = uiState.importStatus == LocalAudioImportStatus.Importing
    val isRemoving = uiState.removeStatus is LocalAudioRemoveStatus.Removing
    val operationsIdle = !isImporting && !isRemoving

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(LOCAL_AUDIO_SCREEN_TEST_TAG),
        containerColor = Color.Transparent,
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
                    text = "本地音频库",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onBack) {
                    Text(text = "返回首页")
                }
            }
            Text(
                text = "通过系统文件选择器主动导入单个音频文件；仅登记本机资源与读取授权，不上传、不复制音频文件。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = onPickAudio,
                enabled = !isImporting && !isRemoving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(LOCAL_AUDIO_IMPORT_BUTTON_TEST_TAG),
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(MuseSpacing.sm))
                    Text(text = "导入中…")
                } else {
                    Text(text = "导入本地音频")
                }
            }

            ImportStatusMessage(uiState.importStatus)
            RemoveStatusMessage(uiState.removeStatus)
            PlaybackPanel(
                playback = uiState.playback,
                preparing = uiState.playbackPreparing,
                failure = uiState.playbackFailure,
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onStop = onStopPlayback,
                onRetry = onRetryPlayback,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (val library = uiState.library) {
                    LocalAudioLibraryState.Loading -> Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .testTag(LOCAL_AUDIO_LOADING_TEST_TAG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MuseSpacing.md),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "正在读取本地音频资源…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is LocalAudioLibraryState.Error -> MuseGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .testTag(LOCAL_AUDIO_ERROR_TEST_TAG),
                    ) {
                        Text(
                            text = library.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(MuseSpacing.md))
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(LOCAL_AUDIO_RETRY_TEST_TAG),
                        ) {
                            Text(text = "重试")
                        }
                    }

                    is LocalAudioLibraryState.Loaded -> {
                        if (library.files.isEmpty()) {
                            MuseGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .testTag(LOCAL_AUDIO_EMPTY_TEST_TAG),
                            ) {
                                Text(
                                    text = "还没有导入本地音频",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(MuseSpacing.sm))
                                Text(
                                    text = "点击「导入本地音频」从系统文件选择器选择单个音频文件。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag(LOCAL_AUDIO_LIST_TEST_TAG),
                                verticalArrangement = Arrangement.spacedBy(MuseSpacing.md),
                            ) {
                                items(items = library.files, key = { file -> file.audioId }) { file ->
                                    LocalAudioItemCard(
                                        file = file,
                                        actionsEnabled = !isRemoving && !isImporting,
                                        isCurrent = uiState.playback.currentTrackId == file.audioId,
                                        status = uiState.playback.status,
                                        onRequestRemove = { pendingRemoval = file },
                                        onPlay = { onPlayAudio(file.audioId) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val removalTarget = pendingRemoval
    if (removalTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(text = "移除本地音频资源？") },
            text = {
                Text(
                    text = "将仅从 MUSE ONE 本地音频库移除该资源登记并释放读取授权，不会删除设备上的音频文件；关联收藏会保留。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveAudio(removalTarget.audioId)
                        pendingRemoval = null
                    },
                    enabled = operationsIdle,
                    modifier = Modifier.testTag(LOCAL_AUDIO_CONFIRM_REMOVE_TEST_TAG),
                ) {
                    Text(text = "确认移除")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRemoval = null },
                    modifier = Modifier.testTag(LOCAL_AUDIO_CANCEL_REMOVE_TEST_TAG),
                ) {
                    Text(text = "取消")
                }
            },
        )
    }
}

@Composable
private fun ImportStatusMessage(status: LocalAudioImportStatus) {
    when (status) {
        LocalAudioImportStatus.Idle -> Unit
        LocalAudioImportStatus.Importing -> Text(
            text = "正在导入本地音频…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(LOCAL_AUDIO_IMPORTING_TEST_TAG),
        )

        LocalAudioImportStatus.Imported -> Text(
            text = LOCAL_AUDIO_IMPORT_SUCCESS_MESSAGE,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(LOCAL_AUDIO_IMPORT_SUCCESS_TEST_TAG),
        )

        is LocalAudioImportStatus.Failed -> Text(
            text = status.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(LOCAL_AUDIO_IMPORT_FAILURE_TEST_TAG),
        )
    }
}

@Composable
private fun RemoveStatusMessage(status: LocalAudioRemoveStatus) {
    when (status) {
        LocalAudioRemoveStatus.Idle -> Unit
        is LocalAudioRemoveStatus.Removing -> Text(
            text = "正在移除本地音频资源…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(LOCAL_AUDIO_REMOVING_TEST_TAG),
        )

        LocalAudioRemoveStatus.Removed -> Text(
            text = LOCAL_AUDIO_REMOVE_SUCCESS_MESSAGE,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(LOCAL_AUDIO_REMOVE_SUCCESS_TEST_TAG),
        )

        is LocalAudioRemoveStatus.Failed -> Text(
            text = status.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(LOCAL_AUDIO_REMOVE_FAILURE_TEST_TAG),
        )
    }
}

@Composable
private fun PlaybackPanel(
    playback: PlaybackSnapshot,
    preparing: Boolean,
    failure: String?,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
) {
    MuseGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(LOCAL_AUDIO_PLAYBACK_PANEL_TEST_TAG),
    ) {
        Text(
            text = "本地播放",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.xs))
        if (playback.currentTrackId == null) {
            Text(
                text = "未选择播放曲目",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(LOCAL_AUDIO_PLAYBACK_IDLE_TEST_TAG),
            )
        } else {
            Text(
                text = "当前曲目：${playback.currentTrackId}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag(LOCAL_AUDIO_PLAYBACK_TRACK_TEST_TAG),
            )
            Text(
                text = playbackStatusLabel(playback.status),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(LOCAL_AUDIO_PLAYBACK_STATUS_TEST_TAG),
            )
            Spacer(modifier = Modifier.height(MuseSpacing.sm))
            val duration = playback.durationMs
            if (duration != null && duration > 0L) {
                var sliderPosition by remember { mutableStateOf(playback.positionMs.toFloat()) }
                LaunchedEffect(playback.positionMs, duration) {
                    sliderPosition = playback.positionMs.coerceIn(0L, duration).toFloat()
                }
                Slider(
                    value = sliderPosition,
                    valueRange = 0f..duration.toFloat(),
                    onValueChange = { sliderPosition = it },
                    onValueChangeFinished = { onSeekTo(sliderPosition.toLong()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(LOCAL_AUDIO_PROGRESS_TEST_TAG),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = formatLocalAudioDuration(sliderPosition.toLong()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(LOCAL_AUDIO_ELAPSED_TEST_TAG),
                    )
                    Text(
                        text = formatLocalAudioDuration(duration),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(LOCAL_AUDIO_DURATION_TEST_TAG),
                    )
                }
            } else {
                Text(
                    text = "时长未提供",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(MuseSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MuseSpacing.sm),
            ) {
                Button(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(LOCAL_AUDIO_PLAY_PAUSE_TEST_TAG),
                ) {
                    Text(text = if (playback.status == PlaybackStatus.PLAYING) "暂停" else "继续播放")
                }
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(LOCAL_AUDIO_STOP_TEST_TAG),
                ) {
                    Text(text = "停止")
                }
            }
        }
        if (preparing) {
            Spacer(modifier = Modifier.height(MuseSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(MuseSpacing.sm))
                Text(
                    text = "正在准备播放…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(LOCAL_AUDIO_PLAYBACK_PREPARING_TEST_TAG),
                )
            }
        }
        if (failure != null) {
            Spacer(modifier = Modifier.height(MuseSpacing.sm))
            Text(
                text = failure,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(LOCAL_AUDIO_PLAYBACK_FAILURE_TEST_TAG),
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier.testTag(LOCAL_AUDIO_PLAYBACK_RETRY_TEST_TAG),
            ) {
                Text(text = "重试播放")
            }
        }
    }
}

private fun playbackStatusLabel(status: PlaybackStatus): String = when (status) {
    PlaybackStatus.IDLE -> "已停止"
    PlaybackStatus.PREPARING -> "准备中"
    PlaybackStatus.READY -> "已就绪"
    PlaybackStatus.PLAYING -> "播放中"
    PlaybackStatus.PAUSED -> "已暂停"
    PlaybackStatus.ENDED -> "播放结束"
    PlaybackStatus.ERROR -> "播放错误"
}

@Composable
private fun LocalAudioItemCard(
    file: LocalAudioFile,
    actionsEnabled: Boolean,
    isCurrent: Boolean,
    status: PlaybackStatus,
    onRequestRemove: () -> Unit,
    onPlay: () -> Unit,
) {
    MuseGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = file.titleFallback,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.xs))
        Text(
            text = file.displayName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(MuseSpacing.xs))
        Text(
            text = localAudioMetaLine(file),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isCurrent) {
            Spacer(modifier = Modifier.height(MuseSpacing.xs))
            Text(
                text = "当前播放：${playbackStatusLabel(status)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag(localAudioPlaybackStateTestTag(file.audioId)),
            )
        }
        Spacer(modifier = Modifier.height(MuseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MuseSpacing.sm),
        ) {
            Button(
                onClick = onPlay,
                enabled = actionsEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag(localAudioPlayTestTag(file.audioId)),
            ) {
                Text(text = "播放")
            }
            OutlinedButton(
                onClick = onRequestRemove,
                enabled = actionsEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag(localAudioRemoveTestTag(file.audioId)),
            ) {
                Text(text = "移除")
            }
        }
    }
}

internal fun localAudioMetaLine(file: LocalAudioFile): String {
    val duration = file.durationMs?.let { "时长 ${formatLocalAudioDuration(it)}" } ?: "时长未提供"
    return "$duration · 仅本机资源登记"
}

private fun formatLocalAudioDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1_000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

const val LOCAL_AUDIO_SCREEN_TEST_TAG = "local_audio_screen"
const val LOCAL_AUDIO_IMPORT_BUTTON_TEST_TAG = "local_audio_import_button"
const val LOCAL_AUDIO_IMPORTING_TEST_TAG = "local_audio_importing"
const val LOCAL_AUDIO_IMPORT_SUCCESS_TEST_TAG = "local_audio_import_success"
const val LOCAL_AUDIO_IMPORT_FAILURE_TEST_TAG = "local_audio_import_failure"
const val LOCAL_AUDIO_REMOVING_TEST_TAG = "local_audio_removing"
const val LOCAL_AUDIO_REMOVE_SUCCESS_TEST_TAG = "local_audio_remove_success"
const val LOCAL_AUDIO_REMOVE_FAILURE_TEST_TAG = "local_audio_remove_failure"
const val LOCAL_AUDIO_LOADING_TEST_TAG = "local_audio_loading"
const val LOCAL_AUDIO_EMPTY_TEST_TAG = "local_audio_empty"
const val LOCAL_AUDIO_ERROR_TEST_TAG = "local_audio_error"
const val LOCAL_AUDIO_RETRY_TEST_TAG = "local_audio_retry"
const val LOCAL_AUDIO_LIST_TEST_TAG = "local_audio_list"
const val LOCAL_AUDIO_CONFIRM_REMOVE_TEST_TAG = "local_audio_confirm_remove"
const val LOCAL_AUDIO_CANCEL_REMOVE_TEST_TAG = "local_audio_cancel_remove"
const val LOCAL_AUDIO_REMOVE_TAG_PREFIX = "local_audio_remove_"
const val LOCAL_AUDIO_PLAY_TAG_PREFIX = "local_audio_play_"
const val LOCAL_AUDIO_PLAYBACK_STATE_TAG_PREFIX = "local_audio_playback_state_"
const val LOCAL_AUDIO_PLAYBACK_PANEL_TEST_TAG = "local_audio_playback_panel"
const val LOCAL_AUDIO_PLAYBACK_IDLE_TEST_TAG = "local_audio_playback_idle"
const val LOCAL_AUDIO_PLAYBACK_TRACK_TEST_TAG = "local_audio_playback_track"
const val LOCAL_AUDIO_PLAYBACK_STATUS_TEST_TAG = "local_audio_playback_status"
const val LOCAL_AUDIO_PLAYBACK_PREPARING_TEST_TAG = "local_audio_playback_preparing"
const val LOCAL_AUDIO_PLAYBACK_FAILURE_TEST_TAG = "local_audio_playback_failure"
const val LOCAL_AUDIO_PLAYBACK_RETRY_TEST_TAG = "local_audio_playback_retry"
const val LOCAL_AUDIO_PROGRESS_TEST_TAG = "local_audio_progress"
const val LOCAL_AUDIO_ELAPSED_TEST_TAG = "local_audio_elapsed"
const val LOCAL_AUDIO_DURATION_TEST_TAG = "local_audio_duration"
const val LOCAL_AUDIO_PLAY_PAUSE_TEST_TAG = "local_audio_play_pause"
const val LOCAL_AUDIO_STOP_TEST_TAG = "local_audio_stop"

fun localAudioRemoveTestTag(audioId: String): String = "$LOCAL_AUDIO_REMOVE_TAG_PREFIX$audioId"

fun localAudioPlayTestTag(audioId: String): String = "$LOCAL_AUDIO_PLAY_TAG_PREFIX$audioId"

fun localAudioPlaybackStateTestTag(audioId: String): String =
    "$LOCAL_AUDIO_PLAYBACK_STATE_TAG_PREFIX$audioId"

@Preview(showBackground = true)
@Composable
private fun LocalAudioScreenPreview() {
    MuseTheme {
        CrystalFrostBackground {
            LocalAudioScreen(
                uiState = LocalAudioUiState(
                    library = LocalAudioLibraryState.Loaded(emptyList()),
                ),
                onPickAudio = {},
                onRemoveAudio = {},
                onRetry = {},
                onBack = {},
            )
        }
    }
}
