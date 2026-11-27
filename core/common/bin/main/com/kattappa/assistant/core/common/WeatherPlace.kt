package com.kattappa.assistant.core.common

/** Where the weather is for: a name to speak and the coordinates to ask Open-Meteo about. */
data class WeatherPlace(val name: String, val latitude: Double, val longitude: Double)
