package com.kattappa.assistant.core.data

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.WeatherPlace
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test

/** The rules every [SettingsRepository] follows for the opt-in assistant features. */
abstract class FeatureSettingsContract {
    /** Runs [block] against a fresh repository. */
    abstract suspend fun <T> withRepo(block: suspend (SettingsRepository) -> T): T

    private suspend fun SettingsRepository.now() = settings.first()

    @Test fun featuresDefaultOff() = runTest {
        withRepo { repo ->
            val s = repo.now()
            assertThat(listOf(s.weatherOn, s.calendarOn, s.briefingOn, s.notificationsOn, s.powerButtonOn)).containsExactly(false, false, false, false, false)
            assertThat(s.weatherPlace).isNull()
            assertThat(s.briefingMinutes).isEqualTo(480)
            assertThat(s.briefingSpeak).isFalse()
            assertThat(s.lastBriefingDay).isNull()
            assertThat(s.briefingSources).containsExactly("Weather", "Calendar", "Notifications")
        }
    }

    @Test fun setFeatureOn_persists_each_independently() = runTest {
        withRepo { repo ->
            repo.setFeatureOn("Weather", true)
            val on = repo.now()
            assertThat(on.weatherOn).isTrue()
            assertThat(listOf(on.calendarOn, on.briefingOn, on.notificationsOn, on.powerButtonOn)).containsExactly(false, false, false, false)
            repo.setFeatureOn("Weather", false)
            assertThat(repo.now().weatherOn).isFalse()
            for (name in listOf("Calendar", "Briefing", "Notifications", "PowerButton")) repo.setFeatureOn(name, true)
            val all = repo.now()
            assertThat(listOf(all.calendarOn, all.briefingOn, all.notificationsOn, all.powerButtonOn)).containsExactly(true, true, true, true)
            assertThat(all.weatherOn).isFalse()
        }
    }

    @Test fun setFeatureOn_unknownName_throws() = runTest {
        withRepo { repo -> assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { repo.setFeatureOn("Teleport", true) } } }
    }

    @Test fun weatherPlace_roundTrips_andClears() = runTest {
        withRepo { repo ->
            repo.setWeatherPlace(WeatherPlace("Ahmedabad", 23.02, 72.57))
            assertThat(repo.now().weatherPlace).isEqualTo(WeatherPlace("Ahmedabad", 23.02, 72.57))
            repo.setWeatherPlace(null)
            assertThat(repo.now().weatherPlace).isNull()
        }
    }

    @Test fun briefingMinutes_isClampedTo_0_1439() = runTest {
        withRepo { repo ->
            repo.setBriefingMinutes(-5)
            assertThat(repo.now().briefingMinutes).isEqualTo(0)
            repo.setBriefingMinutes(2000)
            assertThat(repo.now().briefingMinutes).isEqualTo(1439)
            repo.setBriefingMinutes(615)
            assertThat(repo.now().briefingMinutes).isEqualTo(615)
        }
    }

    @Test fun briefingSources_speak_andLastDay_roundTrip() = runTest {
        withRepo { repo ->
            repo.setBriefingSources(setOf("Weather"))
            repo.setBriefingSpeak(true)
            repo.setLastBriefingDay("2026-11-28")
            val s = repo.now()
            assertThat(s.briefingSources).containsExactly("Weather")
            assertThat(s.briefingSpeak).isTrue()
            assertThat(s.lastBriefingDay).isEqualTo("2026-11-28")
            repo.setBriefingSources(emptySet())
            repo.setLastBriefingDay(null)
            assertThat(repo.now().briefingSources).isEmpty()
            assertThat(repo.now().lastBriefingDay).isNull()
        }
    }

    // ---- wake word

    @Test fun wakeWordDefaultsOff_withTheTwoPhrases_andMediumSensitivity() = runTest {
        withRepo { repo ->
            val s = repo.now()
            assertThat(s.wakeWordOn).isFalse()
            assertThat(s.wakeWordPhrases).containsExactly("HEY KATTAPPA", "KATTAPPA").inOrder()
            assertThat(s.wakeWordSensitivity).isEqualTo("Medium")
        }
    }

    @Test fun setWakeWordPhrases_trimsUppercasesDropsBlanksAndDuplicates_capsAtFive_andFortyChars() = runTest {
        withRepo { repo ->
            repo.setWakeWordPhrases(listOf(" hey kattappa ", "", "KATTAPPA", "kattappa", "a", "b", "c", "d", "x".repeat(41)))
            assertThat(repo.now().wakeWordPhrases).containsExactly("HEY KATTAPPA", "KATTAPPA", "A", "B", "C").inOrder()
            repo.setWakeWordPhrases(listOf("x".repeat(41), "ok kattappa"))
            assertThat(repo.now().wakeWordPhrases).containsExactly("OK KATTAPPA")
        }
    }

    @Test fun setWakeWordSensitivity_isSaved_andUnknownThrows() = runTest {
        withRepo { repo ->
            repo.setWakeWordSensitivity("High")
            assertThat(repo.now().wakeWordSensitivity).isEqualTo("High")
            assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { repo.setWakeWordSensitivity("Loud") } }
        }
    }

    @Test fun setFeatureOn_wakeWord_isIndependent() = runTest {
        withRepo { repo ->
            repo.setFeatureOn("WakeWord", true)
            val s = repo.now()
            assertThat(s.wakeWordOn).isTrue()
            assertThat(listOf(s.weatherOn, s.calendarOn, s.briefingOn, s.notificationsOn, s.powerButtonOn)).containsExactly(false, false, false, false, false)
        }
    }

    // ---- the owner's own pronunciation of a wake phrase (learned on the phone, kept per phrase)

    @Test fun learnedSpellings_defaultToNone() = runTest {
        withRepo { repo -> assertThat(repo.now().wakeWordLearned).isEmpty() }
    }

    @Test fun setWakeWordLearned_isSavedPerPhrase_cleaned_andCappedAtSix() = runTest {
        withRepo { repo ->
            repo.setWakeWordLearned("hey kattappa", listOf(" cut a pa ", "", "KUT APA", "cut a pa", "a", "b", "c", "d", "e", "x".repeat(41)))
            assertThat(repo.now().wakeWordLearned["HEY KATTAPPA"]).containsExactly("CUT A PA", "KUT APA", "A", "B", "C", "D").inOrder()
            repo.setWakeWordLearned("kattappa", listOf("katapa"))
            assertThat(repo.now().wakeWordLearned.keys).containsExactly("HEY KATTAPPA", "KATTAPPA")
        }
    }

    @Test fun setWakeWordLearned_withNothing_removesThatPhrasesEntry() = runTest {
        withRepo { repo ->
            repo.setWakeWordLearned("kattappa", listOf("katapa"))
            repo.setWakeWordLearned("kattappa", emptyList())
            assertThat(repo.now().wakeWordLearned).isEmpty()
        }
    }

    @Test fun clearWakeWordLearned_forgetsEverything() = runTest {
        withRepo { repo ->
            repo.setWakeWordLearned("kattappa", listOf("katapa"))
            repo.setWakeWordLearned("hey kattappa", listOf("hey katapa"))
            repo.clearWakeWordLearned()
            assertThat(repo.now().wakeWordLearned).isEmpty()
        }
    }

    @Test fun learnedSpellings_surviveASpellingWithEqualsOrNewlineCharacters() = runTest {
        withRepo { repo ->
            repo.setWakeWordLearned("kattappa", listOf("a=b", "c|d\ne"))
            // Only letters and spaces can be spoken, so anything else is dropped rather than stored.
            assertThat(repo.now().wakeWordLearned["KATTAPPA"].orEmpty()).containsNoneOf("A=B", "C|D\nE")
        }
    }

    // ---- "Only my voice" (Phase 5b): the owner's stored preference, off by default

    @Test fun onlyMyVoice_defaultsOff_andMedium() = runTest {
        withRepo { repo ->
            val s = repo.now()
            assertThat(s.onlyMyVoiceOn).isFalse()
            assertThat(s.onlyMyVoiceStrictness).isEqualTo("Medium")
        }
    }

    @Test fun setOnlyMyVoiceOn_persists_andIsIndependentOfTheWakeWordSwitch() = runTest {
        withRepo { repo ->
            repo.setOnlyMyVoiceOn(true)
            assertThat(repo.now().onlyMyVoiceOn).isTrue()
            assertThat(repo.now().wakeWordOn).isFalse()
            repo.setOnlyMyVoiceOn(false)
            assertThat(repo.now().onlyMyVoiceOn).isFalse()
        }
    }

    @Test fun onlyMyVoiceStrictness_isSaved_andUnknownThrows() = runTest {
        withRepo { repo ->
            repo.setOnlyMyVoiceStrictness("High")
            assertThat(repo.now().onlyMyVoiceStrictness).isEqualTo("High")
            assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { repo.setOnlyMyVoiceStrictness("Paranoid") } }
            assertThat(repo.now().onlyMyVoiceStrictness).isEqualTo("High")
        }
    }
}
