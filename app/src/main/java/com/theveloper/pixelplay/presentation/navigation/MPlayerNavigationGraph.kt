package com.theveloper.pixelplay.presentation.navigation

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.theveloper.pixelplay.presentation.components.ScreenWrapper
import com.theveloper.pixelplay.presentation.netease.dashboard.NeteaseDashboardScreen
import com.theveloper.pixelplay.presentation.plugin.AudioSourcePluginScreen
import com.theveloper.pixelplay.presentation.qqmusic.dashboard.QqMusicDashboardScreen
import com.theveloper.pixelplay.presentation.screens.AccountsScreen
import com.theveloper.pixelplay.presentation.screens.DownloadManagerScreen
import com.theveloper.pixelplay.presentation.screens.OnlineBrowseScreen
import com.theveloper.pixelplay.presentation.screens.OnlineCategoryPlaylistsScreen
import com.theveloper.pixelplay.presentation.screens.OnlineCollectionScreen
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel

/**
 * Registers MPlayer-exclusive navigation destinations decoupled from upstream [AppNavigation].
 */
@OptIn(UnstableApi::class)
internal fun NavGraphBuilder.mplayerNavigationGraph(
    playerViewModel: PlayerViewModel,
    navController: NavHostController,
    paddingValues: PaddingValues
) {
    composable(
        Screen.OnlineLibrary.route,
        enterTransition = {
            mainRootEnterTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = enterTransition()
            )
        },
        exitTransition = {
            mainRootExitTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = exitTransition()
            )
        },
        popEnterTransition = {
            mainRootEnterTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = popEnterTransition()
            )
        },
        popExitTransition = {
            mainRootExitTransition(
                fromRoute = initialState.destination.route,
                toRoute = targetState.destination.route,
                fallback = popExitTransition()
            )
        },
    ) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            OnlineBrowseScreen(
                navController = navController,
                paddingValues = paddingValues,
                playerViewModel = playerViewModel
            )
        }
    }

    composable(
        route = Screen.OnlineCategoryPlaylists.route,
        arguments = listOf(
            navArgument("platform") { type = NavType.StringType },
            navArgument("categoryKey") { type = NavType.StringType },
            navArgument("title") { type = NavType.StringType; defaultValue = "" },
            navArgument("subtitle") { type = NavType.StringType; defaultValue = "" }
        )
    ) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            OnlineCategoryPlaylistsScreen(navController = navController, playerViewModel = playerViewModel)
        }
    }

    composable(
        route = Screen.OnlineCollection.route,
        arguments = listOf(
            navArgument("kind") { type = NavType.StringType },
            navArgument("platform") { type = NavType.StringType },
            navArgument("id") { type = NavType.StringType },
            navArgument("title") { type = NavType.StringType; defaultValue = "" },
            navArgument("coverUrl") { type = NavType.StringType; nullable = true; defaultValue = null }
        )
    ) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            OnlineCollectionScreen(navController = navController, playerViewModel = playerViewModel)
        }
    }

    composable(Screen.Accounts.route) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            AccountsScreen(
                onBackClick = { navController.popBackStack() },
                onOpenNeteaseDashboard = {
                    navController.navigateSafely(Screen.NeteaseDashboard.route)
                },
                onOpenQqMusicDashboard = {
                    navController.navigateSafely(Screen.QqMusicDashboard.route)
                }
            )
        }
    }

    composable(Screen.AudioSourcePlugins.route) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            AudioSourcePluginScreen(
                onBack = { navController.popBackStack() },
                onMessage = playerViewModel::sendToast
            )
        }
    }

    composable(Screen.Downloads.route) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            DownloadManagerScreen(
                onBackClick = { navController.popBackStack() }
            )
        }
    }

    composable(Screen.NeteaseDashboard.route) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            NeteaseDashboardScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }

    composable(Screen.QqMusicDashboard.route) {
        ScreenWrapper(navController = navController, playerViewModel = playerViewModel, animatedVisibilityScope = this) {
            QqMusicDashboardScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
