package com.kattappa.assistant.core.testing

import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.DefaultAppKind

/** Fixed list of installed apps; [defaults] maps a role to the package that holds it. */
class FakeAppCatalog(
    private val installed: List<AppEntry>,
    private val defaults: Map<DefaultAppKind, String> = emptyMap(),
) : AppCatalog {
    override suspend fun apps(): List<AppEntry> = installed

    override suspend fun defaultApp(kind: DefaultAppKind): AppEntry? =
        defaults[kind]?.let { pkg -> installed.firstOrNull { it.packageName == pkg } }
}
