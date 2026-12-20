package com.yash.caller.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yash.caller.ui.screens.BlockedCallsScreen
import com.yash.caller.ui.screens.DashboardScreen
import com.yash.caller.ui.screens.LockScreen
import com.yash.caller.ui.screens.OnboardingScreen
import com.yash.caller.ui.screens.SettingsScreen
import com.yash.caller.ui.theme.CallerColors

object Routes {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val ACTIVITY = "activity"
    const val SETTINGS = "settings"
}

/** Root composable: observes lifecycle to re-check the screening role / permission state on every resume. */
@Composable
fun CallerRoot(viewModel: CallerViewModel, onRequestBiometric: () -> Unit = {}) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshSystemStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!ui.loaded) {
        // Splash screen is still covering this frame.
        Box(Modifier.fillMaxSize().background(CallerColors.Background))
        return
    }

    // The app lock gates everything: dashboard recent activity, blocked-call history and settings.
    if (ui.lock.locked) {
        LockScreen(
            state = ui.lock,
            onSubmitPin = viewModel::submitPin,
            onBiometricClick = onRequestBiometric,
        )
        return
    }

    val navController = rememberNavController()
    val startDestination = remember { if (ui.settings.activated) Routes.DASHBOARD else Routes.ONBOARDING }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 } },
        exitTransition = { fadeOut(tween(150)) },
        popEnterTransition = { fadeIn(tween(200)) },
        popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 14 } },
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(ui = ui, viewModel = viewModel)
        }
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                ui = ui,
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                onOpenActivity = { navController.navigate(Routes.ACTIVITY) { launchSingleTop = true } },
            )
        }
        composable(Routes.ACTIVITY) {
            BlockedCallsScreen(ui = ui, onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(ui = ui, viewModel = viewModel, onBack = { navController.popBackStack() })
        }
    }

    // Setup finished: leave onboarding and never come back to it.
    LaunchedEffect(ui.settings.activated) {
        if (ui.settings.activated && navController.currentDestination?.route == Routes.ONBOARDING) {
            navController.navigate(Routes.DASHBOARD) {
                popUpTo(Routes.ONBOARDING) { inclusive = true }
            }
        }
    }
}
