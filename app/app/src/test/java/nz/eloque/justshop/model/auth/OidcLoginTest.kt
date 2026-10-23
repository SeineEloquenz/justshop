package nz.eloque.justshop.model.auth

import android.net.Uri
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import nz.eloque.justshop.testing.testContext
import nz.eloque.justshop.testing.testPrefs
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class OidcLoginTest {

    private val server = MockWebServer()
    private lateinit var authStore: AuthStore
    private lateinit var oidcLogin: OidcLogin
    private val redirectUri = "${testContext().packageName}://oauth"

    @Before
    fun setUp() {
        server.start()
        authStore = AuthStore(testContext(), testPrefs())
        oidcLogin = OidcLogin(testContext(), authStore, OkHttpClient())
    }

    @After
    fun tearDown() = server.close()

    private val serverUrl get() = server.url("/").toString().trimEnd('/')

    private fun respond(code: Int = 200, body: String = "", headers: Map<String, String> = emptyMap()) {
        val response = MockResponse.Builder().code(code).body(body)
        headers.forEach { (name, value) -> response.addHeader(name, value) }
        server.enqueue(response.build())
    }

    private fun callback(vararg params: Pair<String, String>): Uri {
        val builder = Uri.parse(redirectUri).buildUpon()
        params.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
        return builder.build()
    }

    private fun startLogin(listName: String? = null): PendingLogin {
        respond(body = """{"url":"https://idp.example/login"}""")
        runBlocking { oidcLogin.start(serverUrl, listName) }
        server.takeRequest()
        val pending = authStore.takePendingLogin()!!
        authStore.storePendingLogin(pending)
        return pending
    }

    @Test
    fun `server reporting oidc selects oidc`() = runTest {
        respond(body = """{"mode":"oidc"}""")

        assertEquals(AuthMode.OIDC, oidcLogin.authMode(serverUrl))
        assertEquals("/v2/auth-config", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `server reporting any other mode selects no authentication`() = runTest {
        respond(body = """{"mode":"none"}""")

        assertEquals(AuthMode.NONE, oidcLogin.authMode(serverUrl))
    }

    @Test
    fun `proxy asking for basic credentials selects basic`() = runTest {
        respond(code = 401, headers = mapOf("WWW-Authenticate" to "Basic realm=\"shop\""))

        assertEquals(AuthMode.BASIC, oidcLogin.authMode(serverUrl))
    }

    @Test
    fun `server error fails the check`() {
        respond(code = 500)

        assertThrows(IOException::class.java) { runBlocking { oidcLogin.authMode(serverUrl) } }
    }

    @Test
    fun `trailing slash in the server address is ignored`() = runTest {
        respond(body = """{"mode":"none"}""")

        oidcLogin.authMode("$serverUrl/")

        assertEquals("/v2/auth-config", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `start sends a pkce challenge for the stored verifier`() = runTest {
        respond(body = """{"url":"https://idp.example/login"}""")

        val url = oidcLogin.start(serverUrl)

        assertEquals(Uri.parse("https://idp.example/login"), url)
        val request = server.takeRequest()
        assertEquals("/v2/auth/oidc/start", request.url.encodedPath)
        val body = JSONObject(request.body!!.utf8())
        val pending = authStore.takePendingLogin()!!
        assertEquals(redirectUri, body.getString("redirect_uri"))
        assertEquals(pending.state, body.getString("state"))
        assertEquals(pending.nonce, body.getString("nonce"))
        val expectedChallenge = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(pending.codeVerifier.toByteArray()))
        assertEquals(expectedChallenge, body.getString("code_challenge"))
    }

    @Test
    fun `failed start stores no pending login`() {
        respond(code = 500)

        assertThrows(LoginException::class.java) { runBlocking { oidcLogin.start(serverUrl) } }
        assertNull(authStore.takePendingLogin())
    }

    @Test
    fun `finish without a login in progress fails`() {
        assertThrows(LoginException::class.java) {
            runBlocking { oidcLogin.finish(callback("state" to "s", "code" to "c")) }
        }
    }

    @Test
    fun `finish with a different state fails`() {
        startLogin()

        assertThrows(LoginException::class.java) {
            runBlocking { oidcLogin.finish(callback("state" to "forged", "code" to "c")) }
        }
        assertEquals("only the start request reaches the server", 1, server.requestCount)
    }

    @Test
    fun `finish with a provider error fails`() {
        val pending = startLogin()

        val error = assertThrows(LoginException::class.java) {
            runBlocking { oidcLogin.finish(callback("state" to pending.state, "error" to "access_denied")) }
        }
        assertEquals("access_denied", error.message)
    }

    @Test
    fun `finish without a code fails`() {
        val pending = startLogin()

        assertThrows(LoginException::class.java) {
            runBlocking { oidcLogin.finish(callback("state" to pending.state)) }
        }
    }

    @Test
    fun `successful finish stores the session`() = runTest {
        val pending = startLogin()
        respond(body = """{"token":"token-1","user":"alice"}""")

        oidcLogin.finish(callback("state" to pending.state, "code" to "auth-code"))

        val body = JSONObject(server.takeRequest().body!!.utf8())
        assertEquals("auth-code", body.getString("code"))
        assertEquals(pending.codeVerifier, body.getString("code_verifier"))
        assertEquals(pending.nonce, body.getString("nonce"))
        assertEquals(redirectUri, body.getString("redirect_uri"))
        assertEquals("token-1", authStore.sessionToken)
        assertEquals("alice", authStore.oidcUser)
        assertFalse(authStore.onboarded.value)
    }

    @Test
    fun `finish started from onboarding completes onboarding`() = runTest {
        val pending = startLogin(listName = "home")
        respond(body = """{"token":"token-1","user":"alice"}""")

        oidcLogin.finish(callback("state" to pending.state, "code" to "auth-code"))

        assertTrue(authStore.onboarded.value)
        assertEquals(AuthMode.OIDC, authStore.authMode)
        assertEquals("home", authStore.connection.value.listName)
        assertTrue(authStore.canConnect)
    }

    @Test
    fun `logout revokes the session on the server`() = runTest {
        authStore.completeOnboarding(serverUrl, "home", AuthMode.OIDC)
        authStore.storeSession("token-1", "alice")
        respond()

        oidcLogin.logout()

        val request = server.takeRequest()
        assertEquals("/v2/auth/logout", request.url.encodedPath)
        assertEquals("Bearer token-1", request.headers["Authorization"])
    }

    @Test
    fun `logout without a session sends nothing`() = runTest {
        authStore.completeOnboarding(serverUrl, "home", AuthMode.OIDC)

        oidcLogin.logout()

        assertEquals(0, server.requestCount)
    }

    @Test
    fun `logout ignores an unreachable server`() = runTest {
        authStore.completeOnboarding(serverUrl, "home", AuthMode.OIDC)
        authStore.storeSession("token-1", "alice")
        server.close()

        oidcLogin.logout()
    }
}
