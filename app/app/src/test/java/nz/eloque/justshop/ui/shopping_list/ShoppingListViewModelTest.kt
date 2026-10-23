package nz.eloque.justshop.ui.shopping_list

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import mockwebserver3.MockResponse
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.testing.MainDispatcherRule
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.item
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShoppingListViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val app = TestApp()
    private lateinit var viewModel: ShoppingListViewModel

    @Before
    fun setUp() {
        app.onboard()
        viewModel = ShoppingListViewModel(app.repository, app.authStore, app.oidcLogin)
    }

    @After
    fun tearDown() = app.close()

    @Test
    fun `items mirror the database`() {
        val milk = item("Milk", timestamp = 1)
        runBlocking { app.db.shoppingItemDao().insert(listOf(milk)) }

        viewModel.items.awaitFirst { it == listOf(milk) }
    }

    @Test
    fun `rejected update is reported`() {
        app.server.enqueue(MockResponse.Builder().code(500).build())

        viewModel.updateItem(item("Milk"))

        viewModel.updateFailed.awaitFirst { true }
    }

    @Test
    fun `accepted update is not reported`() = runBlocking {
        app.server.enqueue(MockResponse.Builder().code(200).build())

        viewModel.updateItem(item("Milk"))

        app.server.takeRequest()
        assertNull(withTimeoutOrNull(500) { viewModel.updateFailed.first() })
    }

    @Test
    fun `sign in publishes the login page`() {
        app.onboard(AuthMode.OIDC)
        app.server.enqueue(MockResponse.Builder().code(200).body("""{"url":"https://idp.example/login"}""").build())

        viewModel.signIn()

        assertEquals("https://idp.example/login", viewModel.loginUrl.awaitFirst { it != null }.toString())
        viewModel.loginLaunched()
        assertNull(viewModel.loginUrl.value)
    }

    // Documents current behaviour: a failed sign in is only logged, the user sees nothing.
    @Test
    fun `failed sign in publishes nothing`() = runBlocking {
        app.onboard(AuthMode.OIDC)
        app.server.enqueue(MockResponse.Builder().code(500).build())

        viewModel.signIn()

        app.server.takeRequest()
        assertNull(withTimeoutOrNull(500) { viewModel.loginUrl.first { it != null } })
    }
}
