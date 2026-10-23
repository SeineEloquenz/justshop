package nz.eloque.justshop.model.api

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.model.auth.AuthStore
import nz.eloque.justshop.testing.testContext
import nz.eloque.justshop.testing.testPrefs
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthInterceptorTest {

    private val server = MockWebServer()
    private lateinit var authStore: AuthStore
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server.start()
        authStore = AuthStore(testContext(), testPrefs())
        client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(authStore)).build()
    }

    @After
    fun tearDown() = server.close()

    private fun call(code: Int = 200): String? {
        server.enqueue(MockResponse.Builder().code(code).build())
        client.newCall(Request.Builder().url(server.url("/v2/update")).build()).execute().close()
        return server.takeRequest().headers["Authorization"]
    }

    @Test
    fun `basic mode sends credentials`() {
        authStore.completeOnboarding(server.url("/").toString(), "home", AuthMode.BASIC, "bob", "hunter2")

        assertEquals(Credentials.basic("bob", "hunter2"), call())
    }

    @Test
    fun `basic mode without a password sends no credentials`() {
        authStore.completeOnboarding(server.url("/").toString(), "home", AuthMode.BASIC, "bob", "")

        assertNull(call())
    }

    @Test
    fun `oidc mode sends the session token`() {
        authStore.completeOnboarding(server.url("/").toString(), "home", AuthMode.OIDC)
        authStore.storeSession("token-1", "alice")

        assertEquals("Bearer token-1", call())
    }

    @Test
    fun `no authentication sends no header`() {
        authStore.completeOnboarding(server.url("/").toString(), "home", AuthMode.NONE)

        assertNull(call())
    }

    @Test
    fun `unauthorized response in oidc mode requires sign in`() {
        authStore.completeOnboarding(server.url("/").toString(), "home", AuthMode.OIDC)
        authStore.storeSession("token-1", "alice")

        call(401)

        assertTrue(authStore.signInRequired.value)
        assertNull(authStore.sessionToken)
    }

    @Test
    fun `unauthorized response in basic mode keeps the credentials`() {
        authStore.completeOnboarding(server.url("/").toString(), "home", AuthMode.BASIC, "bob", "hunter2")

        call(401)

        assertFalse(authStore.signInRequired.value)
        assertEquals("bob", authStore.basicUser)
    }
}
