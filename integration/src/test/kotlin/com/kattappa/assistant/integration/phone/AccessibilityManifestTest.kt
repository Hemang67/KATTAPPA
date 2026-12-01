package com.kattappa.assistant.integration.phone

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/** The service only presses Android's own buttons: it must never be able to read the screen. */
class AccessibilityManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val service = manifest.substringAfter(".phone.KattappaAccessibilityService", missingDelimiterValue = "").substringBefore("</service>")
    private val config = File("src/main/res/xml/accessibility_service_config.xml").readText()

    @Test fun isDeclaredAsAnAccessibilityService() {
        assertThat(service).contains("android:permission=\"android.permission.BIND_ACCESSIBILITY_SERVICE\"")
        assertThat(service).contains("android.accessibilityservice.AccessibilityService")
        assertThat(service).contains("android:exported=\"true\"")
        assertThat(service).contains("@xml/accessibility_service_config")
    }

    @Test fun cannotReadTheScreen_orPerformGestures() {
        assertThat(config).contains("android:canRetrieveWindowContent=\"false\"")
        assertThat(config).contains("android:canPerformGestures=\"false\"")
        assertThat(config).doesNotContain("flagRetrieveInteractiveWindows")
        assertThat(config).doesNotContain("flagReportViewIds")
    }

    @Test fun listensToNoEvents() {
        assertThat(config).doesNotContain("accessibilityEventTypes=\"typeAllMask\"")
        assertThat(config).doesNotContain("typeViewTextChanged")
        assertThat(config).doesNotContain("typeWindowContentChanged")
    }

    @Test fun hasADescription_thatSaysWhatItDoes() {
        assertThat(config).contains("@string/accessibility_description")
        val strings = File("src/main/res/values/strings.xml").readText()
        assertThat(strings).contains("accessibility_description")
        assertThat(strings).contains("cannot read")
    }

    @Test fun theClassNameMatchesTheConstant() {
        assertThat(ACCESSIBILITY_SERVICE_CLASS).isEqualTo("com.kattappa.assistant.integration.phone.KattappaAccessibilityService")
    }
}
