package com.kattappa.assistant

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.kattappa.assistant.feature.launcher.AppDrawerRoute
import com.kattappa.assistant.feature.settings.HomeScreenSettingsRoute
import com.kattappa.assistant.feature.settings.LockScreenSettingsRoute
import com.kattappa.assistant.feature.launcher.HomeRoute
import com.kattappa.assistant.feature.onboarding.OnboardingRoute
import com.kattappa.assistant.feature.settings.LicensesRoute
import com.kattappa.assistant.feature.settings.NamesRoute
import com.kattappa.assistant.feature.settings.SettingsRoute
import com.kattappa.assistant.feature.settings.phrasetest.PhraseTestRoute

const val SETTINGS_DEEP_LINK = "kattappa://settings"

@Composable
fun KattappaNavHost(navController: NavHostController, startDestination: Any) {
    NavHost(navController = navController, startDestination = startDestination) {
        composable<Onboarding> {
            OnboardingRoute(onFinished = {
                navController.navigate(Home) { popUpTo<Onboarding> { inclusive = true } }
            })
        }
        composable<Home> {
            // A launcher has nowhere to go back to: Back on the home screen does nothing.
            BackHandler {}
            HomeRoute(
                onOpenSettings = { navController.navigate(Settings) { launchSingleTop = true } },
                onOpenDrawer = { navController.navigate(AppDrawer) { launchSingleTop = true } },
            )
        }
        composable<Settings>(deepLinks = listOf(navDeepLink<Settings>(basePath = SETTINGS_DEEP_LINK))) {
            SettingsRoute(
                onBack = { navController.popBackStack() },
                onOpenLicenses = { navController.navigate(Licenses) { launchSingleTop = true } },
                onOpenNames = { navController.navigate(Names) { launchSingleTop = true } },
                onOpenPhraseTest = { navController.navigate(PhraseTest) { launchSingleTop = true } },
                onOpenHomeScreen = { navController.navigate(HomeScreenSettings) { launchSingleTop = true } },
                onOpenLockScreen = { navController.navigate(LockScreenSettings) { launchSingleTop = true } },
            )
        }
        composable<HomeScreenSettings> { entry ->
            // The pages share Settings' view model, so a choice made here is the same state Settings shows.
            val settingsEntry = androidx.compose.runtime.remember(entry) { navController.getBackStackEntry<Settings>() }
            HomeScreenSettingsRoute(onBack = { navController.popBackStack() }, viewModel = hiltViewModel(settingsEntry))
        }
        composable<LockScreenSettings> { entry ->
            val settingsEntry = androidx.compose.runtime.remember(entry) { navController.getBackStackEntry<Settings>() }
            LockScreenSettingsRoute(onBack = { navController.popBackStack() }, viewModel = hiltViewModel(settingsEntry))
        }
        composable<AppDrawer> {
            AppDrawerRoute(onOpenSettings = { navController.navigate(Settings) { launchSingleTop = true } })
        }
        composable<Names> {
            NamesRoute(onBack = { navController.popBackStack() })
        }
        composable<Licenses> {
            LicensesRoute(onBack = { navController.popBackStack() })
        }
        composable<PhraseTest> {
            PhraseTestRoute(onBack = { navController.popBackStack() })
        }
    }
}

/** Maps the current destination back to its route object for [onHomeIntent]. */
fun routeOf(destination: NavDestination?): Any? = when {
    destination == null -> null
    destination.hasRoute<Onboarding>() -> Onboarding
    destination.hasRoute<Home>() -> Home
    destination.hasRoute<Settings>() -> Settings
    destination.hasRoute<Licenses>() -> Licenses
    destination.hasRoute<Names>() -> Names
    destination.hasRoute<PhraseTest>() -> PhraseTest
    destination.hasRoute<AppDrawer>() -> AppDrawer
    else -> null
}
