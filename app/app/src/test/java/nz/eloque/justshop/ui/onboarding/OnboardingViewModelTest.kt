package nz.eloque.justshop.ui.onboarding

import androidx.core.content.edit
import mockwebserver3.MockResponse
import nz.eloque.justshop.Preferences
import nz.eloque.justshop.R
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.testing.MainDispatcherRule
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val app = TestApp()

    @After
    fun tearDown() = app.close()

    private fun viewModel() = OnboardingViewModel(app.authStore, app.oidcLogin, app.prefs)

    private fun authConfig(mode: String) =
        app.server.enqueue(MockResponse.Builder().code(200).body("""{"mode":"$mode"}""").build())

    private fun OnboardingViewModel.awaitIdle() = uiState.awaitFirst { !it.busy }

    @Test
    fun `fields default to the public server`() {
        val state = viewModel().uiState.value

        assertEquals("https://justshop.eloque.nz", state.serverUrl)
        assertEquals("junkyard", state.listName)
        assertEquals(OnboardingStep.SERVER, state.step)
    }

    @Test
    fun `fields start from the saved connection`() {
        app.prefs.edit {
            putString(Preferences.SERVER_URL, "https://shop.example")
            putString(Preferences.LIST_NAME, "home")
        }

        val state = viewModel().uiState.value

        assertEquals("https://shop.example", state.serverUrl)
        assertEquals("home", state.listName)
    }

    @Test
    fun `server without authentication completes onboarding with a cleaned address`() {
        val viewModel = viewModel()
        viewModel.updateServerUrl("  ${app.serverUrl}/  ")
        viewModel.updateListName("home")
        authConfig("none")

        viewModel.checkServer()

        app.authStore.onboarded.awaitFirst { it }
        assertEquals(app.serverUrl, app.authStore.serverUrl)
        assertEquals("home", app.authStore.connection.value.listName)
        assertEquals(AuthMode.NONE, app.authStore.authMode)
    }

    @Test
    fun `basic server asks for credentials`() {
        val viewModel = viewModel()
        viewModel.updateServerUrl(app.serverUrl)
        app.server.enqueue(MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Basic").build())

        viewModel.checkServer()

        assertEquals(OnboardingStep.BASIC_CREDENTIALS, viewModel.awaitIdle().step)
        assertFalse(app.authStore.onboarded.value)

        viewModel.submitBasic("bob", "hunter2")

        assertTrue(app.authStore.onboarded.value)
        assertEquals(AuthMode.BASIC, app.authStore.authMode)
        assertEquals("bob", app.authStore.basicUser)
    }

    @Test
    fun `oidc server offers sign in and publishes the login page`() {
        val viewModel = viewModel()
        viewModel.updateServerUrl(app.serverUrl)
        authConfig("oidc")

        viewModel.checkServer()
        assertEquals(OnboardingStep.OIDC_SIGN_IN, viewModel.awaitIdle().step)

        app.server.enqueue(MockResponse.Builder().code(200).body("""{"url":"https://idp.example/login"}""").build())
        viewModel.signIn()

        val state = viewModel.uiState.awaitFirst { it.loginUrl != null }
        assertEquals("https://idp.example/login", state.loginUrl.toString())

        viewModel.loginLaunched()
        assertNull(viewModel.uiState.value.loginUrl)
    }

    @Test
    fun `unreachable server shows an error`() {
        val viewModel = viewModel()
        viewModel.updateServerUrl(app.serverUrl)
        app.server.close()

        viewModel.checkServer()

        val state = viewModel.uiState.awaitFirst { it.error != null }
        assertEquals(R.string.server_unreachable, state.error)
        assertFalse(viewModel.awaitIdle().busy)
    }

    @Test
    fun `failed sign in shows an error`() {
        val viewModel = viewModel()
        viewModel.updateServerUrl(app.serverUrl)
        app.server.enqueue(MockResponse.Builder().code(500).build())

        viewModel.signIn()

        assertEquals(R.string.login_failed, viewModel.uiState.awaitFirst { it.error != null }.error)
    }

    @Test
    fun `editing the address returns to the server step`() {
        val viewModel = viewModel()
        viewModel.updateServerUrl(app.serverUrl)
        authConfig("oidc")
        viewModel.checkServer()
        viewModel.uiState.awaitFirst { it.step == OnboardingStep.OIDC_SIGN_IN }

        viewModel.updateServerUrl("https://other.example")

        assertEquals(OnboardingStep.SERVER, viewModel.uiState.value.step)
        assertNull(viewModel.uiState.value.error)
    }
}
