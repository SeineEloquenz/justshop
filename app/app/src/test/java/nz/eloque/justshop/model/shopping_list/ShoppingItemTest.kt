package nz.eloque.justshop.model.shopping_list

import nz.eloque.justshop.testing.item
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class ShoppingItemTest {

    @Test
    fun `item survives a round trip through its wire format`() {
        val original = item("Oat milk", checked = true, timestamp = 1_700_000_000_000)

        val parsed = ShoppingItem.fromJson(JSONObject(original.toJson().toString()))

        assertEquals(original, parsed)
    }

    @Test
    fun `id is serialized as a string`() {
        val original = item("Eggs")

        val json = JSONObject(original.toJson().toString())

        assertEquals(original.id.toString(), json.getString("id"))
    }

    @Test(expected = JSONException::class)
    fun `missing field is rejected`() {
        ShoppingItem.fromJson(JSONObject("""{"id":"${UUID.randomUUID()}","content":"x","checked":false}"""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `malformed id is rejected`() {
        ShoppingItem.fromJson(JSONObject("""{"id":"not-a-uuid","content":"x","checked":false,"timestamp":0}"""))
    }
}
