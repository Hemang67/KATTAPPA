package com.kattappa.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NavigationPolicyTest {
    @Test fun start_firstRun_isOnboarding() = assertThat(startDestination(onboardingCompleted = false)).isEqualTo(Onboarding)
    @Test fun start_afterSetup_isHome() = assertThat(startDestination(onboardingCompleted = true)).isEqualTo(Home)

    @Test fun homeButton_inSettings_popsToHome() = assertThat(onHomeIntent(Settings)).isEqualTo(HomeIntentAction.PopToHome)
    @Test fun homeButton_inLicenses_popsToHome() = assertThat(onHomeIntent(Licenses)).isEqualTo(HomeIntentAction.PopToHome)
    @Test fun homeButton_inNames_popsToHome() = assertThat(onHomeIntent(Names)).isEqualTo(HomeIntentAction.PopToHome)
    @Test fun homeButton_inPhraseTest_popsToHome() = assertThat(onHomeIntent(PhraseTest)).isEqualTo(HomeIntentAction.PopToHome)
    @Test fun homeButton_onHome_doesNothing() = assertThat(onHomeIntent(Home)).isEqualTo(HomeIntentAction.None)
    @Test fun homeButton_duringSetup_keepsSetup() = assertThat(onHomeIntent(Onboarding)).isEqualTo(HomeIntentAction.None)
    @Test fun homeButton_unknownRoute_doesNothing() = assertThat(onHomeIntent(null)).isEqualTo(HomeIntentAction.None)
    @Test fun homeButton_inTheAppDrawer_popsToHome() = assertThat(onHomeIntent(AppDrawer)).isEqualTo(HomeIntentAction.PopToHome)
    @Test fun homeButton_inTheHomeScreenPage_popsToHome() = assertThat(onHomeIntent(HomeScreenSettings)).isEqualTo(HomeIntentAction.PopToHome)
    @Test fun homeButton_inTheLockScreenPage_popsToHome() = assertThat(onHomeIntent(LockScreenSettings)).isEqualTo(HomeIntentAction.PopToHome)
}
