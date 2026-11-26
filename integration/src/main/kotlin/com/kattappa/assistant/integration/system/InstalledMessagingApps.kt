package com.kattappa.assistant.integration.system

import com.kattappa.assistant.core.common.MessagingApp

/** Messaging apps the owner can pick: installed ones in enum order, plus SMS which always exists. */
fun availableMessagingApps(isInstalled: (String) -> Boolean): List<MessagingApp> =
    MessagingApp.entries.filter { app -> app.packageName?.let(isInstalled) ?: true }
