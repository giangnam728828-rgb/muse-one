package com.giangnam728828.museone.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.giangnam728828.museone.coreui.component.CrystalFrostBackground
import com.giangnam728828.museone.coreui.theme.MuseTheme
import com.giangnam728828.museone.ui.navigation.MuseNavHost

/**
 * 应用根组合：主题、背景与导航在此装配，页面与业务逻辑不放入 MainActivity。
 */
@Composable
fun MuseOneApp() {
    MuseTheme {
        CrystalFrostBackground {
            MuseNavHost(modifier = Modifier.fillMaxSize())
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MuseOneAppPreview() {
    MuseOneApp()
}
