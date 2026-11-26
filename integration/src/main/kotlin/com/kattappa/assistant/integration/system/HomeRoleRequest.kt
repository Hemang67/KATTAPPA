package com.kattappa.assistant.integration.system

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Returns a function that shows Android's "set default Home app" dialog.
 *
 * The dialog must be started for a result: Android identifies the requesting app from the
 * caller, and with a plain startActivity() it closes immediately ("Package name cannot be null").
 * [onResult] runs when the dialog closes; callers re-read [SystemStatus] there.
 */
@Composable
fun rememberHomeRoleRequest(onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val latestOnResult = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        latestOnResult.value()
    }
    return { launcher.launch(SystemIntents.requestHomeRole(context)) }
}
