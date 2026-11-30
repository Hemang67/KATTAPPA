package com.kattappa.assistant.voice.speaker

/** What "Only my voice" is still waiting for, in the order the owner is walked through them. */
enum class OnlyMyVoiceMissing { WakeWord, Model, Enrolment, ModelUnusable }

/**
 * Whether the voice check is really in force: the owner's switch is on AND the wake word is enabled AND the speaker
 * model is on the phone AND an enrolment can be read. While any part is missing the check is off and the wake word
 * accepts anyone, which the Settings panel says (never "accept nobody").
 */
fun onlyMyVoiceEnabled(switchOn: Boolean, wakeWordEnabled: Boolean, modelInstalled: Boolean, enrolled: Boolean): Boolean =
    switchOn && wakeWordEnabled && modelInstalled && enrolled

/** The first thing missing, or null when nothing is (or the owner has not asked for the check). */
fun onlyMyVoiceMissing(switchOn: Boolean, wakeWordEnabled: Boolean, modelInstalled: Boolean, enrolled: Boolean): OnlyMyVoiceMissing? = when {
    !switchOn -> null
    !wakeWordEnabled -> OnlyMyVoiceMissing.WakeWord
    !modelInstalled -> OnlyMyVoiceMissing.Model
    !enrolled -> OnlyMyVoiceMissing.Enrolment
    else -> null
}
