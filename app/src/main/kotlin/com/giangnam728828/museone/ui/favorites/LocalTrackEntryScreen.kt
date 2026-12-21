package com.giangnam728828.museone.ui.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.component.MuseGlassCard
import com.giangnam728828.museone.coreui.theme.MuseSpacing
import com.giangnam728828.museone.coreui.theme.MuseTheme

/**
 * 手动录入本地曲目路由：从 [LocalTrackEntryViewModel] 收集表单状态与保存事件。
 * 保存成功后通过 [onSaved] 返回收藏页面，列表由仓库观察 Flow 自动更新。
 */
@Composable
fun LocalTrackEntryRoute(
    viewModel: LocalTrackEntryViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is LocalTrackEntryEvent.Saved) {
                onSaved()
            }
        }
    }

    LocalTrackEntryScreen(
        uiState = uiState,
        onTitleChange = viewModel::updateTitle,
        onArtistChange = viewModel::updateArtist,
        onAlbumChange = viewModel::updateAlbum,
        onDurationChange = viewModel::updateDuration,
        onArtworkUriChange = viewModel::updateArtworkUri,
        onSubmit = viewModel::submit,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * 手动录入本地曲目页面（无状态展示组件）。
 * 表单内容仅保存到本机 Room 收藏数据库，不连接任何音乐平台，不伪造搜索结果或来源。
 */
@Composable
fun LocalTrackEntryScreen(
    uiState: LocalTrackEntryUiState,
    onTitleChange: (String) -> Unit,
    onArtistChange: (String) -> Unit,
    onAlbumChange: (String) -> Unit,
    onDurationChange: (String) -> Unit,
    onArtworkUriChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSaving = uiState.status == LocalTrackEntryStatus.Saving
    val isSaved = uiState.status == LocalTrackEntryStatus.Saved
    val fieldsEnabled = !isSaving

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(LOCAL_TRACK_ENTRY_SCREEN_TEST_TAG),
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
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
                    text = "手动录入本地曲目",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onBack) {
                    Text(text = "返回")
                }
            }
            Text(
                text = "手动填写的曲目信息只会保存在本机，不来自任何音乐平台，也不会同步到云端。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            MuseGlassCard(modifier = Modifier.fillMaxWidth()) {
                EntryTextField(
                    value = uiState.title,
                    onValueChange = onTitleChange,
                    label = "歌曲标题（必填）",
                    fieldTestTag = LOCAL_TRACK_TITLE_FIELD_TEST_TAG,
                    error = uiState.titleError,
                    errorTestTag = LOCAL_TRACK_TITLE_ERROR_TEST_TAG,
                    enabled = fieldsEnabled,
                )
                Spacer(modifier = Modifier.height(MuseSpacing.sm))
                EntryTextField(
                    value = uiState.artist,
                    onValueChange = onArtistChange,
                    label = "艺人（必填）",
                    fieldTestTag = LOCAL_TRACK_ARTIST_FIELD_TEST_TAG,
                    error = uiState.artistError,
                    errorTestTag = LOCAL_TRACK_ARTIST_ERROR_TEST_TAG,
                    enabled = fieldsEnabled,
                )
                Spacer(modifier = Modifier.height(MuseSpacing.sm))
                EntryTextField(
                    value = uiState.album,
                    onValueChange = onAlbumChange,
                    label = "专辑（可选）",
                    fieldTestTag = LOCAL_TRACK_ALBUM_FIELD_TEST_TAG,
                    enabled = fieldsEnabled,
                )
                Spacer(modifier = Modifier.height(MuseSpacing.sm))
                EntryTextField(
                    value = uiState.duration,
                    onValueChange = onDurationChange,
                    label = "时长（可选）",
                    fieldTestTag = LOCAL_TRACK_DURATION_FIELD_TEST_TAG,
                    error = uiState.durationError,
                    errorTestTag = LOCAL_TRACK_DURATION_ERROR_TEST_TAG,
                    supportingHint = "格式 mm:ss，例如 03:45",
                    enabled = fieldsEnabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                Spacer(modifier = Modifier.height(MuseSpacing.sm))
                EntryTextField(
                    value = uiState.artworkUri,
                    onValueChange = onArtworkUriChange,
                    label = "封面 URI（可选）",
                    fieldTestTag = LOCAL_TRACK_ARTWORK_FIELD_TEST_TAG,
                    supportingHint = "仅保存字符串引用，不下载或加载网络图片",
                    enabled = fieldsEnabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }

            val errorStatus = uiState.status as? LocalTrackEntryStatus.Error
            if (errorStatus != null) {
                Text(
                    text = "保存失败：${errorStatus.message}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(LOCAL_TRACK_SUBMIT_ERROR_TEST_TAG),
                )
            }
            if (isSaved) {
                Text(
                    text = "保存成功，已添加到本地收藏",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag(LOCAL_TRACK_SAVED_TEST_TAG),
                )
            }

            Button(
                onClick = onSubmit,
                enabled = !isSaving && !isSaved,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(LOCAL_TRACK_SAVE_BUTTON_TEST_TAG),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(MuseSpacing.sm))
                    Text(text = "保存中…")
                } else {
                    Text(text = "保存")
                }
            }
        }
    }
}

@Composable
private fun EntryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    fieldTestTag: String,
    enabled: Boolean,
    error: String? = null,
    errorTestTag: String? = null,
    supportingHint: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label) },
        singleLine = true,
        enabled = enabled,
        isError = error != null,
        supportingText = when {
            error != null && errorTestTag != null -> {
                {
                    Text(
                        text = error,
                        modifier = Modifier.testTag(errorTestTag),
                    )
                }
            }

            supportingHint != null -> {
                { Text(text = supportingHint) }
            }

            else -> null
        },
        keyboardOptions = keyboardOptions,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(fieldTestTag),
    )
}

const val LOCAL_TRACK_ENTRY_SCREEN_TEST_TAG = "local_track_entry_screen"
const val LOCAL_TRACK_TITLE_FIELD_TEST_TAG = "local_track_title_field"
const val LOCAL_TRACK_ARTIST_FIELD_TEST_TAG = "local_track_artist_field"
const val LOCAL_TRACK_ALBUM_FIELD_TEST_TAG = "local_track_album_field"
const val LOCAL_TRACK_DURATION_FIELD_TEST_TAG = "local_track_duration_field"
const val LOCAL_TRACK_ARTWORK_FIELD_TEST_TAG = "local_track_artwork_field"
const val LOCAL_TRACK_TITLE_ERROR_TEST_TAG = "local_track_title_error"
const val LOCAL_TRACK_ARTIST_ERROR_TEST_TAG = "local_track_artist_error"
const val LOCAL_TRACK_DURATION_ERROR_TEST_TAG = "local_track_duration_error"
const val LOCAL_TRACK_SUBMIT_ERROR_TEST_TAG = "local_track_submit_error"
const val LOCAL_TRACK_SAVED_TEST_TAG = "local_track_saved"
const val LOCAL_TRACK_SAVE_BUTTON_TEST_TAG = "local_track_save_button"

@Preview(showBackground = true)
@Composable
private fun LocalTrackEntryScreenPreview() {
    MuseTheme {
        CrystalFrostBackground {
            LocalTrackEntryScreen(
                uiState = LocalTrackEntryUiState(),
                onTitleChange = {},
                onArtistChange = {},
                onAlbumChange = {},
                onDurationChange = {},
                onArtworkUriChange = {},
                onSubmit = {},
                onBack = {},
            )
        }
    }
}
