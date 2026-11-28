package com.kattappa.assistant.wakeword

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.kattappa.assistant.AssistantOverlayActivity
import com.kattappa.assistant.HomeActivity
import com.kattappa.assistant.feature.launcher.HomeRequest
import com.kattappa.assistant.integration.assistant.AssistTrigger
import java.util.concurrent.atomic.AtomicInteger

/** Which of KATTAPPA's screens (if any) is in front right now. */
enum class Foreground { None, Home, Overlay }

/** Counts KATTAPPA's resumed screens, process-wide: the wake-word service starts only while one is in front. */
class AppVisibility : Application.ActivityLifecycleCallbacks {
    private val home = AtomicInteger()
    private val overlay = AtomicInteger()

    fun foreground(): Foreground = when {
        overlay.get() > 0 -> Foreground.Overlay
        home.get() > 0 -> Foreground.Home
        else -> Foreground.None
    }

    override fun onActivityResumed(activity: Activity) {
        counter(activity)?.incrementAndGet()
    }

    override fun onActivityPaused(activity: Activity) {
        counter(activity)?.let { c -> if (c.get() > 0) c.decrementAndGet() }
    }

    private fun counter(activity: Activity): AtomicInteger? = when (activity) {
        is AssistantOverlayActivity -> overlay
        is HomeActivity -> home
        else -> null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/**
 * What to do when the wake word is heard. KATTAPPA's own screen in front: Home listens at once; the overlay is
 * already listening, so a second detection is ignored; otherwise Android is asked to open the assistant session,
 * which shows the overlay (the only way to open a screen from the background). No session, nothing happens.
 */
class DetectionRouter(
    private val foreground: () -> Foreground,
    private val requests: (HomeRequest) -> Unit,
    private val sessions: (AssistTrigger) -> Boolean,
) {
    fun onDetected() {
        when (foreground()) {
            Foreground.Home -> requests(HomeRequest.Listen)
            Foreground.Overlay -> Unit
            Foreground.None -> sessions(AssistTrigger.WakeWord)
        }
    }
}
