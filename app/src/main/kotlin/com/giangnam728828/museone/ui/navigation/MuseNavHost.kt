package com.giangnam728828.museone.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.giangnam728828.museone.ui.home.HomeScreen
import com.giangnam728828.museone.ui.reserved.ReservedScreen

@Composable
fun MuseNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = MuseDestination.START_ROUTE,
        modifier = modifier,
    ) {
        composable(MuseDestination.ROUTE_HOME) {
            HomeScreen(
                onOpenReserved = { navController.navigate(MuseDestination.ROUTE_RESERVED) },
            )
        }
        composable(MuseDestination.ROUTE_RESERVED) {
            ReservedScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
