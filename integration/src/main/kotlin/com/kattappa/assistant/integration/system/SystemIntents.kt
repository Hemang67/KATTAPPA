package com.kattappa.assistant.integration.system

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.provider.Settings

/** Intents that send the owner to the system screen where they grant something. */
object SystemIntents {

    /** System dialog asking to make KATTAPPA the Home app. */
    fun requestHomeRole(context: Context): Intent =
        context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)

    /** "Install unknown apps" switch for KATTAPPA, needed by the in-app updater. */
    fun manageUnknownSources(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())

    /** KATTAPPA's App info page (permissions, "Allow restricted settings"). */
    fun appDetails(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

    /** "Default digital assistant app": where the owner picks KATTAPPA so the power button opens it. */
    fun defaultAssistantSettings(): Intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)

    /** Android's own Settings app. */
    fun systemSettings(): Intent = Intent(Settings.ACTION_SETTINGS)
}
