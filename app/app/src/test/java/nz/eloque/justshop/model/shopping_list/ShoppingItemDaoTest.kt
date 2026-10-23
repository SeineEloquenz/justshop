package nz.eloque.justshop.model.shopping_list

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import nz.eloque.justshop.model.ShoppingDb
import nz.eloque.justshop.testing.inMemoryDb
import nz.eloque.justshop.testing.item
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShoppingItemDaoTest {

    private lateinit var db: ShoppingDb
    private lateinit var dao: ShoppingItemDao

    @Before
    fun setUp() {
        db = inMemoryDb()
        dao = db.shoppingItemDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `items are ordered by timestamp`() = runTest {
        val late = item("Late", timestamp = 30)
        val early = item("Early", timestamp = 10)
        val middle = item("Middle", timestamp = 20)
        dao.insert(listOf(late, early, middle))

        assertEquals(listOf(early, middle, late), dao.all().first())
    }

    @Test
    fun `replaceAll inserts updates and removes`() = runTest {
        val kept = item("Kept", timestamp = 1)
        val removed = item("Removed", timestamp = 2)
        dao.insert(listOf(kept, removed))

        val updated = kept.copy(checked = true)
        val added = item("Added", timestamp = 3)
        dao.replaceAll(listOf(updated, added))

        assertEquals(listOf(updated, added), dao.all().first())
    }

    @Test
    fun `replaceAll with an empty list clears the table`() = runTest {
        dao.insert(listOf(item("A"), item("B")))

        dao.replaceAll(emptyList())

        assertEquals(emptyList<ShoppingItem>(), dao.all().first())
    }

    @Test
    fun `insert replaces an item with the same id`() = runTest {
        val original = item("Bread")
        dao.insert(listOf(original))

        val renamed = original.copy(content = "Sourdough")
        dao.insert(listOf(renamed))

        assertEquals(listOf(renamed), dao.all().first())
    }
}
