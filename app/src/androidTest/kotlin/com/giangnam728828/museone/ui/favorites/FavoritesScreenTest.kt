package com.giangnam728828.museone.ui.favorites

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.theme.MuseTheme
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FavoritesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(
        uiState: FavoritesUiState,
        onRemoveFavorite: (Long) -> Unit = {},
        onRetry: () -> Unit = {},
        onBack: () -> Unit = {},
        onOpenLocalEntry: () -> Unit = {},
    ) {
        composeRule.setContent {
            MuseTheme {
                CrystalFrostBackground {
                    FavoritesScreen(
                        uiState = uiState,
                        onRemoveFavorite = onRemoveFavorite,
                        onRetry = onRetry,
                        onBack = onBack,
                        onOpenLocalEntry = onOpenLocalEntry,
                    )
                }
            }
        }
    }

    @Test
    fun loadingState_showsLoadingContent() {
        setContent(FavoritesUiState.Loading)

        composeRule.onNodeWithTag(FAVORITES_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(FAVORITES_LOADING_TEST_TAG).assertExists()
        composeRule.onNodeWithText("本地收藏").assertIsDisplayed()
    }

    @Test
    fun successEmpty_showsEmptyState() {
        setContent(FavoritesUiState.Success(tracks = emptyList()))

        composeRule.onNodeWithTag(FAVORITES_EMPTY_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("还没有本地收藏").assertIsDisplayed()
    }

    @Test
    fun successWithTracks_showsTrackAndDeleteAction() {
        var removedId: Long? = null
        val tracks = listOf(
            FavoriteTrack(
                favoriteId = 1L,
                source = FavoriteSource.Local("local-entry-001"),
                title = "Frost Glass",
                artist = "MUSE",
                album = "Emerald",
                durationMs = 185_000L,
                favoritedAtEpochMs = 1_700_000_000_000L,
            ),
            FavoriteTrack(
                favoriteId = 2L,
                source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
                title = "Emerald Echo",
                artist = "MUSE",
                favoritedAtEpochMs = 1_700_000_001_000L,
            ),
        )
        setContent(
            uiState = FavoritesUiState.Success(tracks = tracks),
            onRemoveFavorite = { removedId = it },
        )

        composeRule.onNodeWithTag(FAVORITES_LIST_TEST_TAG).assertExists()
        composeRule.onNodeWithText("Frost Glass").assertIsDisplayed()
        composeRule.onNodeWithText("MUSE · Emerald").assertIsDisplayed()
        composeRule.onNodeWithText("时长 3:05 · 来源：本地记录（本机元数据）").assertIsDisplayed()
        composeRule.onNodeWithText("Emerald Echo").assertIsDisplayed()
        composeRule.onNodeWithText("来源：平台标识 provider-a（本地快照，未同步）").assertIsDisplayed()

        composeRule.onNodeWithTag(favoriteRemoveTestTag(2L)).performClick()

        assertEquals(2L, removedId)
    }

    @Test
    fun pendingState_disablesDeleteAction() {
        val tracks = listOf(
            FavoriteTrack(
                favoriteId = 3L,
                source = FavoriteSource.Local("local-entry-003"),
                title = "Pending Track",
                artist = "MUSE",
                favoritedAtEpochMs = 1_700_000_002_000L,
            ),
        )
        setContent(uiState = FavoritesUiState.Success(tracks = tracks, isPending = true))

        composeRule.onNodeWithTag(FAVORITES_PENDING_TEST_TAG).assertExists()
        composeRule.onNodeWithTag(favoriteRemoveTestTag(3L)).assertIsNotEnabled()
    }

    @Test
    fun errorState_showsErrorAndTriggersRetry() {
        var retried = false
        setContent(
            uiState = FavoritesUiState.Error(DomainError.Unavailable("磁盘读取失败")),
            onRetry = { retried = true },
        )

        composeRule.onNodeWithTag(FAVORITES_ERROR_TEST_TAG).assertExists()
        composeRule.onNodeWithText("读取本地收藏失败").assertIsDisplayed()
        composeRule.onNodeWithText("磁盘读取失败").assertIsDisplayed()

        composeRule.onNodeWithTag(FAVORITES_RETRY_TEST_TAG).performClick()

        assertTrue(retried)
    }

    @Test
    fun manualEntryAction_invokesCallback() {
        var opened = false
        setContent(
            uiState = FavoritesUiState.Success(tracks = emptyList()),
            onOpenLocalEntry = { opened = true },
        )

        composeRule.onNodeWithTag(FAVORITES_MANUAL_ENTRY_TEST_TAG).performClick()

        assertTrue(opened)
    }

    @Test
    fun backAction_invokesCallback() {
        var backed = false
        setContent(
            uiState = FavoritesUiState.Success(tracks = emptyList()),
            onBack = { backed = true },
        )

        composeRule.onNodeWithText("返回首页").performClick()

        assertTrue(backed)
    }
}
