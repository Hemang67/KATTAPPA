package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.testing.FakeActionExecutor
import com.kattappa.assistant.core.testing.FakeAppCatalog
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.DefaultAppKind
import com.kattappa.assistant.integration.apps.AppIconLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppDrawerViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val whatsapp = AppEntry("WhatsApp", "com.whatsapp", "com.whatsapp.Main")
    private val camera = AppEntry("Camera", "com.cam", "com.cam.Main")
    private val clock = AppEntry("Clock", "com.clock", "com.clock.Main")
    private val calculator = AppEntry("Calculator", "com.calc", "com.calc.Main")
    private val executor = FakeActionExecutor()
    private var catalog: AppCatalog = FakeAppCatalog(listOf(calculator, camera, clock, whatsapp))
    private val icons = AppIconLoader { _, _ -> null }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = AppDrawerViewModel(catalog, executor, icons)

    @Test fun listsEveryInstalledApp_inTheCatalogsOrder() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        assertThat(vm.state.value.apps).containsExactly(calculator, camera, clock, whatsapp).inOrder()
        assertThat(vm.state.value.loading).isFalse()
    }

    @Test fun startsLoading_thenShowsTheApps() = runTest(dispatcher) {
        val vm = vm()
        assertThat(vm.state.value.loading).isTrue()
        advanceUntilIdle()
        assertThat(vm.state.value.loading).isFalse()
    }

    @Test fun searchFiltersByNameAnywhereInIt_ignoringCaseAndSpaces() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onQuery("  CA ")
        assertThat(vm.state.value.apps).containsExactly(calculator, camera).inOrder()
        vm.onQuery("sapp")
        assertThat(vm.state.value.apps).containsExactly(whatsapp)
    }

    @Test fun aBlankQuery_showsEverything_andANoMatchQueryShowsNothing() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onQuery("zzz")
        assertThat(vm.state.value.apps).isEmpty()
        vm.onQuery("   ")
        assertThat(vm.state.value.apps).hasSize(4)
    }

    @Test fun opening_anApp_launchesItThroughTheSameActionAsTheVoiceCommand() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.open(whatsapp)
        advanceUntilIdle()
        assertThat(executor.executed).containsExactly(AssistantAction.OpenApp("com.whatsapp", "com.whatsapp.Main", "WhatsApp"))
    }

    @Test fun anAppThatCannotBeOpened_refreshesTheList() = runTest(dispatcher) {
        var calls = 0
        catalog = object : AppCatalog {
            override suspend fun apps(): List<AppEntry> = if (calls++ == 0) listOf(camera, whatsapp) else listOf(camera)
            override suspend fun defaultApp(kind: DefaultAppKind): AppEntry? = null
        }
        executor.result = { ActionResult.NotInstalled("WhatsApp") }
        val vm = vm()
        advanceUntilIdle()
        assertThat(vm.state.value.apps).hasSize(2)
        vm.open(whatsapp) // it was uninstalled a moment ago
        advanceUntilIdle()
        assertThat(vm.state.value.apps).containsExactly(camera)
    }

    @Test fun anEmptyCatalog_isAnEmptyList_notACrash() = runTest(dispatcher) {
        catalog = FakeAppCatalog(emptyList())
        val vm = vm()
        advanceUntilIdle()
        assertThat(vm.state.value.apps).isEmpty()
        assertThat(vm.state.value.loading).isFalse()
    }

    @Test fun aCatalogThatThrows_endsLoading_withAnEmptyList() = runTest(dispatcher) {
        catalog = object : AppCatalog {
            override suspend fun apps(): List<AppEntry> = throw IllegalStateException("package manager died")
            override suspend fun defaultApp(kind: DefaultAppKind): AppEntry? = null
        }
        val vm = vm()
        advanceUntilIdle()
        assertThat(vm.state.value.apps).isEmpty()
        assertThat(vm.state.value.loading).isFalse()
    }

    @Test fun refresh_picksUpNewlyInstalledApps() = runTest(dispatcher) {
        var list = listOf(camera)
        catalog = object : AppCatalog {
            override suspend fun apps(): List<AppEntry> = list
            override suspend fun defaultApp(kind: DefaultAppKind): AppEntry? = null
        }
        val vm = vm()
        advanceUntilIdle()
        list = listOf(camera, clock)
        vm.refresh()
        advanceUntilIdle()
        assertThat(vm.state.value.apps).containsExactly(camera, clock).inOrder()
    }
}
