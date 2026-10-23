package nz.eloque.justshop.model.api

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.model.auth.AuthStore
import nz.eloque.justshop.model.shopping_list.ShoppingItem
import nz.eloque.justshop.testing.ServerSocket
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.item
import nz.eloque.justshop.testing.testContext
import nz.eloque.justshop.testing.testPrefs
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class ShoppingListApiTest {

    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var authStore: AuthStore
    private lateinit var api: ShoppingListApi

    @Before
    fun setUp() {
        server.start()
        authStore = AuthStore(testContext(), testPrefs())
        api = ShoppingListApi(testPrefs(), authStore, OkHttpClient(), scope)
    }

    @After
    fun tearDown() {
        api.disconnect()
        scope.cancel()
        server.close()
    }

    private fun onboard() =
        authStore.completeOnboarding(server.url("/").toString().trimEnd('/'), "home", AuthMode.NONE)

    @Test
    fun `update posts the item to the current list`() = runBlocking {
        onboard()
        val milk = item("Milk", timestamp = 5)
        server.enqueue(MockResponse.Builder().code(200).build())

        assertTrue(api.update(milk))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v2/update", request.url.encodedPath)
        assertEquals("home", request.url.queryParameter("list_name"))
        assertEquals(milk, ShoppingItem.fromJson(JSONObject(request.body!!.utf8())))
    }

    @Test
    fun `update reports a rejected change`() = runBlocking {
        onboard()
        server.enqueue(MockResponse.Builder().code(500).build())

        assertFalse(api.update(item("Milk")))
    }

    @Test
    fun `update reports an unreachable server`() = runBlocking {
        onboard()
        server.close()

        assertFalse(api.update(item("Milk")))
    }

    @Test
    fun `delete checked calls the server`() = runBlocking {
        onboard()
        server.enqueue(MockResponse.Builder().code(200).build())

        api.deleteChecked()

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/v2/delete-checked", request.url.encodedPath)
        assertEquals("home", request.url.queryParameter("list_name"))
    }

    @Test
    fun `connecting opens the list socket`() {
        onboard()
        val socket = ServerSocket()
        server.enqueue(socket.response)

        api.connect()

        socket.awaitOpen()
        api.connected.awaitFirst { it }
        val request = server.takeRequest()
        assertEquals("/v2/ws", request.url.encodedPath)
        assertEquals("home", request.url.queryParameter("list_name"))
    }

    @Test
    fun `server pushes arrive as list updates`() {
        onboard()
        val socket = ServerSocket()
        server.enqueue(socket.response)
        api.connect()
        val milk = item("Milk", timestamp = 1)

        socket.awaitOpen().send("""{"${milk.id}":${milk.toJson()}}""")

        assertEquals(listOf(milk), api.listUpdates.awaitFirst { true })
    }

    @Test
    fun `closed socket reconnects`() {
        onboard()
        val first = ServerSocket()
        val second = ServerSocket()
        server.enqueue(first.response)
        server.enqueue(second.response)
        api.connect()
        api.connected.awaitFirst { it }

        first.awaitOpen().close(1000, "restart")

        api.connected.awaitFirst { !it }
        second.awaitOpen()
        api.connected.awaitFirst { it }
    }

    @Test
    fun `disconnecting stops reconnecting`() {
        onboard()
        val socket = ServerSocket()
        server.enqueue(socket.response)
        api.connect()
        api.connected.awaitFirst { it }

        api.disconnect()

        assertFalse(api.connected.value)
        TimeUnit.MILLISECONDS.sleep(1_500)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `no socket is opened before onboarding`() {
        api.connect()

        TimeUnit.MILLISECONDS.sleep(1_500)
        assertEquals(0, server.requestCount)
    }
}
