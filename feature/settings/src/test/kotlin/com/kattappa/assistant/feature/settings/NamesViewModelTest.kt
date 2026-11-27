package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.testing.FakeAliasStore
import com.kattappa.assistant.core.testing.FakeContactDirectory
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.ContactAlias
import com.kattappa.assistant.domain.command.ContactEntry
import com.kattappa.assistant.domain.command.PhoneNumber
import com.kattappa.assistant.integration.contacts.PickedContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NamesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val aliases = FakeAliasStore()
    private val directory = FakeContactDirectory()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = NamesViewModel(aliases, directory)

    private val papa = PickedContact("k-papa", "Rajesh Patel", "98765 43210")

    @Test fun startsEmpty() = runTest(dispatcher) {
        val s = viewModel().state.value
        assertThat(s.people).isEmpty()
        assertThat(s.apps).isEmpty()
        assertThat(s.draft).isNull()
    }

    @Test fun listsSavedPeopleAndApps_sortedByAlias() = runTest(dispatcher) {
        aliases.saveContact(ContactAlias("papa", "k-papa", "Rajesh Patel", null))
        aliases.saveContact(ContactAlias("mummy", "k-m", "Meena Patel", "+919811122233"))
        aliases.saveApp(AppAlias("watsap", "com.whatsapp", "WhatsApp"))
        val s = viewModel().state.value
        assertThat(s.people).containsExactly(
            PersonRow("mummy", "Meena Patel", "+919811122233"),
            PersonRow("papa", "Rajesh Patel", null),
        ).inOrder()
        assertThat(s.apps).containsExactly(AppRow("watsap", "WhatsApp"))
    }

    @Test fun deletePerson_andApp_removeThem() = runTest(dispatcher) {
        aliases.saveContact(ContactAlias("papa", "k-papa", "Rajesh Patel", null))
        aliases.saveApp(AppAlias("watsap", "com.whatsapp", "WhatsApp"))
        val vm = viewModel()
        vm.deletePerson("papa")
        vm.deleteApp("watsap")
        advanceUntilIdle()
        assertThat(vm.state.value.people).isEmpty()
        assertThat(vm.state.value.apps).isEmpty()
        assertThat(aliases.contactAliases()).isEmpty()
        assertThat(aliases.appAliases()).isEmpty()
    }

    @Test fun pickingAContact_startsADraft_thatNeedsAnAlias() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onContactPicked(papa)
        val draft = vm.state.value.draft!!
        assertThat(draft.contactName).isEqualTo("Rajesh Patel")
        assertThat(draft.number).isEqualTo("98765 43210")
        assertThat(draft.alias).isEmpty()
        assertThat(draft.canSave).isFalse()
        vm.setDraftAlias("  Papa ")
        assertThat(vm.state.value.draft!!.canSave).isTrue()
    }

    @Test fun savingTheDraft_storesTheNormalisedAlias_withoutANumber_forASingleNumberContact() = runTest(dispatcher) {
        directory.contactList = listOf(ContactEntry("k-papa", "Rajesh Patel", emptyList(), listOf(PhoneNumber("98765 43210", "Mobile", false))))
        val vm = viewModel()
        vm.onContactPicked(papa)
        vm.setDraftAlias(" Papa ")
        vm.savePerson()
        advanceUntilIdle()
        assertThat(aliases.contactAliases()).containsExactly(ContactAlias("papa", "k-papa", "Rajesh Patel", null))
        assertThat(vm.state.value.draft).isNull()
        assertThat(vm.state.value.people).containsExactly(PersonRow("papa", "Rajesh Patel", null))
    }

    @Test fun savingTheDraft_keepsTheChosenNumber_whenTheContactHasSeveral() = runTest(dispatcher) {
        directory.contactList = listOf(
            ContactEntry(
                "k-papa",
                "Rajesh Patel",
                emptyList(),
                listOf(PhoneNumber("98765 43210", "Mobile", false), PhoneNumber("022 1234567", "Work", false)),
            ),
        )
        val vm = viewModel()
        vm.onContactPicked(papa)
        vm.setDraftAlias("papa")
        vm.savePerson()
        advanceUntilIdle()
        assertThat(aliases.contactAliases().single().phoneNumber).isEqualTo("+919876543210")
    }

    @Test fun aBlankAlias_isNeverSaved() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onContactPicked(papa)
        vm.setDraftAlias("   ")
        vm.savePerson()
        advanceUntilIdle()
        assertThat(aliases.contactAliases()).isEmpty()
        assertThat(vm.state.value.draft).isNotNull()
    }

    @Test fun cancellingTheDraft_savesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onContactPicked(papa)
        vm.setDraftAlias("papa")
        vm.cancelDraft()
        assertThat(vm.state.value.draft).isNull()
        assertThat(aliases.contactAliases()).isEmpty()
    }

    @Test fun savingTheSameAliasAgain_replacesIt() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onContactPicked(papa)
        vm.setDraftAlias("papa")
        vm.savePerson()
        vm.onContactPicked(PickedContact("k-other", "Suresh Patel", "99999 11111"))
        vm.setDraftAlias("Papa")
        vm.savePerson()
        advanceUntilIdle()
        assertThat(vm.state.value.people.map { it.name }).containsExactly("Suresh Patel")
    }
}
