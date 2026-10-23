package nz.eloque.justshop.testing

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nz.eloque.justshop.model.ShoppingDb
import nz.eloque.justshop.model.shopping_list.ShoppingItem
import java.util.UUID

fun testContext(): Context = ApplicationProvider.getApplicationContext()

fun testPrefs(): SharedPreferences = PreferenceManager.getDefaultSharedPreferences(testContext())

fun inMemoryDb(): ShoppingDb = Room.inMemoryDatabaseBuilder(testContext(), ShoppingDb::class.java)
    .allowMainThreadQueries()
    .build()

fun item(content: String, checked: Boolean = false, timestamp: Long = 0, id: UUID = UUID.randomUUID()) =
    ShoppingItem(id, content, checked, timestamp)

/** Waits in real time, for flows fed by OkHttp's threads, where virtual test time would time out at once. */
fun <T> Flow<T>.awaitFirst(timeoutMillis: Long = 5_000, predicate: (T) -> Boolean): T =
    runBlocking { withTimeout(timeoutMillis) { first(predicate) } }

fun string(id: Int, vararg args: Any): String = testContext().getString(id, *args)
