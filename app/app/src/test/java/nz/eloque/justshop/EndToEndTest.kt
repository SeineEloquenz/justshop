package nz.eloque.justshop

import kotlinx.coroutines.runBlocking
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.testing.TestApp
import nz.eloque.justshop.testing.awaitFirst
import nz.eloque.justshop.testing.item
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit

/** Runs the app's model layer against the real backend binary named by `JUSTSHOP_BACKEND`. */
@RunWith(RobolectricTestRunner::class)
class EndToEndTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val backendBinary = System.getenv("JUSTSHOP_BACKEND")?.let(::File)
    private lateinit var backend: Process
    private lateinit var app: TestApp

    @Before
    fun setUp() {
        assumeTrue("JUSTSHOP_BACKEND is not set", backendBinary?.canExecute() == true)
        val port = ServerSocket(0).use { it.localPort }
        backend = ProcessBuilder(
            backendBinary!!.path,
            "--listen", "127.0.0.1:$port",
            "--state-file", folder.newFile("state.json").also { it.delete() }.path,
            "--session-file", folder.newFile("sessions.json").also { it.delete() }.path,
        ).inheritIO().start()
        awaitPort(port)
        app = TestApp()
        app.authStore.completeOnboarding("http://127.0.0.1:$port", "e2e", AuthMode.NONE)
    }

    @After
    fun tearDown() {
        if (::app.isInitialized) app.close()
        if (::backend.isInitialized) {
            backend.destroy()
            backend.waitFor(5, TimeUnit.SECONDS)
        }
    }

    private fun awaitPort(port: Int) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { Socket("127.0.0.1", port).close() }.isSuccess) return
            Thread.sleep(100)
        }
        error("Backend did not start listening on $port")
    }

    @Test
    fun `items round trip through the backend`() {
        val repository = app.repository
        repository.connect()
        app.api.connected.awaitFirst { it }
        repository.items.awaitFirst { it.isEmpty() }

        val milk = item("Milk", timestamp = 1)
        val eggs = item("Eggs", timestamp = 2)
        runBlocking {
            check(repository.update(milk))
            check(repository.update(eggs))
        }
        repository.items.awaitFirst { it == listOf(milk, eggs) }

        runBlocking { check(repository.update(milk.copy(checked = true))) }
        repository.items.awaitFirst { it == listOf(milk.copy(checked = true), eggs) }

        runBlocking { repository.deleteChecked() }
        repository.items.awaitFirst { it == listOf(eggs) }
    }
}
