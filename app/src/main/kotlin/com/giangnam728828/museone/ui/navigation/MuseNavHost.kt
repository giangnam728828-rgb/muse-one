package com.giangnam728828.museone.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.giangnam728828.museone.MuseOneApplication
import com.giangnam728828.museone.ui.favorites.FavoritesRoute
import com.giangnam728828.museone.ui.favorites.FavoritesViewModel
import com.giangnam728828.museone.ui.favorites.FavoritesViewModelFactory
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
                onOpenFavorites = { navController.navigate(MuseDestination.ROUTE_FAVORITES) },
                onOpenReserved = { navController.navigate(MuseDestination.ROUTE_RESERVED) },
            )
        }
        composable(MuseDestination.ROUTE_FAVORITES) {
            val application = LocalContext.current.applicationContext as MuseOneApplication
            val container = application.container
            val factory = remember(container) {
                FavoritesViewModelFactory(
                    addFavoriteUseCase = container.addFavoriteUseCase,
                    removeFavoriteUseCase = container.removeFavoriteUseCase,
                    observeFavoritesUseCase = container.observeFavoritesUseCase,
                )
            }
            val favoritesViewModel: FavoritesViewModel = viewModel(factory = factory)
            FavoritesRoute(
                viewModel = favoritesViewModel,
                onBack = { navController.popBackStack() },
            )
        }
        composable(MuseDestination.ROUTE_RESERVED) {
            ReservedScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
