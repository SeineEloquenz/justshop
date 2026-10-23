package nz.eloque.justshop.model.auth

import android.content.Context
import androidx.core.content.edit
import nz.eloque.justshop.Preferences
import nz.eloque.justshop.testing.testContext
import nz.eloque.justshop.testing.testPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthStoreTest {

    private val prefs = testPrefs()
    private val secrets = testContext().getSharedPreferences(AuthStore.SECRETS_FILE, Context.MODE_PRIVATE)

    private fun store() = AuthStore(testContext(), prefs)

    @Test
    fun `fresh install is not onboarded`() {
        val store = store()

        assertFalse(store.onboarded.value)
        assertFalse(store.canConnect)
        assertEquals(Connection(), store.connection.value)
    }

    @Test
    fun `legacy install without credentials migrates to no authentication`() {
        prefs.edit {
            putString(Preferences.SERVER_URL, "https://shop.example")
            putString(Preferences.LIST_NAME, "home")
        }

        val store = store()

        assertTrue(store.onboarded.value)
        assertEquals(AuthMode.NONE, store.authMode)
        assertEquals(Connection("https://shop.example", "home", AuthMode.NONE, ""), store.connection.value)
    }

    @Test
    fun `legacy credentials move to the secrets file`() {
        prefs.edit {
            putString(Preferences.SERVER_URL, "https://shop.example")
            putString(Preferences.USER_NAME, "bob")
            putString(Preferences.PASSWORD, "hunter2")
        }

        val store = store()

        assertEquals(AuthMode.BASIC, store.authMode)
        assertEquals("bob", store.basicUser)
        assertEquals("hunter2", store.basicPassword)
        assertFalse(prefs.contains(Preferences.USER_NAME))
        assertFalse(prefs.contains(Preferences.PASSWORD))
    }

    @Test
    fun `onboarded install is not migrated again`() {
        prefs.edit {
            putString(Preferences.SERVER_URL, "https://shop.example")
            putString(Preferences.AUTH_MODE, AuthMode.OIDC.name)
            putBoolean(Preferences.ONBOARDED, true)
        }

        assertEquals(AuthMode.OIDC, store().authMode)
    }

    @Test
    fun `unknown auth mode falls back to none`() {
        prefs.edit { putString(Preferences.AUTH_MODE, "KERBEROS") }

        assertEquals(AuthMode.NONE, store().authMode)
    }

    @Test
    fun `completing onboarding without authentication allows connecting`() {
        val store = store()

        store.completeOnboarding("https://shop.example", "home", AuthMode.NONE)

        assertTrue(store.onboarded.value)
        assertFalse(store.signInRequired.value)
        assertTrue(store.canConnect)
        assertEquals(Connection("https://shop.example", "home", AuthMode.NONE, ""), store.connection.value)
    }

    @Test
    fun `completing onboarding with basic authentication stores the credentials`() {
        val store = store()

        store.completeOnboarding("https://shop.example", "home", AuthMode.BASIC, "bob", "hunter2")

        assertEquals("bob", store.basicUser)
        assertEquals("hunter2", store.basicPassword)
        assertEquals("bob", store.connection.value.userName)
    }

    @Test
    fun `completing onboarding with oidc and no session requires sign in`() {
        val store = store()

        store.completeOnboarding("https://shop.example", "home", AuthMode.OIDC)

        assertTrue(store.signInRequired.value)
        assertFalse(store.canConnect)
    }

    @Test
    fun `storing a session ends the sign in requirement`() {
        val store = store()
        store.completeOnboarding("https://shop.example", "home", AuthMode.OIDC)

        store.storeSession("token-1", "alice")

        assertFalse(store.signInRequired.value)
        assertEquals("token-1", store.sessionToken)
        assertEquals("alice", store.connection.value.userName)
    }

    @Test
    fun `rejecting the current token requires sign in`() {
        val store = store()
        store.completeOnboarding("https://shop.example", "home", AuthMode.OIDC)
        store.storeSession("token-1", "alice")

        store.markSignInRequired("token-1")

        assertNull(store.sessionToken)
        assertTrue(store.signInRequired.value)
    }

    @Test
    fun `rejecting a replaced token keeps the newer session`() {
        val store = store()
        store.completeOnboarding("https://shop.example", "home", AuthMode.OIDC)
        store.storeSession("token-2", "alice")

        store.markSignInRequired("token-1")

        assertEquals("token-2", store.sessionToken)
        assertFalse(store.signInRequired.value)
    }

    @Test
    fun `pending login can be taken exactly once`() {
        val store = store()
        val login = PendingLogin("state", "nonce", "verifier", "https://shop.example", null)
        store.storePendingLogin(login)

        assertEquals(login, store.takePendingLogin())
        assertNull(store.takePendingLogin())
    }

    @Test
    fun `incomplete pending login is ignored`() {
        val store = store()
        secrets.edit(commit = true) { putString("pendingState", "state") }

        assertNull(store.takePendingLogin())
    }

    @Test
    fun `updating the list name publishes it`() {
        val store = store()
        store.completeOnboarding("https://shop.example", "home", AuthMode.NONE)

        store.updateListName("office")

        assertEquals("office", store.connection.value.listName)
        assertEquals("office", prefs.getString(Preferences.LIST_NAME, null))
    }

    @Test
    fun `reset clears credentials but keeps the server and list for onboarding`() {
        val store = store()
        store.completeOnboarding("https://shop.example", "home", AuthMode.BASIC, "bob", "hunter2")

        store.reset()

        assertFalse(store.onboarded.value)
        assertEquals(AuthMode.NONE, store.authMode)
        assertEquals("", store.basicUser)
        assertEquals("https://shop.example", store.serverUrl)
        assertEquals("home", store.connection.value.listName)
    }
}
