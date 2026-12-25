package com.crease.reader.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.crease.reader.ui.bookshelf.BookshelfScreen
import com.crease.reader.ui.reader.ReaderScreen
import com.crease.reader.ui.settings.SettingsScreen

/**
 * Top-level navigation host routing between Bookshelf, Reader, and Settings.
 */
@Composable
fun CreaseNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    deepLinkBookId: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    LaunchedEffect(deepLinkBookId) {
        val targetBookId = deepLinkBookId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        navController.navigate(CreaseDestination.Reader(bookId = targetBookId)) {
            popUpTo<CreaseDestination.Bookshelf> {
                inclusive = false
            }
            launchSingleTop = true
        }
        onDeepLinkConsumed()
    }
    NavHost(
        navController = navController,
        startDestination = CreaseDestination.Bookshelf,
        modifier = modifier,
        enterTransition = {
            fadeIn(animationSpec = tween(220)) +
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(220),
                    initialOffset = { it / 12 }
                )
        },
        exitTransition = {
            fadeOut(animationSpec = tween(180))
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(220))
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(180)) +
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(200),
                    targetOffset = { it / 12 }
                )
        }
    ) {
        composable<CreaseDestination.Bookshelf> {
            BookshelfScreen(
                onOpenSettings = {
                    navController.navigate(CreaseDestination.Settings)
                },
                onOpenBook = { bookId ->
                    navController.navigate(CreaseDestination.Reader(bookId = bookId))
                }
            )
        }

        composable<CreaseDestination.Reader> { backStackEntry ->
            val route = backStackEntry.toRoute<CreaseDestination.Reader>()
            ReaderScreen(
                bookId = route.bookId,
                onNavigateBack = { navController.navigateUp() }
            )
        }

        composable<CreaseDestination.Settings> {
            SettingsScreen(
                onNavigateBack = { navController.navigateUp() }
            )
        }
    }
}
