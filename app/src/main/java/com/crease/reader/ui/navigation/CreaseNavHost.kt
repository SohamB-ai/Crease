package com.crease.reader.ui.navigation

import android.app.Activity
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.crease.reader.ui.bookshelf.BookshelfScreen
import com.crease.reader.ui.guide.GuideScreen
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
    val view = LocalView.current
    val isSystemDark = isSystemInDarkTheme()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val isReaderRoute = currentBackStackEntry?.destination?.hasRoute<CreaseDestination.Reader>() == true

    LaunchedEffect(isReaderRoute, isSystemDark, view) {
        if (!isReaderRoute && !view.isInEditMode) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isSystemDark
            controller.isAppearanceLightNavigationBars = !isSystemDark
        }
    }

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
                onOpenGuide = {
                    navController.navigate(CreaseDestination.Guide)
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
                onNavigateBack = { navController.navigateUp() },
                onOpenGuide = {
                    navController.navigate(CreaseDestination.Guide)
                }
            )
        }

        composable<CreaseDestination.Settings> {
            SettingsScreen(
                onNavigateBack = { navController.navigateUp() },
                onOpenGuide = {
                    navController.navigate(CreaseDestination.Guide)
                }
            )
        }

        composable<CreaseDestination.Guide> {
            GuideScreen(
                onNavigateBack = { navController.navigateUp() }
            )
        }
    }
}
