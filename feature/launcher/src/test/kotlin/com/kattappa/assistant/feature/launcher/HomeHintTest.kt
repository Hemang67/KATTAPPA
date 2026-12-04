package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.integration.system.SystemStatus
import org.junit.Test

/** The one place the phone's set-up is judged: Home turns the core amber for it, Settings names it. */
class HomeHintTest {
    private val allGood = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)

    @Test fun status_notTheHomeApp_isNotAProblem() =
        assertThat(statusLine(allGood.copy(isDefaultHome = false))).isEqualTo(StatusLine(warning = false, fix = null))

    @Test fun status_notTheHomeApp_doesNotHideAMissingMicrophone() =
        assertThat(statusLine(allGood.copy(isDefaultHome = false, microphoneGranted = false)))
            .isEqualTo(StatusLine(warning = true, fix = StatusFix.Microphone))

    @Test fun status_noMicrophone() =
        assertThat(statusLine(allGood.copy(microphoneGranted = false)))
            .isEqualTo(StatusLine(warning = true, fix = StatusFix.Microphone))

    @Test fun status_allGood() =
        assertThat(statusLine(allGood)).isEqualTo(StatusLine(warning = false, fix = null))
}
