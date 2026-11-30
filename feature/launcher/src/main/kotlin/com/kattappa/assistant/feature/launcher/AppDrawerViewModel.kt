package com.kattappa.assistant.feature.launcher

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.integration.apps.AppIconLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the app drawer shows: the installed apps that match what was typed (all of them when nothing was). */
data class AppDrawerState(
    val query: String = "",
    val apps: List<AppEntry> = emptyList(),
    val loading: Boolean = true,
)

/** A plain list of every installed app, so one can be opened without speaking. */
@HiltViewModel
class AppDrawerViewModel @Inject constructor(
    private val catalog: AppCatalog,
    private val executor: ActionExecutor,
    private val icons: AppIconLoader,
) : ViewModel() {

    private var all: List<AppEntry> = emptyList()
    private val mutable = MutableStateFlow(AppDrawerState())
    val state: StateFlow<AppDrawerState> = mutable.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            all = try {
                catalog.apps()
            } catch (_: Exception) {
                emptyList()
            }
            mutable.value = mutable.value.copy(apps = filtered(all, mutable.value.query), loading = false)
        }
    }

    fun onQuery(text: String) {
        mutable.value = mutable.value.copy(query = text, apps = filtered(all, text))
    }

    /** Opens [app] exactly as the voice command "open …" does. An app that has just gone is dropped from the list. */
    fun open(app: AppEntry) {
        viewModelScope.launch {
            val result = executor.execute(AssistantAction.OpenApp(app.packageName, app.activity, app.label))
            if (result is ActionResult.NotInstalled || result is ActionResult.Failed || result is ActionResult.Unavailable) refresh()
        }
    }

    suspend fun icon(app: AppEntry): Bitmap? = icons.icon(app.packageName, app.activity)

    private fun filtered(list: List<AppEntry>, query: String): List<AppEntry> {
        val q = query.trim().lowercase()
        return if (q.isEmpty()) list else list.filter { it.label.lowercase().contains(q) }
    }
}
