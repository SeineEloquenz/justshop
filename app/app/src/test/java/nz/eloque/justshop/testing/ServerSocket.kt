package nz.eloque.justshop.testing

import mockwebserver3.MockResponse
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Server side of a WebSocket accepted by a test server. */
class ServerSocket : WebSocketListener() {

    private val opened = LinkedBlockingQueue<WebSocket>()

    val response: MockResponse get() = MockResponse.Builder().webSocketUpgrade(this).build()

    override fun onOpen(webSocket: WebSocket, response: Response) {
        opened.put(webSocket)
    }

    fun awaitOpen(): WebSocket = opened.poll(5, TimeUnit.SECONDS) ?: error("No WebSocket was opened")
}
