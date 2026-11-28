package com.kattappa.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.kattappa.assistant.core.designsystem.theme.KattappaTheme
import com.kattappa.assistant.feature.launcher.OverlayRoute
import com.kattappa.assistant.feature.launcher.OverlayViewModel
import dagger.hilt.android.AndroidEntryPoint

/**
 * The listening overlay: opened by the assistant session when the wake word is heard or the power button is held.
 * It shows over any app and over the lock screen, turns the screen on, listens, answers, and finishes a moment
 * after the conversation ends. It never offers settings or navigation; what may run while the phone is locked is
 * decided by the assistant engine, not here.
 */
@AndroidEntryPoint
class AssistantOverlayActivity : ComponentActivity() {

    private val viewModel: OverlayViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        setContent {
            KattappaTheme {
                OverlayRoute(onClose = ::finish, viewModel = viewModel)
            }
        }
    }

    /** Heard again while the overlay is up (singleTask): listen again if it had stopped. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.onShown()
    }
}
