package nz.eloque.justshop.ui.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import nz.eloque.justshop.R
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.string
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = TestApp()

    @After
    fun tearDown() = app.close()

    private fun show() {
        val viewModel = SettingsViewModel(app.api, app.authStore, app.oidcLogin)
        composeRule.setContent { SettingsView(viewModel) }
    }

    @Test
    fun `shows the server and no authentication`() {
        app.onboard()

        show()

        composeRule.onNodeWithText(app.serverUrl).assertExists()
        composeRule.onNodeWithText(string(R.string.auth_status_none)).assertExists()
    }

    @Test
    fun `shows the basic user`() {
        app.authStore.completeOnboarding(app.serverUrl, "home", AuthMode.BASIC, "bob", "hunter2")

        show()

        composeRule.onNodeWithText(string(R.string.auth_status_basic, "bob")).assertExists()
    }

    @Test
    fun `shows the signed in oidc user`() {
        app.onboard(AuthMode.OIDC)
        app.authStore.storeSession("token-1", "alice")

        show()

        composeRule.onNodeWithText(string(R.string.auth_status_oidc, "alice")).assertExists()
    }

    @Test
    fun `change server returns to onboarding`() {
        app.onboard()
        show()

        composeRule.onNodeWithText(string(R.string.change_server)).performClick()

        app.authStore.onboarded.awaitFirst { !it }
    }
}
