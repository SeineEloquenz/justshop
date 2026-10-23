package nz.eloque.justshop.model.shopping_list

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import mockwebserver3.MockWebServer
import nz.eloque.justshop.model.ShoppingDb
import nz.eloque.justshop.model.api.ShoppingListApi
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.model.auth.AuthStore
import nz.eloque.justshop.testing.ServerSocket
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.inMemoryDb
import nz.eloque.justshop.testing.item
import nz.eloque.justshop.testing.testContext
import nz.eloque.justshop.testing.testPrefs
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShoppingListRepositoryTest {

    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var db: ShoppingDb
    private lateinit var api: ShoppingListApi
    private lateinit var repository: ShoppingListRepository

    @Before
    fun setUp() {
        server.start()
        db = inMemoryDb()
        val authStore = AuthStore(testContext(), testPrefs())
        authStore.completeOnboarding(server.url("/").toString().trimEnd('/'), "home", AuthMode.NONE)
        api = ShoppingListApi(testPrefs(), authStore, OkHttpClient(), scope)
        repository = ShoppingListRepository(db.shoppingItemDao(), api, scope)
    }

    @After
    fun tearDown() {
        repository.disconnect()
        scope.cancel()
        db.close()
        server.close()
    }

    private fun push(socket: WebSocket, vararg items: ShoppingItem) {
        socket.send(items.joinToString(",", "{", "}") { "\"${it.id}\":${it.toJson()}" })
    }

    @Test
    fun `server pushes are mirrored into the database`() {
        val socket = ServerSocket()
        server.enqueue(socket.response)
        repository.connect()
        val milk = item("Milk", timestamp = 1)
        val eggs = item("Eggs", timestamp = 2)

        push(socket.awaitOpen(), milk, eggs)

        repository.items.awaitFirst { it == listOf(milk, eggs) }
    }

    @Test
    fun `latest push replaces the list`() {
        val socket = ServerSocket()
        server.enqueue(socket.response)
        repository.connect()
        val milk = item("Milk", timestamp = 1)
        val eggs = item("Eggs", timestamp = 2)
        val serverSide = socket.awaitOpen()

        push(serverSide, milk, eggs)
        repository.items.awaitFirst { it.size == 2 }
        push(serverSide, eggs.copy(checked = true))

        repository.items.awaitFirst { it == listOf(eggs.copy(checked = true)) }
    }
}
