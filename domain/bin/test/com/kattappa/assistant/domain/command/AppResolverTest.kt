package com.kattappa.assistant.domain.command

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.testing.FakeAliasStore
import com.kattappa.assistant.core.testing.FakeAppCatalog
import com.kattappa.assistant.domain.text.Icu4jTransliterator
import com.kattappa.assistant.domain.text.NameMatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AppResolverTest {
    private val whatsapp = AppEntry("WhatsApp", "com.whatsapp", "com.whatsapp.Main")
    private val youtube = AppEntry("YouTube", "com.google.android.youtube", "yt.Main")
    private val youtubeMusic = AppEntry("YouTube Music", "com.google.android.apps.youtube.music", "ytm.Main")
    private val camera = AppEntry("Camera", "com.google.android.GoogleCamera", "cam.Main")
    private val dialer = AppEntry("Phone", "com.google.android.dialer", "dial.Main")
    private val messagesA = AppEntry("Messages", "com.google.android.apps.messaging", "msgA.Main")
    private val messagesB = AppEntry("Messages", "com.samsung.android.messaging", "msgB.Main")
    private val gallery = AppEntry("Gallery", "com.google.android.gallery", "gal.Main")
    private val matcher = NameMatcher(Icu4jTransliterator)

    private fun resolver(
        apps: List<AppEntry> = listOf(whatsapp, youtube, youtubeMusic, camera, dialer, gallery),
        defaults: Map<DefaultAppKind, String> = emptyMap(),
        aliases: FakeAliasStore = FakeAliasStore(),
    ) = AppResolver(FakeAppCatalog(apps, defaults), aliases, matcher)

    @Test fun exactLabel_launchesDirectly() = runTest {
        assertThat(resolver().resolve("WhatsApp")).isEqualTo(AppResolution.Found(whatsapp))
    }

    @Test fun devanagariSpelling_isExact() = runTest {
        assertThat(resolver().resolve("व्हाट्सएप")).isEqualTo(AppResolution.Found(whatsapp))
    }

    @Test fun gujaratiSpelling_isExact() = runTest {
        assertThat(resolver().resolve("વોટ્સએપ")).isEqualTo(AppResolution.Found(whatsapp))
    }

    @Test fun samePhoneticKey_isExact() = runTest {
        // "watsap" sounds exactly like "WhatsApp" (same phonetic key), so it is not a guess.
        assertThat(resolver().resolve("watsap")).isEqualTo(AppResolution.Found(whatsapp))
    }

    @Test fun youtube_isNotYoutubeMusic() = runTest {
        assertThat(resolver().resolve("youtube")).isEqualTo(AppResolution.Found(youtube))
        assertThat(resolver().resolve("youtube music")).isEqualTo(AppResolution.Found(youtubeMusic))
    }

    @Test fun synonymCall_suggestsPhone() = runTest {
        assertThat(resolver().resolve("call")).isEqualTo(AppResolution.Suggest("call", dialer))
    }

    @Test fun devanagariSynonym_suggestsPhone() = runTest {
        assertThat(resolver().resolve("कॉल")).isEqualTo(AppResolution.Suggest("कॉल", dialer))
    }

    @Test fun synonymPhotos_suggestsGallery() = runTest {
        assertThat(resolver().resolve("photos")).isEqualTo(AppResolution.Suggest("photos", gallery))
    }

    @Test fun mishearing_isOnlyASuggestion() = runTest {
        assertThat(resolver().resolve("whatsup")).isEqualTo(AppResolution.Suggest("whatsup", whatsapp))
    }

    @Test fun twoAppsWithTheSameLabel_askWhichOne() = runTest {
        val r = resolver(apps = listOf(messagesA, messagesB, camera))
        assertThat(r.resolve("messages")).isEqualTo(AppResolution.Choose(listOf(messagesA, messagesB)))
    }

    @Test fun twoAppsWithTheSameLabel_butOneIsTheDefaultSmsApp_usesIt() = runTest {
        val r = resolver(apps = listOf(messagesA, messagesB), defaults = mapOf(DefaultAppKind.Messages to messagesB.packageName))
        assertThat(r.resolve("messages")).isEqualTo(AppResolution.Found(messagesB))
    }

    @Test fun phoneMeansTheDefaultDialer_evenWithADifferentLabel() = runTest {
        val dialerByGoogle = dialer.copy(label = "Phone by Google")
        val r = resolver(apps = listOf(dialerByGoogle, camera), defaults = mapOf(DefaultAppKind.Phone to dialer.packageName))
        assertThat(r.resolve("phone")).isEqualTo(AppResolution.Found(dialerByGoogle))
    }

    @Test fun cameraMeansTheDefaultCamera() = runTest {
        val otherCamera = AppEntry("Camera", "com.other.camera", "other.Main")
        val r = resolver(apps = listOf(otherCamera, camera), defaults = mapOf(DefaultAppKind.Camera to camera.packageName))
        assertThat(r.resolve("camera")).isEqualTo(AppResolution.Found(camera))
    }

    @Test fun userAlias_wins() = runTest {
        val aliases = FakeAliasStore(apps = listOf(AppAlias("papa ka phone", dialer.packageName, "Phone")))
        assertThat(resolver(aliases = aliases).resolve("Papa Ka Phone")).isEqualTo(AppResolution.Found(dialer))
    }

    @Test fun aliasForAnUninstalledApp_isIgnored() = runTest {
        val aliases = FakeAliasStore(apps = listOf(AppAlias("music", "com.gone.app", "Gone")))
        assertThat(resolver(aliases = aliases).resolve("music")).isEqualTo(AppResolution.NotFound("music"))
    }

    @Test fun unknownName_isNotFound() = runTest {
        assertThat(resolver().resolve("xyz")).isEqualTo(AppResolution.NotFound("xyz"))
    }

    @Test fun blank_isNotFound() = runTest {
        assertThat(resolver().resolve("  ")).isEqualTo(AppResolution.NotFound(""))
    }

    @Test fun twoEquallyCloseGuesses_areOffered_notPicked() = runTest {
        val a = AppEntry("Note Pad", "com.a", "a.Main")
        val b = AppEntry("Note Pat", "com.b", "b.Main")
        val result = resolver(apps = listOf(a, b)).resolve("note pak")
        assertThat(result).isInstanceOf(AppResolution.Choose::class.java)
        assertThat((result as AppResolution.Choose).options).containsExactly(a, b)
    }
}
