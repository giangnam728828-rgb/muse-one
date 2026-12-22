package com.giangnam728828.museone.ui.navigation

/**
 * 导航目的地定义。新增页面时在此登记路由，不将导航控制器放入 core-ui。
 */
sealed class MuseDestination(val route: String) {
    data object Home : MuseDestination(ROUTE_HOME)
    data object Favorites : MuseDestination(ROUTE_FAVORITES)
    data object LocalTrackEntry : MuseDestination(ROUTE_LOCAL_TRACK_ENTRY)
    data object LocalAudioLibrary : MuseDestination(ROUTE_LOCAL_AUDIO_LIBRARY)
    data object Reserved : MuseDestination(ROUTE_RESERVED)

    companion object {
        const val ROUTE_HOME = "home"
        const val ROUTE_FAVORITES = "favorites"
        const val ROUTE_LOCAL_TRACK_ENTRY = "local_track_entry"
        const val ROUTE_LOCAL_AUDIO_LIBRARY = "local_audio_library"
        const val ROUTE_RESERVED = "reserved"
        const val START_ROUTE: String = ROUTE_HOME
    }
}
