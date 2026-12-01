package com.kattappa.assistant.integration.assistant

import android.app.Activity
import android.os.Bundle
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android's assistant role lists only apps that also have an ASSIST activity, so this exists to make KATTAPPA
 * selectable under "Default digital assistant app". It draws nothing: it asks the same gate as the power button
 * whether to listen, opens the listening overlay if so, and always finishes at once. With the switch off, or the
 * role not held, starting it does nothing visible.
 */
class AssistEntryActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scope.launch {
            try {
                val router = EntryPointAccessors.fromApplication(applicationContext, AssistAccess::class.java).router()
                router.route(AssistTrigger.PowerButton)?.let { intent -> runCatching { startActivity(intent) } }
            } finally {
                finish()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
