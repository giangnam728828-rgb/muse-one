package com.giangnam728828.museone

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.theme.MuseTheme
import com.giangnam728828.museone.ui.home.HomeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MuseThemeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lightAndDarkThemes_renderHomeWithoutError() {
        var darkTheme by mutableStateOf(false)

        composeRule.setContent {
            MuseTheme(darkTheme = darkTheme) {
                CrystalFrostBackground {
                    HomeScreen(onOpenFavorites = {}, onOpenLocalAudio = {}, onOpenReserved = {})
                }
            }
        }

        composeRule.onNodeWithText("MUSE ONE").assertIsDisplayed()

        composeRule.runOnIdle { darkTheme = true }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("应用基础架构已就绪").assertIsDisplayed()
    }
}
