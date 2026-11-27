package com.kattappa.assistant.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.ContactAlias
import com.kattappa.assistant.domain.command.ContactDirectory
import com.kattappa.assistant.domain.command.e164India
import com.kattappa.assistant.domain.command.normalizeAlias
import com.kattappa.assistant.integration.contacts.PickedContact
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** "Papa" means Rajesh Patel (optionally: this number). */
data class PersonRow(val alias: String, val name: String, val number: String?)

/** "watsap" means WhatsApp. */
data class AppRow(val alias: String, val label: String)

/** A person just chosen in the contact picker, waiting for the name the owner wants to call them. */
data class PersonDraft(
    val lookupKey: String,
    val contactName: String,
    val number: String,
    val alias: String = "",
) {
    val canSave: Boolean get() = normalizeAlias(alias).isNotEmpty()
}

data class NamesUiState(
    val people: List<PersonRow> = emptyList(),
    val apps: List<AppRow> = emptyList(),
    val draft: PersonDraft? = null,
)

/** The names KATTAPPA has learned, and the way to teach it a new one on purpose. */
@HiltViewModel
class NamesViewModel @Inject constructor(
    private val aliases: AliasStore,
    private val directory: ContactDirectory,
) : ViewModel() {

    private val mutable = MutableStateFlow(NamesUiState())
    val state: StateFlow<NamesUiState> = mutable.asStateFlow()

    init {
        refresh()
    }

    fun deletePerson(alias: String) {
        viewModelScope.launch {
            aliases.deleteContact(alias)
            load()
        }
    }

    fun deleteApp(alias: String) {
        viewModelScope.launch {
            aliases.deleteApp(alias)
            load()
        }
    }

    fun onContactPicked(picked: PickedContact) {
        mutable.update { it.copy(draft = PersonDraft(picked.lookupKey, picked.displayName, picked.number)) }
    }

    fun setDraftAlias(alias: String) {
        mutable.update { s -> s.copy(draft = s.draft?.copy(alias = alias)) }
    }

    fun cancelDraft() {
        mutable.update { it.copy(draft = null) }
    }

    fun savePerson() {
        val draft = mutable.value.draft?.takeIf { it.canSave } ?: return
        viewModelScope.launch {
            // The number is only kept when the person has several, so a changed number in Contacts still works.
            val contact = directory.contacts().firstOrNull { it.lookupKey == draft.lookupKey }
            val number = if ((contact?.numbers?.size ?: 0) > 1) e164India(draft.number) ?: draft.number else null
            aliases.saveContact(ContactAlias(normalizeAlias(draft.alias), draft.lookupKey, draft.contactName, number))
            mutable.update { it.copy(draft = null) }
            load()
        }
    }

    fun refresh() {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val people = aliases.contactAliases().map { PersonRow(it.alias, it.displayName, it.phoneNumber) }
        val apps = aliases.appAliases().map { AppRow(it.alias, it.label) }
        mutable.update { it.copy(people = people, apps = apps) }
    }
}
