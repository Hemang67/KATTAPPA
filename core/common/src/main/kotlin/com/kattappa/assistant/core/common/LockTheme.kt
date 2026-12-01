package com.kattappa.assistant.core.common

/** The animated looks the owner can give the lock screen (the six picked in Phase 6). [label] is what Settings shows. */
enum class LockTheme(val label: String) {
    RadarSweep("Radar sweep"),
    CircuitPulse("Circuit pulse"),
    DataRain("Data rain"),
    PlanetHorizon("Planet horizon"),
    HexRipple("Hex ripple"),
    TargetLock("Target lock"),
    ;

    companion object {
        /** A stored name that is missing or no longer exists becomes the default look. */
        fun fromName(name: String?): LockTheme = entries.firstOrNull { it.name == name } ?: RadarSweep
    }
}
