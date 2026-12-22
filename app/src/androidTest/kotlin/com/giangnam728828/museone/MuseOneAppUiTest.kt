package com.giangnam728828.museone

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.ui.favorites.FAVORITES_SCREEN_TEST_TAG
import com.giangnam728828.museone.ui.favorites.LOCAL_TRACK_ENTRY_SCREEN_TEST_TAG
import com.giangnam728828.museone.ui.home.HOME_SCREEN_TEST_TAG
import com.giangnam728828.museone.ui.localaudio.LOCAL_AUDIO_SCREEN_TEST_TAG
import com.giangnam728828.museone.ui.reserved.RESERVED_SCREEN_TEST_TAG
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MuseOneAppUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreen_rendersCoreContent() {
        composeRule.onNodeWithTag(HOME_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithText("MUSE ONE").assertIsDisplayed()
        composeRule.onNodeWithText("应用基础架构已就绪").assertIsDisplayed()
    }

    @Test
    fun navigation_toReservedScreen_andBack_works() {
        composeRule.onNodeWithText("查看架构预留页").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(RESERVED_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithText("功能模块预留").assertIsDisplayed()

        composeRule.onNodeWithText("返回首页").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(HOME_SCREEN_TEST_TAG).assertExists()
    }

    @Test
    fun navigation_toFavoritesScreen_andBack_works() {
        composeRule.onNodeWithText("查看本地收藏").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(FAVORITES_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithText("本地收藏").assertIsDisplayed()

        composeRule.onNodeWithText("返回首页").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(HOME_SCREEN_TEST_TAG).assertExists()
    }

    @Test
    fun navigation_favoritesToLocalTrackEntry_andBack_works() {
        composeRule.onNodeWithText("查看本地收藏").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAVORITES_SCREEN_TEST_TAG).assertExists()

        composeRule.onNodeWithText("手动录入").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(LOCAL_TRACK_ENTRY_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithText("手动录入本地曲目").assertIsDisplayed()

        composeRule.onNodeWithText("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAVORITES_SCREEN_TEST_TAG).assertExists()
    }

    @Test
    fun navigation_homeToLocalAudioLibrary_andBack_works() {
        composeRule.onNodeWithText("本地音频库").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(LOCAL_AUDIO_SCREEN_TEST_TAG).assertExists()
        composeRule.onNodeWithText("导入本地音频").assertIsDisplayed()

        composeRule.onNodeWithText("返回首页").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(HOME_SCREEN_TEST_TAG).assertExists()
    }
}
