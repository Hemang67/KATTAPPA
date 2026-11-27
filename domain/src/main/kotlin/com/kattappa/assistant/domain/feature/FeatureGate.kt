package com.kattappa.assistant.domain.feature

/**
 * Whether a feature is allowed to do anything. [switchOn] is the owner's choice, [requirementMet] is the
 * real state of what it needs (a permission, special access, a role, a saved place) right now.
 */
data class FeatureState(val switchOn: Boolean, val requirementMet: Boolean) {
    val enabled: Boolean get() = switchOn && requirementMet
}

/**
 * The one place that enforces "off means off". Every entry point (an engine command, a background job, the
 * notification listener, the assistant session) asks here first. Both inputs are read on every call, so a
 * switch flipped or a permission revoked takes effect on the very next question.
 */
class FeatureGate(
    private val switchedOn: suspend () -> Set<AssistantFeature>,
    private val requirementMet: suspend (AssistantFeature) -> Boolean,
) {
    suspend fun state(f: AssistantFeature): FeatureState = FeatureState(f in switchedOn(), requirementMet(f))

    suspend fun isEnabled(f: AssistantFeature): Boolean = state(f).enabled

    suspend fun states(): Map<AssistantFeature, FeatureState> {
        val on = switchedOn()
        return AssistantFeature.entries.associateWith { FeatureState(it in on, requirementMet(it)) }
    }
}
