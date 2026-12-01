package com.kattappa.assistant

import kotlinx.serialization.Serializable

@Serializable data object Onboarding
@Serializable data object Home
@Serializable data object Settings
@Serializable data object Licenses
@Serializable data object Names
@Serializable data object PhraseTest
@Serializable data object AppDrawer
@Serializable data object HomeScreenSettings
@Serializable data object LockScreenSettings

/** First screen: setup until it has been completed once, then Home. */
fun startDestination(onboardingCompleted: Boolean): Any = if (onboardingCompleted) Home else Onboarding

enum class HomeIntentAction { PopToHome, None }

/** Pressing the Home button inside KATTAPPA returns to the core, except during first-run setup. */
fun onHomeIntent(currentRoute: Any?): HomeIntentAction = when (currentRoute) {
    Settings, Licenses, PhraseTest, Names, AppDrawer, HomeScreenSettings, LockScreenSettings -> HomeIntentAction.PopToHome
    else -> HomeIntentAction.None
}
