package nz.eloque.justshop.testing

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
