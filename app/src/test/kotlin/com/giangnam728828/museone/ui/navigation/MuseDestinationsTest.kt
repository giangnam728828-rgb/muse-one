package com.giangnam728828.museone.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuseDestinationsTest {

    @Test
    fun startRoute_isHome() {
        assertEquals("home", MuseDestination.START_ROUTE)
        assertEquals(MuseDestination.Home.route, MuseDestination.START_ROUTE)
    }

    @Test
    fun routes_areNonBlankAndUnique() {
        val routes = listOf(
            MuseDestination.Home.route,
            MuseDestination.Favorites.route,
            MuseDestination.LocalTrackEntry.route,
            MuseDestination.LocalAudioLibrary.route,
            MuseDestination.Reserved.route,
        )
        assertTrue(routes.all { it.isNotBlank() })
        assertEquals(routes.size, routes.toSet().size)
    }
}
