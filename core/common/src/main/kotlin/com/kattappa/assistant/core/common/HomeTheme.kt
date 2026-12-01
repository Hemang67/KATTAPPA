package com.kattappa.assistant.core.common

/** The animated looks the owner can give Home (the seven picked in Phase 6). [label] is what Settings shows. */
enum class HomeTheme(val label: String) {
    ReactorCore("Reactor core"),
    HexRadar("Hex radar"),
    NeuralNet("Neural net"),
    HologramGlobe("Hologram globe"),
    VoiceRing("Voice ring"),
    Telemetry("Telemetry"),
    DoubleHelix("Double helix"),
    ;

    companion object {
        /** A stored name that is missing or no longer exists becomes the default look. */
        fun fromName(name: String?): HomeTheme = entries.firstOrNull { it.name == name } ?: ReactorCore
    }
}
