package com.kattappa.assistant.domain.feature

/** The things KATTAPPA does only when the owner has set them up and switched them on. */
enum class AssistantFeature { Weather, Calendar, Briefing, Notifications, PowerButton, WakeWord, PhoneLock }

/** What the morning briefing can include besides the date. */
enum class BriefingSource { Weather, Calendar, Notifications }
