package com.kattappa.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.theme.KattappaTheme
import com.kattappa.assistant.feature.launcher.HomeLaunchRequests
import com.kattappa.assistant.integration.assistant.ACTION_LISTEN
import com.kattappa.assistant.feature.launcher.HomeRequest
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The launcher activity: Android's HOME screen when KATTAPPA is the default Home app. */
@AndroidEntryPoint
class HomeActivity : ComponentActivity() {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var launchRequests: HomeLaunchRequests

    private var navController: NavHostController? = null

    @Volatile private var ready = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep Android's own splash until settings are read, so there is no blank frame.
        installSplashScreen().setKeepOnScreenCondition { !ready }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) routeLaunch(intent)
        enableEdgeToEdge()
        setContent {
            KattappaTheme {
                val loaded by settings.settings.collectAsStateWithLifecycle(initialValue = null)
                val current = loaded
                if (current == null) {
                    HudBackground(showFloorRing = false) {}
                } else {
                    ready = true
                    val start = remember { startDestination(current.onboardingCompleted) }
                    val controller = rememberNavController()
                    navController = controller
                    KattappaNavHost(controller, start)
                }
            }
        }
    }

    /** Turns the intents other parts of KATTAPPA send into a request for Home. True when [intent] was one. */
    private fun routeLaunch(intent: Intent?): Boolean = when {
        intent?.data?.toString() == "kattappa://briefing" -> {
            launchRequests.request(HomeRequest.Briefing)
            true
        }
        intent?.action == ACTION_LISTEN -> {
            launchRequests.request(HomeRequest.Listen)
            true
        }
        else -> false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (routeLaunch(intent)) {
            // Something asked Home to act (the briefing notification): show Home, not wherever the owner was.
            navController?.popBackStack<Home>(inclusive = false)
            return
        }
        val controller = navController ?: return
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (onHomeIntent(routeOf(controller.currentDestination)) == HomeIntentAction.PopToHome) {
                controller.popBackStack<Home>(inclusive = false)
            }
        } else {
            controller.handleDeepLink(intent)
        }
    }
}
