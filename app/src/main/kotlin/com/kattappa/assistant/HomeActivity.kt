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
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The launcher activity: Android's HOME screen when KATTAPPA is the default Home app. */
@AndroidEntryPoint
class HomeActivity : ComponentActivity() {

    @Inject lateinit var settings: SettingsRepository

    private var navController: NavHostController? = null

    @Volatile private var ready = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep Android's own splash until settings are read, so there is no blank frame.
        installSplashScreen().setKeepOnScreenCondition { !ready }
        super.onCreate(savedInstanceState)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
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
