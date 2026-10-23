package nz.eloque.justshop.ui.onboarding

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import mockwebserver3.MockResponse
import nz.eloque.justshop.R
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.string
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = TestApp()

    @Before
    fun setUp() {
        val viewModel = OnboardingViewModel(app.authStore, app.oidcLogin, app.prefs)
        composeRule.setContent { OnboardingView(viewModel) }
    }

    @After
    fun tearDown() = app.close()

    private fun field(label: Int) = composeRule.onNode(hasSetTextAction() and hasText(string(label)))

    private fun continueButton() = composeRule.onNodeWithText(string(R.string.next))

    private fun enterServer(url: String) = field(R.string.server_url).performTextReplacement(url)

    private fun awaitText(text: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `continue needs a valid address`() {
        enterServer("not an address")

        continueButton().assertIsNotEnabled()

        enterServer(app.serverUrl)

        continueButton().assertIsEnabled()
    }

    @Test
    fun `continue needs a list name`() {
        enterServer(app.serverUrl)
        field(R.string.list_name).performTextReplacement(" ")

        continueButton().assertIsNotEnabled()
    }

    @Test
    fun `basic server shows the credential fields with a hidden password`() {
        enterServer(app.serverUrl)
        app.server.enqueue(MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Basic").build())

        continueButton().performClick()

        awaitText(string(R.string.onboarding_basic_hint))
        field(R.string.api_user_name).assertIsDisplayed()
        field(R.string.api_password).performTextReplacement("hunter2")
        field(R.string.api_password).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
    }

    @Test
    fun `oidc server offers single sign on`() {
        enterServer(app.serverUrl)
        app.server.enqueue(MockResponse.Builder().code(200).body("""{"mode":"oidc"}""").build())

        continueButton().performClick()

        awaitText(string(R.string.onboarding_oidc_hint))
        composeRule.onNodeWithText(string(R.string.sign_in)).assertIsEnabled()
    }

    @Test
    fun `unreachable server shows an error`() {
        enterServer(app.serverUrl)
        app.server.close()

        continueButton().performClick()

        awaitText(string(R.string.server_unreachable))
    }
}
