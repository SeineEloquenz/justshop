package nz.eloque.justshop.testing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import mockwebserver3.MockWebServer
import nz.eloque.justshop.model.api.ShoppingListApi
import nz.eloque.justshop.model.auth.AuthMode
import nz.eloque.justshop.model.auth.AuthStore
import nz.eloque.justshop.model.auth.OidcLogin
import nz.eloque.justshop.model.shopping_list.ShoppingListRepository
import okhttp3.OkHttpClient

/** The app's object graph wired against a test server and an in-memory database. */
class TestApp : AutoCloseable {
    val server = MockWebServer().apply { start() }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = inMemoryDb()
    val prefs = testPrefs()
    val authStore = AuthStore(testContext(), prefs)
    val oidcLogin = OidcLogin(testContext(), authStore, OkHttpClient())
    val api = ShoppingListApi(prefs, authStore, OkHttpClient(), scope)
    // Lazy because the repository becomes the only collector of api.listUpdates once created.
    val repository by lazy { ShoppingListRepository(db.shoppingItemDao(), api, scope) }

    val serverUrl: String get() = server.url("/").toString().trimEnd('/')

    fun onboard(mode: AuthMode = AuthMode.NONE, listName: String = "home") =
        authStore.completeOnboarding(serverUrl, listName, mode)

    override fun close() {
        api.disconnect()
        scope.cancel()
        db.close()
        server.close()
    }
}
