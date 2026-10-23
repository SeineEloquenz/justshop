package nz.eloque.justshop.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import mockwebserver3.MockWebServer
import nz.eloque.justshop.MainActivity
import nz.eloque.justshop.Preferences
import nz.eloque.justshop.R
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.testing.ServerSocket
import nz.eloque.justshop.testing.string
import nz.eloque.justshop.testing.testPrefs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class NavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private val server = MockWebServer()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() {
        scenario?.close()
        server.close()
    }

    private fun onboarded() {
        server.enqueue(ServerSocket().response)
        testPrefs().edit {
            putString(Preferences.SERVER_URL, server.url("/").toString().trimEnd('/'))
            putString(Preferences.LIST_NAME, "home")
            putString(Preferences.AUTH_MODE, AuthMode.NONE.name)
            putBoolean(Preferences.ONBOARDED, true)
        }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun awaitText(text: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun pressBack() = scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun `new install starts at onboarding`() {
        launch()

        awaitText(string(R.string.onboarding_intro))
    }

    @Test
    fun `onboarded install starts at the list`() {
        onboarded()

        launch()

        awaitText(string(R.string.item))
    }

    @Test
    fun `about returns to settings on back`() {
        onboarded()
        launch()

        composeRule.onNode(hasText(string(R.string.settings)) and hasClickAction()).performClick()
        awaitText(string(R.string.change_server))
        composeRule.onNodeWithContentDescription(string(R.string.about)).performClick()
        awaitText(string(R.string.source_code))
        pressBack()

        awaitText(string(R.string.change_server))
    }

    @Test
    fun `changing server returns to onboarding with nothing to go back to`() {
        onboarded()
        launch()

        composeRule.onNode(hasText(string(R.string.settings)) and hasClickAction()).performClick()
        composeRule.onNodeWithText(string(R.string.change_server)).performClick()
        awaitText(string(R.string.onboarding_intro))
        pressBack()

        var finishing = false
        scenario!!.onActivity { finishing = it.isFinishing }
        assertTrue(finishing)
    }
}
