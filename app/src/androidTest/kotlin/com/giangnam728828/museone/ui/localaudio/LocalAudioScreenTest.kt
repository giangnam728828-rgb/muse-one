package com.giangnam728828.museone.ui.localaudio

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.coreui.theme.MuseTheme
import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAudioScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val audioFile = LocalAudioFile(
        audioId = "audio-001",
        contentUri = "content://muse.test/audio/1",
        displayName = "Frost Glass.flac",
        mimeType = "audio/flac",
        durationMs = 225_000L,
        titleFallback = "Frost Glass",
        importedAtEpochMs = 1_700_000_000_000L,
    )

    private fun setContent(
        uiState: LocalAudioUiState,
        onPickAudio: () -> Unit = {},
        onRemoveAudio: (String) -> Unit = {},
        onRetry: () -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        composeRule.setContent {
            MuseTheme {
                LocalAudioScreen(
                    uiState = uiState,
                    onPickAudio = onPickAudio,
                    onRemoveAudio = onRemoveAudio,
                    onRetry = onRetry,
                    onBack = onBack,
                )
            }
        }
    }

    @Test
    fun loadingState_showsLoadingContent() {
        setContent(LocalAudioUiState(library = LocalAudioLibraryState.Loading))

        composeRule.onNodeWithTag(LOCAL_AUDIO_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(LOCAL_AUDIO_LOADING_TEST_TAG).assertExists()
        composeRule.onNodeWithText("本地音频库").assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORT_BUTTON_TEST_TAG).assertIsDisplayed()
    }

    @Test
    fun emptyLibrary_showsEmptyState() {
        setContent(LocalAudioUiState(library = LocalAudioLibraryState.Loaded(emptyList())))

        composeRule.onNodeWithTag(LOCAL_AUDIO_EMPTY_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("还没有导入本地音频").assertIsDisplayed()
    }

    @Test
    fun loadedLibrary_showsTitleDisplayNameAndDuration() {
        setContent(LocalAudioUiState(library = LocalAudioLibraryState.Loaded(listOf(audioFile))))

        composeRule.onNodeWithTag(LOCAL_AUDIO_LIST_TEST_TAG).assertExists()
        composeRule.onNodeWithText("Frost Glass").assertIsDisplayed()
        composeRule.onNodeWithText("Frost Glass.flac").assertIsDisplayed()
        composeRule.onNodeWithText("时长 3:45 · 仅本机资源登记").assertIsDisplayed()
        composeRule.onNodeWithTag(localAudioRemoveTestTag("audio-001")).assertIsDisplayed()
    }

    @Test
    fun removeAction_showsConfirmationAndConfirmInvokesCallback() {
        var removedId: String? = null
        setContent(
            uiState = LocalAudioUiState(library = LocalAudioLibraryState.Loaded(listOf(audioFile))),
            onRemoveAudio = { removedId = it },
        )

        composeRule.onNodeWithTag(localAudioRemoveTestTag("audio-001")).performClick()
        composeRule.onNodeWithText("移除本地音频资源？").assertIsDisplayed()

        composeRule.onNodeWithTag(LOCAL_AUDIO_CONFIRM_REMOVE_TEST_TAG).performClick()

        assertEquals("audio-001", removedId)
    }

    @Test
    fun removeAction_cancelDoesNotInvokeCallback() {
        var removedId: String? = null
        setContent(
            uiState = LocalAudioUiState(library = LocalAudioLibraryState.Loaded(listOf(audioFile))),
            onRemoveAudio = { removedId = it },
        )

        composeRule.onNodeWithTag(localAudioRemoveTestTag("audio-001")).performClick()
        composeRule.onNodeWithTag(LOCAL_AUDIO_CANCEL_REMOVE_TEST_TAG).performClick()

        assertEquals(null, removedId)
        composeRule.onNodeWithText("移除本地音频资源？").assertDoesNotExist()
    }

    @Test
    fun importingState_disablesImportButtonAndShowsProgress() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(emptyList()),
                importStatus = LocalAudioImportStatus.Importing,
            ),
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORT_BUTTON_TEST_TAG).assertIsNotEnabled()
        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORTING_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("导入中…").assertIsDisplayed()
    }

    @Test
    fun importSuccessAndFailure_showFeedback() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                importStatus = LocalAudioImportStatus.Imported,
            ),
        )
        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORT_SUCCESS_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText(LOCAL_AUDIO_IMPORT_SUCCESS_MESSAGE).assertIsDisplayed()
    }

    @Test
    fun importFailureAndRemoveFeedback_areDisplayed() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                importStatus = LocalAudioImportStatus.Failed(LOCAL_AUDIO_IMPORT_FAILURE_MESSAGE),
                removeStatus = LocalAudioRemoveStatus.Failed(LOCAL_AUDIO_REMOVE_FAILURE_MESSAGE),
            ),
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORT_FAILURE_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("文件不可访问，请重新选择或移除").assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_REMOVE_FAILURE_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("移除失败，请重试").assertIsDisplayed()
    }

    @Test
    fun removingState_disablesRemoveActionAndShowsProgress() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                removeStatus = LocalAudioRemoveStatus.Removing("audio-001"),
            ),
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_REMOVING_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(localAudioRemoveTestTag("audio-001")).assertIsNotEnabled()
    }

    @Test
    fun importingState_disablesRemoveAction() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                importStatus = LocalAudioImportStatus.Importing,
            ),
        )

        composeRule.onNodeWithTag(localAudioRemoveTestTag("audio-001")).assertIsNotEnabled()
    }

    @Test
    fun removingState_disablesImportButton() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                removeStatus = LocalAudioRemoveStatus.Removing("audio-001"),
            ),
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORT_BUTTON_TEST_TAG).assertIsNotEnabled()
    }

    @Test
    fun errorState_showsRetryAndTriggersCallback() {
        var retried = false
        setContent(
            uiState = LocalAudioUiState(
                library = LocalAudioLibraryState.Error(LOCAL_AUDIO_LIBRARY_ERROR_MESSAGE),
            ),
            onRetry = { retried = true },
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_ERROR_TEST_TAG).assertExists()
        composeRule.onNodeWithText(LOCAL_AUDIO_LIBRARY_ERROR_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_RETRY_TEST_TAG).performClick()

        assertTrue(retried)
    }

    @Test
    fun playbackPanel_showsPlayingStateProgressAndControls() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                playback = com.giangnam728828.museone.domain.playback.PlaybackSnapshot(
                    status = com.giangnam728828.museone.domain.playback.PlaybackStatus.PLAYING,
                    currentTrackId = "audio-001",
                    positionMs = 30_000L,
                    durationMs = 225_000L,
                ),
            ),
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_PLAYBACK_PANEL_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_PLAYBACK_TRACK_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_PLAYBACK_STATUS_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_PROGRESS_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_PLAY_PAUSE_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_STOP_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(localAudioPlaybackStateTestTag("audio-001")).assertIsDisplayed()
        composeRule.onNodeWithTag(localAudioPlayTestTag("audio-001")).assertIsEnabled()
    }

    @Test
    fun playbackFailure_showsMessageAndRetry() {
        setContent(
            LocalAudioUiState(
                library = LocalAudioLibraryState.Loaded(listOf(audioFile)),
                playbackFailure = LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE,
            ),
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_PLAYBACK_FAILURE_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_AUDIO_PLAYBACK_RETRY_TEST_TAG).assertIsDisplayed()
    }

    @Test
    fun pickAudioAndBack_invokeCallbacks() {
        var picked = false
        var backed = false
        setContent(
            uiState = LocalAudioUiState(library = LocalAudioLibraryState.Loaded(emptyList())),
            onPickAudio = { picked = true },
            onBack = { backed = true },
        )

        composeRule.onNodeWithTag(LOCAL_AUDIO_IMPORT_BUTTON_TEST_TAG).performClick()
        composeRule.onNodeWithText("返回首页").performClick()

        assertTrue(picked)
        assertTrue(backed)
    }
}
