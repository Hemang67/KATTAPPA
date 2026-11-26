package com.kattappa.assistant.updater

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** One status report from the system installer. */
data class InstallEvent(val sessionId: Int, val outcome: InstallOutcome)

/** Process-wide bridge from [InstallResultReceiver] to whoever is waiting on a session. */
object InstallEvents {
    private val mutable = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<InstallEvent> = mutable
    internal fun emit(event: InstallEvent) {
        mutable.tryEmit(event)
    }
}

/** Receives PackageInstaller session status; shows Android's confirmation screen when asked to. */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val outcome = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> showConfirmation(context, intent)
            PackageInstaller.STATUS_SUCCESS -> InstallOutcome.Success
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallOutcome.Failed("Install cancelled.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallOutcome.Failed("Not enough storage.")
            PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallOutcome.Failed("Conflicts with the installed app (different signing key?).")
            else -> InstallOutcome.Failed(
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Installer error $status.",
            )
        }
        InstallEvents.emit(InstallEvent(sessionId, outcome))
    }

    private fun showConfirmation(context: Context, intent: Intent): InstallOutcome {
        val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
            ?: return InstallOutcome.Failed("Android could not show the install confirmation.")
        return try {
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            InstallOutcome.NeedsUserAction
        } catch (_: ActivityNotFoundException) {
            InstallOutcome.Failed("Android could not show the install confirmation.")
        } catch (_: SecurityException) {
            InstallOutcome.Failed("Android could not show the install confirmation.")
        }
    }

    companion object {
        /** Mutable so the installer can attach the status extras; explicit, so it only reaches us. */
        fun statusReceiver(context: Context, sessionId: Int): IntentSender {
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            return PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            ).intentSender
        }
    }
}
