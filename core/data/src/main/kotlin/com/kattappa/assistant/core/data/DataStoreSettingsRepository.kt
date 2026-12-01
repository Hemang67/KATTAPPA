package com.kattappa.assistant.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.common.WeatherPlace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Settings stored in a Preferences DataStore. Language is stored by its tag ("hi-IN"),
 * the messaging app by enum name; unknown stored values fall back to the defaults.
 */
class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<AssistantSettings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            AssistantSettings(
                language = AppLanguage.fromTag(p[LANGUAGE]),
                messagingApp = MessagingApp.fromName(p[MESSAGING_APP]),
                onboardingCompleted = p[ONBOARDING_COMPLETED] ?: false,
                updateAutoCheck = p[UPDATE_AUTO_CHECK] ?: true,
                directCall = p[DIRECT_CALL] ?: false,
                weatherOn = p[featureKey("Weather")] ?: false,
                calendarOn = p[featureKey("Calendar")] ?: false,
                briefingOn = p[featureKey("Briefing")] ?: false,
                notificationsOn = p[featureKey("Notifications")] ?: false,
                powerButtonOn = p[featureKey("PowerButton")] ?: false,
                wakeWordOn = p[featureKey("WakeWord")] ?: false,
                phoneLockOn = p[featureKey("PhoneLock")] ?: false,
                wakeWordPhrases = p[WAKE_WORD_PHRASES]?.split('\n')?.filter { it.isNotBlank() } ?: AssistantSettings.DEFAULT_WAKE_WORD_PHRASES,
                wakeWordLearned = parseLearned(p[WAKE_WORD_LEARNED]),
                onlyMyVoiceOn = p[ONLY_MY_VOICE_ON] ?: false,
                onlyMyVoiceStrictness = p[ONLY_MY_VOICE_STRICTNESS]?.takeIf { it in AssistantSettings.ONLY_MY_VOICE_STRICTNESS } ?: "Medium",
                homeTheme = HomeTheme.fromName(p[HOME_THEME]),
                lockTheme = LockTheme.fromName(p[LOCK_THEME]),
                wakeWordSensitivity = p[WAKE_WORD_SENSITIVITY]?.takeIf { it in AssistantSettings.WAKE_WORD_SENSITIVITIES } ?: "Medium",
                weatherPlace = p[WEATHER_PLACE]?.let(::parsePlace),
                briefingMinutes = clampMinutes(p[BRIEFING_MINUTES] ?: AssistantSettings.DEFAULT_BRIEFING_MINUTES),
                briefingSources = p[BRIEFING_SOURCES] ?: AssistantSettings.DEFAULT_BRIEFING_SOURCES,
                briefingSpeak = p[BRIEFING_SPEAK] ?: false,
                lastBriefingDay = p[LAST_BRIEFING_DAY],
                voiceIds = AppLanguage.entries.mapNotNull { l -> p[voiceKey(l)]?.let { l to it } }.toMap(),
                voiceDepth = clampDepth(p[VOICE_DEPTH] ?: AssistantSettings.DEFAULT_DEPTH),
                onlineSpeechConsent = (p[ONLINE_SPEECH] ?: emptySet())
                    .mapNotNull { tag -> AppLanguage.entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } }
                    .toSet(),
            )
        }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[LANGUAGE] = language.tag }
    }

    override suspend fun setMessagingApp(app: MessagingApp) {
        dataStore.edit { it[MESSAGING_APP] = app.name }
    }

    override suspend fun setOnboardingCompleted(done: Boolean) {
        dataStore.edit { it[ONBOARDING_COMPLETED] = done }
    }

    override suspend fun setUpdateAutoCheck(on: Boolean) {
        dataStore.edit { it[UPDATE_AUTO_CHECK] = on }
    }

    override suspend fun setDirectCall(on: Boolean) {
        dataStore.edit { it[DIRECT_CALL] = on }
    }

    override suspend fun setFeatureOn(feature: String, on: Boolean) {
        requireFeature(feature)
        dataStore.edit { it[featureKey(feature)] = on }
    }

    override suspend fun setWeatherPlace(place: WeatherPlace?) {
        dataStore.edit { if (place == null) it.remove(WEATHER_PLACE) else it[WEATHER_PLACE] = "${place.name.replace("|", " ")}|${place.latitude}|${place.longitude}" }
    }

    override suspend fun setBriefingMinutes(minutes: Int) {
        dataStore.edit { it[BRIEFING_MINUTES] = clampMinutes(minutes) }
    }

    override suspend fun setBriefingSources(sources: Set<String>) {
        dataStore.edit { it[BRIEFING_SOURCES] = sources }
    }

    override suspend fun setBriefingSpeak(on: Boolean) {
        dataStore.edit { it[BRIEFING_SPEAK] = on }
    }

    override suspend fun setLastBriefingDay(day: String?) {
        dataStore.edit { if (day == null) it.remove(LAST_BRIEFING_DAY) else it[LAST_BRIEFING_DAY] = day }
    }

    override suspend fun setWakeWordPhrases(phrases: List<String>) {
        dataStore.edit { it[WAKE_WORD_PHRASES] = cleanPhrases(phrases).joinToString("\n") }
    }

    override suspend fun setWakeWordLearned(phrase: String, spellings: List<String>) {
        val key = cleanPhraseKey(phrase)
        if (key.isEmpty()) return
        val clean = cleanSpellings(spellings)
        dataStore.edit { prefs ->
            val now = parseLearned(prefs[WAKE_WORD_LEARNED])
            val next = if (clean.isEmpty()) now - key else now + (key to clean)
            if (next.isEmpty()) prefs.remove(WAKE_WORD_LEARNED) else prefs[WAKE_WORD_LEARNED] = formatLearned(next)
        }
    }

    override suspend fun clearWakeWordLearned() {
        dataStore.edit { it.remove(WAKE_WORD_LEARNED) }
    }

    override suspend fun setOnlyMyVoiceOn(on: Boolean) {
        dataStore.edit { it[ONLY_MY_VOICE_ON] = on }
    }

    override suspend fun setLockTheme(theme: LockTheme) {
        dataStore.edit { it[LOCK_THEME] = theme.name }
    }

    override suspend fun setHomeTheme(theme: HomeTheme) {
        dataStore.edit { it[HOME_THEME] = theme.name }
    }

    override suspend fun setOnlyMyVoiceStrictness(name: String) {
        requireStrictness(name)
        dataStore.edit { it[ONLY_MY_VOICE_STRICTNESS] = name }
    }

    override suspend fun setWakeWordSensitivity(name: String) {
        requireSensitivity(name)
        dataStore.edit { it[WAKE_WORD_SENSITIVITY] = name }
    }

    override suspend fun setVoice(language: AppLanguage, voiceId: String?) {
        dataStore.edit { if (voiceId == null) it.remove(voiceKey(language)) else it[voiceKey(language)] = voiceId }
    }

    override suspend fun setVoiceDepth(depth: Float) {
        dataStore.edit { it[VOICE_DEPTH] = clampDepth(depth) }
    }

    override suspend fun setOnlineSpeechConsent(language: AppLanguage, allowed: Boolean) {
        dataStore.edit {
            val current = it[ONLINE_SPEECH] ?: emptySet()
            it[ONLINE_SPEECH] = if (allowed) current + language.tag else current - language.tag
        }
    }

    private companion object {
        fun featureKey(feature: String) = booleanPreferencesKey("feature_${feature.lowercase()}")
        val WEATHER_PLACE = stringPreferencesKey("weather_place")
        val BRIEFING_MINUTES = intPreferencesKey("briefing_minutes")
        val BRIEFING_SOURCES = stringSetPreferencesKey("briefing_sources")
        val BRIEFING_SPEAK = booleanPreferencesKey("briefing_speak")
        val LAST_BRIEFING_DAY = stringPreferencesKey("last_briefing_day")
        val WAKE_WORD_PHRASES = stringPreferencesKey("wake_word_phrases")
        val WAKE_WORD_SENSITIVITY = stringPreferencesKey("wake_word_sensitivity")
        val WAKE_WORD_LEARNED = stringPreferencesKey("wake_word_learned")
        val ONLY_MY_VOICE_ON = booleanPreferencesKey("only_my_voice_on")
        val ONLY_MY_VOICE_STRICTNESS = stringPreferencesKey("only_my_voice_strictness")
        val HOME_THEME = stringPreferencesKey("home_theme")
        val LOCK_THEME = stringPreferencesKey("lock_theme")

        /** One line per phrase: "PHRASE=SPELLING|SPELLING". Phrases and spellings never contain '=', '|' or a newline. */
        fun formatLearned(learned: Map<String, List<String>>): String =
            learned.entries.joinToString("\n") { (phrase, spellings) -> phrase + "=" + spellings.joinToString("|") }

        fun parseLearned(raw: String?): Map<String, List<String>> = raw.orEmpty().lines().mapNotNull { line ->
            val phrase = line.substringBefore('=', "").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val spellings = cleanSpellings(line.substringAfter('=', "").split('|'))
            if (spellings.isEmpty()) null else phrase to spellings
        }.toMap()

        /** "name|lat|lon"; anything malformed reads as no place. */
        fun parsePlace(raw: String): WeatherPlace? {
            val parts = raw.split('|')
            if (parts.size != 3) return null
            val lat = parts[1].toDoubleOrNull() ?: return null
            val lon = parts[2].toDoubleOrNull() ?: return null
            return parts[0].takeIf { it.isNotBlank() }?.let { WeatherPlace(it, lat, lon) }
        }

        fun voiceKey(language: AppLanguage) = stringPreferencesKey("voice_${language.tag}")
        val VOICE_DEPTH = floatPreferencesKey("voice_depth")
        val DIRECT_CALL = booleanPreferencesKey("direct_call")
        val ONLINE_SPEECH = stringSetPreferencesKey("online_speech")
        val LANGUAGE = stringPreferencesKey("language")
        val MESSAGING_APP = stringPreferencesKey("messaging_app")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check")
    }
}
