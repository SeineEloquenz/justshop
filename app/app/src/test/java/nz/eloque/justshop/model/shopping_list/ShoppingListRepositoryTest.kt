package nz.eloque.justshop.model.shopping_list

import nz.eloque.justshop.testing.ServerSocket
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.item
import okhttp3.WebSocket
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShoppingListRepositoryTest {

    private val app = TestApp()
    private val server = app.server
    private val repository = app.repository

    @Before
    fun setUp() = app.onboard()

    @After
    fun tearDown() = app.close()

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
