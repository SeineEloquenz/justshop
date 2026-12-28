package nz.eloque.justshop.ui.shopping_list

import android.os.Looper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import nz.eloque.justshop.R
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.model.shopping_list.ShoppingItem
import nz.eloque.justshop.testing.ServerSocket
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.item
import nz.eloque.justshop.testing.string
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
class ShoppingListViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = TestApp()

    @After
    fun tearDown() = app.close()

    private fun show(vararg items: ShoppingItem) {
        runBlocking { app.db.shoppingItemDao().insert(items.toList()) }
        val viewModel = ShoppingListViewModel(app.repository, app.authStore, app.oidcLogin)
        composeRule.setContent {
            ShoppingListView(viewModel, TopAppBarDefaults.pinnedScrollBehavior())
        }
    }

    private fun awaitText(text: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun sentItem(): ShoppingItem {
        val request = app.server.takeRequest(5, TimeUnit.SECONDS) ?: error("No update was sent")
        return ShoppingItem.fromJson(JSONObject(request.body!!.utf8()))
    }

    @Test
    fun `items are listed`() {
        app.onboard()

        show(item("Milk", timestamp = 1), item("Eggs", timestamp = 2))

        awaitText("Milk")
        awaitText("Eggs")
    }

    @Test
    fun `tapping an item checks it`() {
        app.onboard()
        val milk = item("Milk")
        show(milk)
        app.server.enqueue(MockResponse.Builder().code(200).build())
        awaitText("Milk")

        composeRule.onNodeWithText("Milk").performClick()

        assertEquals(milk.copy(checked = true), sentItem())
    }

    @Test
    fun `long press edits an item`() {
        app.onboard()
        val milk = item("Milk")
        show(milk)
        app.server.enqueue(MockResponse.Builder().code(200).build())
        awaitText("Milk")

        composeRule.onNodeWithText("Milk").performTouchInput { longClick() }
        val editField = composeRule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        editField.performTextReplacement("Oat milk")
        editField.performImeAction()

        assertEquals(milk.copy(content = "Oat milk"), sentItem())
    }

    @Test
    fun `submitting the add field adds an unchecked item`() {
        app.onboard()
        show()
        app.server.enqueue(MockResponse.Builder().code(200).build())

        val addField = composeRule.onNode(hasSetTextAction() and hasText(string(R.string.item)))
        addField.performTextReplacement("Bread")
        addField.performImeAction()

        val sent = sentItem()
        assertEquals("Bread", sent.content)
        assertEquals(false, sent.checked)
    }

    private fun awaitNoText(text: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()
    }

    @Test
    fun `offline banner is shown until the connection opens`() {
        app.onboard()
        show()
        awaitText(string(R.string.offline))

        app.server.enqueue(ServerSocket().response)
        app.repository.connect()
        app.api.connected.awaitFirst { it }

        awaitNoText(string(R.string.offline))
    }

    @Test
    fun `offline banner appears when the connection is lost`() {
        app.onboard()
        app.server.enqueue(ServerSocket().response)
        app.repository.connect()
        app.api.connected.awaitFirst { it }
        show()
        composeRule.mainClock.advanceTimeBy(5_000)
        composeRule.onNodeWithText(string(R.string.offline)).assertDoesNotExist()

        app.repository.disconnect()

        awaitText(string(R.string.offline))
    }

    @Test
    fun `signed out oidc user is asked to sign in`() {
        app.onboard(AuthMode.OIDC)

        show()

        awaitText(string(R.string.sign_in_required))
        app.server.enqueue(MockResponse.Builder().code(200).body("""{"url":"https://idp.example/login"}""").build())
        composeRule.onNodeWithText(string(R.string.sign_in)).performClick()

        val request = app.server.takeRequest(5, TimeUnit.SECONDS) ?: error("No login was started")
        assertEquals("/v2/auth/oidc/start", request.url.encodedPath)
    }

    @Test
    fun `failed sign in shows a message`() {
        app.onboard(AuthMode.OIDC)
        show()
        awaitText(string(R.string.sign_in_required))
        app.server.enqueue(MockResponse.Builder().code(500).build())

        composeRule.onNodeWithText(string(R.string.sign_in)).performClick()

        composeRule.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ShadowToast.getTextOfLatestToast() == string(R.string.login_failed)
        }
    }
}
