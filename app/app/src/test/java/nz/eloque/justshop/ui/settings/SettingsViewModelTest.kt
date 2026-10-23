package nz.eloque.justshop.ui.settings

import mockwebserver3.MockResponse
import nz.eloque.justshop.Preferences
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.testing.MainDispatcherRule
import nz.eloque.justshop.testing.ServerSocket
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val app = TestApp()

    @After
    fun tearDown() = app.close()

    private fun viewModel() = SettingsViewModel(app.api, app.authStore, app.oidcLogin)

    @Test
    fun `changing server signs out of oidc before resetting`() {
        app.onboard(AuthMode.OIDC)
        app.authStore.storeSession("token-1", "alice")
        app.server.enqueue(MockResponse.Builder().code(200).build())

        viewModel().changeServer()

        app.authStore.onboarded.awaitFirst { !it }
        val logout = app.server.takeRequest()
        assertEquals("/v2/auth/logout", logout.url.encodedPath)
        assertEquals("Bearer token-1", logout.headers["Authorization"])
    }

    @Test
    fun `changing server with basic authentication only resets`() {
        app.authStore.completeOnboarding(app.serverUrl, "home", AuthMode.BASIC, "bob", "hunter2")

        viewModel().changeServer()

        app.authStore.onboarded.awaitFirst { !it }
        assertEquals("", app.authStore.basicUser)
        assertEquals(0, app.server.requestCount)
    }

    @Test
    fun `renaming the list reconnects to the new list`() {
        app.onboard()
        val first = ServerSocket()
        val second = ServerSocket()
        app.server.enqueue(first.response)
        app.server.enqueue(second.response)
        app.api.connect()
        app.api.connected.awaitFirst { it }
        app.server.takeRequest()

        viewModel().updateListName("office")

        assertEquals("office", app.prefs.getString(Preferences.LIST_NAME, null))
        assertFalse(app.api.connected.value)
        second.awaitOpen()
        assertEquals("office", app.server.takeRequest().url.queryParameter("list_name"))
    }
}
