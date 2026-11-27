package com.kattappa.assistant.integration.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.DefaultAppKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The apps KATTAPPA can open: everything with a launcher icon (visible through the targeted
 * `<queries>` entry, no QUERY_ALL_PACKAGES), except KATTAPPA itself. The result is cached for a
 * minute and forgotten as soon as an app is installed, removed or changed.
 */
class LauncherAppCatalog(
    private val context: Context,
    private val clock: () -> Long = System::currentTimeMillis,
) : AppCatalog {

    @Volatile private var cache: List<AppEntry>? = null
    @Volatile private var cachedAt = 0L

    init {
        val changed = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = invalidate()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, changed, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun invalidate() {
        cache = null
    }

    override suspend fun apps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val now = clock()
        cache?.takeIf { now - cachedAt < TTL_MILLIS }?.let { return@withContext it }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = context.packageManager.launcherActivities(launcher)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { AppEntry(it.loadLabel(context.packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .distinctBy { it.packageName to it.activity }
            .sortedBy { it.label.lowercase() }
        found.also {
            cache = it
            cachedAt = now
        }
    }

    override suspend fun defaultApp(kind: DefaultAppKind): AppEntry? {
        val packageName = withContext(Dispatchers.IO) {
            when (kind) {
                DefaultAppKind.Phone -> context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
                DefaultAppKind.Messages -> Telephony.Sms.getDefaultSmsPackage(context)
                DefaultAppKind.Camera -> context.packageManager.defaultHandlerOf(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
            }
        } ?: return null
        return apps().firstOrNull { it.packageName == packageName }
    }

    private companion object {
        const val TTL_MILLIS = 60_000L
    }
}

// The ResolveInfoFlags overloads are Android 13+; minSdk is 31, so pick the call by version.
@Suppress("DEPRECATION")
private fun PackageManager.launcherActivities(intent: Intent): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        queryIntentActivities(intent, 0)
    }

/** The package that would open [intent] by default; null when Android would show a chooser. */
@Suppress("DEPRECATION")
private fun PackageManager.defaultHandlerOf(intent: Intent): String? {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
    } else {
        resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    }
    return info?.activityInfo?.packageName?.takeIf { it != "android" }
}
