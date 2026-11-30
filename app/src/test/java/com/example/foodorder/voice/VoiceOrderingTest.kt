package com.example.foodorder.voice

import com.example.foodorder.model.Fulfillment
import com.example.foodorder.model.MenuItem
import com.example.foodorder.model.SAMPLE_STORES
import com.example.foodorder.model.StoreState
import com.example.foodorder.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceOrderingTest {
    private val menu = listOf(
        MenuItem("burger", "Cheeseburger", 8.99, true),
        MenuItem("fries", "Fries", 3.49, true),
        MenuItem("chicken", "Chicken Sandwich", 9.49, false),
        MenuItem("pizza", "Margherita Pizza", 12.00, true),
        MenuItem("salad", "Caesar Salad", 7.50, false),
        MenuItem("coffee", "Iced Coffee", 4.25, true),
        MenuItem("shake", "Chocolate Shake", 5.25, false),
        MenuItem("tacos", "Fish Tacos", 10.75, true),
    )
    private val wallets = listOf(
        Wallet("gpay", "Google Pay", 45.00),
        Wallet("corporate", "Corporate Card", 250.00),
        Wallet("gift", "Gift Card", 12.50),
    )
    private val state = StoreState(menu, emptyList(), wallets, "gpay")

    private fun item(q: String) = VoiceOrdering.resolveItem(menu, q).id

    @Test fun `matches spoken item names`() {
        assertEquals("burger", item("cheeseburgers"))
        assertEquals("burger", item("burger"))
        assertEquals("fries", item("french fries"))
        assertEquals("fries", item("fry"))
        assertEquals("pizza", item("a pizza"))
        assertEquals("tacos", item("fish taco"))
        assertEquals("coffee", item("Iced coffee"))
        assertEquals("shake", item("chocolate milkshake"))
        assertEquals("chicken", item("chicken"))
    }

    @Test fun `unknown item lists the menu`() {
        val e = assertThrows(VoiceOrderException::class.java) { item("sushi") }
        assertEquals(VoiceOrderException.Kind.NOT_FOUND, e.kind)
        assertTrue(e.message!!.contains("Cheeseburger"))
    }

    @Test fun `ambiguous item asks user`() {
        val e = assertThrows(VoiceOrderException::class.java) { item("salad sandwich") }
        assertEquals(VoiceOrderException.Kind.INVALID_ARGUMENT, e.kind)
    }

    @Test fun `merges duplicate lines and defaults omitted quantity to one`() {
        val lines = VoiceOrdering.resolveLines(menu, listOf("burger" to 2, "fries" to 0, "cheeseburger" to 1))
        assertEquals(listOf("burger" to 3, "fries" to 1), lines.map { it.item.id to it.qty })
    }

    @Test fun `rejects silly quantities`() {
        assertThrows(VoiceOrderException::class.java) { VoiceOrdering.resolveLines(menu, listOf("burger" to 50)) }
        assertThrows(VoiceOrderException::class.java) { VoiceOrdering.resolveLines(menu, listOf("burger" to -1)) }
    }

    @Test fun `resolves payment methods`() {
        assertEquals("gpay", VoiceOrdering.resolveWallet(state, null).id)
        assertEquals("gift", VoiceOrdering.resolveWallet(state, "gift card").id)
        assertEquals("corporate", VoiceOrdering.resolveWallet(state, "my corporate").id)
        assertThrows(VoiceOrderException::class.java) { VoiceOrdering.resolveWallet(state, "card") }
    }

    @Test fun `parses fulfillment`() {
        assertEquals(Fulfillment.DELIVERY, VoiceOrdering.parseFulfillment("DELIVERY"))
        assertEquals(Fulfillment.STORESIDE_PICKUP, VoiceOrdering.parseFulfillment("STORESIDE_PICKUP"))
        assertEquals(Fulfillment.STORESIDE_PICKUP, VoiceOrdering.parseFulfillment("bring it to my car"))
        assertThrows(VoiceOrderException::class.java) { VoiceOrdering.parseFulfillment("") }
    }

    @Test fun `low balance suggests wallets that can pay`() {
        val e = assertThrows(VoiceOrderException::class.java) {
            VoiceOrdering.quote(state, listOf("pizza" to 2), "DELIVERY", "gift card")
        }
        assertTrue(e.message!!.contains("Google Pay, Corporate Card"))
    }

    @Test fun `quote is single use and expires`() {
        val book = QuoteBook(ttlMillis = 1_000)
        val lines = VoiceOrdering.resolveLines(menu, listOf("burger" to 1))
        val q = book.issue(lines, Fulfillment.DELIVERY, wallets[0], now = 0)
        assertEquals(8.99, q.total, 0.0)
        assertEquals(q, book.redeem(q.id, now = 500))
        assertThrows(VoiceOrderException::class.java) { book.redeem(q.id, now = 600) } // already used

        val q2 = book.issue(lines, Fulfillment.DELIVERY, wallets[0], now = 0)
        val e = assertThrows(VoiceOrderException::class.java) { book.redeem(q2.id, now = 1_000) }
        assertEquals(VoiceOrderException.Kind.INVALID_ARGUMENT, e.kind)
    }

    @Test fun `pickup defaults to nearest store and matches spoken areas`() {
        assertEquals(SAMPLE_STORES.first().id, VoiceOrdering.resolveStore(SAMPLE_STORES, null).id)
        assertEquals("ind", VoiceOrdering.resolveStore(SAMPLE_STORES, "indiranagar").id)
        assertEquals("mgr", VoiceOrdering.resolveStore(SAMPLE_STORES, "DriveBite MG Road").id)
        val e = assertThrows(VoiceOrderException::class.java) { VoiceOrdering.resolveStore(SAMPLE_STORES, "Mysore") }
        assertEquals(VoiceOrderException.Kind.NOT_FOUND, e.kind)
    }

    @Test fun `stores are sorted nearest first`() {
        assertEquals(SAMPLE_STORES.sortedBy { it.distanceKm }, SAMPLE_STORES)
        assertEquals("kor", SAMPLE_STORES.first().id)
    }

    @Test fun `pickup quote carries the store, delivery does not`() {
        val pickup = VoiceOrdering.quote(state, listOf("burger" to 1), "STORESIDE_PICKUP", null, storeQuery = "HSR")
        assertEquals("hsr", pickup.storeId)
        val delivery = VoiceOrdering.quote(state, listOf("burger" to 1), "DELIVERY", null, storeQuery = "HSR")
        assertEquals(null, delivery.storeId)
    }
}
