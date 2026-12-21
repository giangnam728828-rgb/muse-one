package com.giangnam728828.museone.ui.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.theme.MuseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalTrackEntryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(
        uiState: LocalTrackEntryUiState,
        onTitleChange: (String) -> Unit = {},
        onArtistChange: (String) -> Unit = {},
        onAlbumChange: (String) -> Unit = {},
        onDurationChange: (String) -> Unit = {},
        onArtworkUriChange: (String) -> Unit = {},
        onSubmit: () -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        composeRule.setContent {
            MuseTheme {
                CrystalFrostBackground {
                    LocalTrackEntryScreen(
                        uiState = uiState,
                        onTitleChange = onTitleChange,
                        onArtistChange = onArtistChange,
                        onAlbumChange = onAlbumChange,
                        onDurationChange = onDurationChange,
                        onArtworkUriChange = onArtworkUriChange,
                        onSubmit = onSubmit,
                        onBack = onBack,
                    )
                }
            }
        }
    }

    @Test
    fun entryScreen_displaysAllFieldsAndActions() {
        setContent(LocalTrackEntryUiState())

        composeRule.onNodeWithTag(LOCAL_TRACK_ENTRY_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithText("手动录入本地曲目").assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_TRACK_TITLE_FIELD_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(LOCAL_TRACK_ARTIST_FIELD_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(LOCAL_TRACK_ALBUM_FIELD_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(LOCAL_TRACK_DURATION_FIELD_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(LOCAL_TRACK_ARTWORK_FIELD_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(LOCAL_TRACK_SAVE_BUTTON_TEST_TAG).assertExists()
        composeRule.onNodeWithText("保存").assertIsDisplayed()
        composeRule.onNodeWithText("返回").assertIsDisplayed()
    }

    @Test
    fun requiredFieldErrors_areDisplayed() {
        setContent(
            LocalTrackEntryUiState(
                titleError = "请输入歌曲标题",
                artistError = "请输入艺人名称",
            ),
        )

        composeRule.onNodeWithTag(LOCAL_TRACK_TITLE_ERROR_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("请输入歌曲标题").assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_TRACK_ARTIST_ERROR_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("请输入艺人名称").assertIsDisplayed()
    }

    @Test
    fun durationError_isDisplayed() {
        setContent(
            LocalTrackEntryUiState(
                duration = "03:60",
                durationError = "秒数必须在 00–59 之间",
            ),
        )

        composeRule.onNodeWithTag(LOCAL_TRACK_DURATION_ERROR_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("秒数必须在 00–59 之间").assertIsDisplayed()
    }

    @Test
    fun savingState_disablesSaveButtonAndShowsProgress() {
        setContent(
            LocalTrackEntryUiState(
                title = "Frost Glass",
                artist = "MUSE",
                status = LocalTrackEntryStatus.Saving,
            ),
        )

        composeRule.onNodeWithTag(LOCAL_TRACK_SAVE_BUTTON_TEST_TAG).assertIsNotEnabled()
        composeRule.onNodeWithText("保存中…").assertIsDisplayed()
    }

    @Test
    fun savedState_showsSuccessFeedback() {
        setContent(
            LocalTrackEntryUiState(
                title = "Frost Glass",
                artist = "MUSE",
                status = LocalTrackEntryStatus.Saved,
            ),
        )

        composeRule.onNodeWithTag(LOCAL_TRACK_SAVED_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("保存成功，已添加到本地收藏").assertIsDisplayed()
        composeRule.onNodeWithTag(LOCAL_TRACK_SAVE_BUTTON_TEST_TAG).assertIsNotEnabled()
    }

    @Test
    fun errorState_showsSubmitError() {
        setContent(
            LocalTrackEntryUiState(
                title = "Frost Glass",
                artist = "MUSE",
                status = LocalTrackEntryStatus.Error("磁盘写入失败"),
            ),
        )

        composeRule.onNodeWithTag(LOCAL_TRACK_SUBMIT_ERROR_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("保存失败：磁盘写入失败").assertIsDisplayed()
    }

    @Test
    fun interactions_typingSaveAndBackInvokeCallbacks() {
        var submitted = false
        var backed = false
        var uiState by mutableStateOf(LocalTrackEntryUiState())

        composeRule.setContent {
            MuseTheme {
                CrystalFrostBackground {
                    LocalTrackEntryScreen(
                        uiState = uiState,
                        onTitleChange = { uiState = uiState.copy(title = it) },
                        onArtistChange = { uiState = uiState.copy(artist = it) },
                        onAlbumChange = { uiState = uiState.copy(album = it) },
                        onDurationChange = { uiState = uiState.copy(duration = it) },
                        onArtworkUriChange = { uiState = uiState.copy(artworkUri = it) },
                        onSubmit = { submitted = true },
                        onBack = { backed = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag(LOCAL_TRACK_TITLE_FIELD_TEST_TAG).performTextInput("Frost Glass")
        composeRule.onNodeWithTag(LOCAL_TRACK_SAVE_BUTTON_TEST_TAG).performClick()
        composeRule.onNodeWithText("返回").performClick()

        assertEquals("Frost Glass", uiState.title)
        assertTrue(submitted)
        assertTrue(backed)
    }
}
