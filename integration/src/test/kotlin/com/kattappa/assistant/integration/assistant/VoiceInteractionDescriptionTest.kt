package com.kattappa.assistant.integration.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.integration.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Choosing an app as the digital assistant can make Android adopt the recognition service that app names as the
 * phone's default speech recogniser. KATTAPPA must never name one: its own listening, and every other app's,
 * would then depend on it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceInteractionDescriptionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun attributes(): Map<String, String> {
        val parser = context.resources.getXml(R.xml.voice_interaction_service)
        while (parser.next() != org.xmlpull.v1.XmlPullParser.START_TAG) Unit
        return (0 until parser.attributeCount).associate { parser.getAttributeName(it) to parser.getAttributeValue(it) }
    }

    @Test fun namesTheSessionService_andSupportsAssist() {
        val a = attributes()
        assertThat(a["sessionService"]).isEqualTo("com.kattappa.assistant.integration.assistant.KattappaSessionService")
        assertThat(a["supportsAssist"]).isEqualTo("true")
    }

    @Test fun doesNotNameARecognitionService() {
        assertThat(attributes().keys).doesNotContain("recognitionService")
    }

    @Test fun noRecognitionServiceIsDeclaredInThePackage() {
        val services = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SERVICES).services.orEmpty()
        assertThat(services.map { it.name }.none { it.endsWith("RecognitionStub") }).isTrue()
    }
}
