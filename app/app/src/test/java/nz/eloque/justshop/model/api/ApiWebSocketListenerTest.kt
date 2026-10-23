package nz.eloque.justshop.model.api

import nz.eloque.justshop.model.shopping_list.ShoppingItem
import nz.eloque.justshop.testing.item
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okio.ByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class ApiWebSocketListenerTest {

    private val socket = object : WebSocket {
        override fun request() = Request.Builder().url("http://localhost/").build()
        override fun queueSize() = 0L
        override fun send(text: String) = true
        override fun send(bytes: ByteString) = true
        override fun close(code: Int, reason: String?) = true
        override fun cancel() {}
    }

    private val connected = mutableListOf<WebSocket>()
    private val lost = mutableListOf<WebSocket>()
    private val updates = mutableListOf<Map<UUID, ShoppingItem>>()

    private val listener = ApiWebSocketListener(
        onConnected = { connected += it },
        onListUpdate = { updates += it },
        onConnectionLoss = { lost += it },
    )

    @Test
    fun `server list is parsed into items by id`() {
        val milk = item("Milk", timestamp = 1)
        val eggs = item("Eggs", checked = true, timestamp = 2)

        listener.onMessage(socket, """{"${milk.id}":${milk.toJson()},"${eggs.id}":${eggs.toJson()}}""")

        assertEquals(listOf(mapOf(milk.id to milk, eggs.id to eggs)), updates)
    }

    @Test
    fun `empty server list is an empty update`() {
        listener.onMessage(socket, "{}")

        assertEquals(listOf(emptyMap<UUID, ShoppingItem>()), updates)
    }

    @Test
    fun `malformed message is ignored`() {
        listener.onMessage(socket, "not json")

        assertEquals(emptyList<Map<UUID, ShoppingItem>>(), updates)
        assertEquals(emptyList<WebSocket>(), lost)
    }

    @Test
    fun `message with an invalid item is ignored as a whole`() {
        val milk = item("Milk")

        listener.onMessage(socket, """{"${milk.id}":${milk.toJson()},"x":{"id":"not-a-uuid","content":"x","checked":false,"timestamp":0}}""")

        assertEquals(emptyList<Map<UUID, ShoppingItem>>(), updates)
    }

    @Test
    fun `open socket is reported as connected`() {
        val response = Response.Builder()
            .request(socket.request())
            .protocol(Protocol.HTTP_1_1)
            .code(101)
            .message("Switching Protocols")
            .build()

        listener.onOpen(socket, response)

        assertSame(socket, connected.single())
    }

    @Test
    fun `failure and closing are reported as connection loss`() {
        listener.onFailure(socket, RuntimeException("boom"), null)
        listener.onClosing(socket, 1000, "bye")

        assertEquals(listOf(socket, socket), lost)
    }
}
