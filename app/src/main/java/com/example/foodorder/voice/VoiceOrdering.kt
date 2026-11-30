package com.example.foodorder.voice

import com.example.foodorder.model.Fulfillment
import com.example.foodorder.model.MenuItem
import com.example.foodorder.model.OrderLine
import com.example.foodorder.model.SAMPLE_STORES
import com.example.foodorder.model.Store
import com.example.foodorder.model.StoreState
import com.example.foodorder.model.Wallet
import com.example.foodorder.model.money
import com.example.foodorder.model.total
import java.util.UUID

/**
 * Pure (Android-free) logic behind voice ordering: turns loosely spoken requests
 * ("two burgers and fries, pay with gift card") into concrete menu items, wallets and
 * a confirmable quote. The AppFunctions layer maps [VoiceOrderException] to the
 * AppFunction exception types Gemini understands.
 */
object VoiceOrdering {

    const val MAX_QTY_PER_ITEM = 20

    /** Process-wide quote book shared by all AppFunction service instances. */
    val quotes = QuoteBook()

    fun resolveItem(menu: List<MenuItem>, query: String): MenuItem {
        val q = normalize(query)
        if (q.isEmpty()) throw VoiceOrderException.invalid("Item name is empty. Ask the user what they want to order.")

        menu.firstOrNull { it.id.equals(query.trim(), ignoreCase = true) || normalize(it.name) == q }?.let { return it }
        menu.firstOrNull { singular(normalize(it.name)) == singular(q) }?.let { return it }

        val queryTokens = tokens(query)
        val scored = menu
            .map { item -> item to score(queryTokens, item) }
            .filter { it.second > 0 }
        val best = scored.maxOfOrNull { it.second }
            ?: throw VoiceOrderException.notFound(
                "\"$query\" is not on the menu. Available items: ${menu.joinToString { it.name }}. " +
                    "Ask the user to pick one of these.",
            )
        val top = scored.filter { it.second == best }.map { it.first }
        if (top.size > 1) {
            throw VoiceOrderException.invalid(
                "\"$query\" matches several items: ${top.joinToString { it.name }}. Ask the user which one they mean.",
            )
        }
        return top.single()
    }

    fun resolveLines(menu: List<MenuItem>, requests: List<Pair<String, Int>>): List<OrderLine> {
        if (requests.isEmpty()) throw VoiceOrderException.invalid("No items given. Ask the user what they want to order.")
        val merged = LinkedHashMap<String, OrderLine>()
        for ((name, qty) in requests) {
            val quantity = if (qty == 0) 1 else qty // an omitted Int arrives as 0
            if (quantity !in 1..MAX_QTY_PER_ITEM) {
                throw VoiceOrderException.invalid("Quantity for \"$name\" must be between 1 and $MAX_QTY_PER_ITEM.")
            }
            val item = resolveItem(menu, name)
            val existing = merged[item.id]
            val newQty = (existing?.qty ?: 0) + quantity
            if (newQty > MAX_QTY_PER_ITEM) {
                throw VoiceOrderException.invalid("At most $MAX_QTY_PER_ITEM of ${item.name} per order.")
            }
            merged[item.id] = OrderLine(item, newQty)
        }
        return merged.values.toList()
    }

    /** Null/blank means the user's default (last selected) payment method. */
    fun resolveWallet(state: StoreState, query: String?): Wallet {
        if (query.isNullOrBlank()) {
            return state.wallets.firstOrNull { it.id == state.selectedWalletId }
                ?: state.wallets.firstOrNull()
                ?: throw VoiceOrderException.notFound("No payment methods are set up. Ask the user to add one in the app.")
        }
        val q = normalize(query)
        state.wallets.firstOrNull { it.id.equals(query.trim(), ignoreCase = true) || normalize(it.name) == q }
            ?.let { return it }
        val matches = state.wallets.filter { normalize(it.name).contains(q) || q.contains(normalize(it.name)) }
            .ifEmpty { state.wallets.filter { w -> tokens(query).any { t -> tokens(w.name).contains(t) } } }
        return when (matches.size) {
            1 -> matches.single()
            0 -> throw VoiceOrderException.notFound(
                "No payment method called \"$query\". Available: ${state.wallets.joinToString { it.name }}.",
            )
            else -> throw VoiceOrderException.invalid(
                "\"$query\" matches several payment methods: ${matches.joinToString { it.name }}. Ask the user which one.",
            )
        }
    }

    fun parseFulfillment(value: String): Fulfillment {
        val v = normalize(value)
        return when {
            v.isEmpty() -> throw VoiceOrderException.invalid(
                "Fulfillment is required. Ask the user: delivery, or storeside pickup brought out to their car?",
            )
            v.contains("pick") || v.contains("store") || v.contains("curb") || v.contains("car") ->
                Fulfillment.STORESIDE_PICKUP
            v.contains("deliver") -> Fulfillment.DELIVERY
            else -> throw VoiceOrderException.invalid(
                "Unknown fulfillment \"$value\". Use DELIVERY or STORESIDE_PICKUP.",
            )
        }
    }

    /** Pickup store by spoken name or area ("Indiranagar"); null/blank means the nearest store. */
    fun resolveStore(stores: List<Store>, query: String?): Store {
        if (stores.isEmpty()) throw VoiceOrderException.notFound("No stores are available for pickup.")
        if (query.isNullOrBlank()) return stores.first()
        val q = normalize(query).removePrefix("drivebite ").trim()
        val matches = stores.filter { s ->
            val n = normalize(s.name).removePrefix("drivebite ")
            s.id.equals(query.trim(), ignoreCase = true) || n == q || n.contains(q) || q.contains(n) ||
                normalize(s.address).contains(q)
        }
        return when (matches.size) {
            1 -> matches.single()
            0 -> throw VoiceOrderException.notFound(
                "No store matches \"$query\". Nearby stores: ${stores.joinToString { it.name }}.",
            )
            else -> throw VoiceOrderException.invalid(
                "\"$query\" matches several stores: ${matches.joinToString { it.name }}. Ask the user which one.",
            )
        }
    }

    /** Builds a quote and stores it so [QuoteBook.redeem] can place exactly this order later. */
    fun quote(
        state: StoreState,
        requests: List<Pair<String, Int>>,
        fulfillmentValue: String,
        walletQuery: String?,
        storeQuery: String? = null,
        now: Long = System.currentTimeMillis(),
        stores: List<Store> = SAMPLE_STORES,
    ): Quote {
        val lines = resolveLines(state.menu, requests)
        val fulfillment = parseFulfillment(fulfillmentValue)
        val store = if (fulfillment == Fulfillment.STORESIDE_PICKUP) resolveStore(stores, storeQuery) else null
        val wallet = resolveWallet(state, walletQuery)
        val total = lines.total()
        if (wallet.balance < total) {
            val enough = state.wallets.filter { it.balance >= total }
            val alternatives = if (enough.isEmpty()) "No payment method has enough balance."
            else "Payment methods with enough balance: ${enough.joinToString { it.name }}."
            throw VoiceOrderException.invalid(
                "${wallet.name} has ${wallet.balance.money()}, but the total is ${total.money()}. $alternatives " +
                    "Ask the user how they want to pay.",
            )
        }
        return quotes.issue(lines, fulfillment, wallet, now, store)
    }

    // ---- matching helpers ----

    private val STOPWORDS = setOf("a", "an", "the", "of", "some", "please", "with", "and", "order", "my", "me")

    internal fun normalize(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    internal fun singular(word: String): String = when {
        word.endsWith("ies") && word.length > 4 -> word.dropLast(3) + "y"
        word.endsWith("es") && (word.endsWith("shes") || word.endsWith("ches")) -> word.dropLast(2)
        word.endsWith("s") && !word.endsWith("ss") && word.length > 3 -> word.dropLast(1)
        else -> word
    }

    private fun tokens(s: String): List<String> =
        normalize(s).split(' ').filter { it.isNotEmpty() && it !in STOPWORDS }.map(::singular)

    /** Number of spoken tokens found in the item name (whole token or inside a compound like "cheeseburger"). */
    private fun score(queryTokens: List<String>, item: MenuItem): Int {
        val nameTokens = tokens(item.name)
        val joined = nameTokens.joinToString("")
        return queryTokens.count { t -> t in nameTokens || (t.length >= 4 && joined.contains(t)) }
    }
}

data class Quote(
    val id: String,
    val lines: List<OrderLine>,
    val fulfillment: Fulfillment,
    val walletId: String,
    val walletName: String,
    val total: Double,
    val expiresAtMillis: Long,
    val storeId: String? = null,
    val storeName: String? = null,
) {
    val summary: String get() = lines.joinToString(", ") { "${it.qty}× ${it.item.name}" }
}

/**
 * Holds quotes between preview and confirmation. A quote can be redeemed once and expires
 * after [ttlMillis], so an agent cannot place an order the user never heard the total for.
 */
class QuoteBook(private val ttlMillis: Long = 10 * 60_000L) {
    private val quotes = HashMap<String, Quote>()

    val ttlSeconds: Int get() = (ttlMillis / 1000).toInt()

    @Synchronized
    fun issue(lines: List<OrderLine>, fulfillment: Fulfillment, wallet: Wallet, now: Long, store: Store? = null): Quote {
        quotes.values.removeAll { it.expiresAtMillis <= now }
        val q = Quote(
            id = UUID.randomUUID().toString().take(8),
            lines = lines,
            fulfillment = fulfillment,
            walletId = wallet.id,
            walletName = wallet.name,
            total = lines.total(),
            expiresAtMillis = now + ttlMillis,
            storeId = store?.id,
            storeName = store?.name,
        )
        quotes[q.id] = q
        return q
    }

    @Synchronized
    fun redeem(id: String, now: Long = System.currentTimeMillis()): Quote {
        val q = quotes.remove(id.trim())
            ?: throw VoiceOrderException.notFound(
                "Quote \"$id\" was not found or was already used. Call previewOrder again and re-confirm with the user.",
            )
        if (q.expiresAtMillis <= now) {
            throw VoiceOrderException.invalid(
                "Quote \"$id\" has expired. Call previewOrder again and re-confirm the total with the user.",
            )
        }
        return q
    }
}

class VoiceOrderException private constructor(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { INVALID_ARGUMENT, NOT_FOUND, FAILED }

    companion object {
        fun invalid(msg: String) = VoiceOrderException(Kind.INVALID_ARGUMENT, msg)
        fun notFound(msg: String) = VoiceOrderException(Kind.NOT_FOUND, msg)
        fun failed(msg: String) = VoiceOrderException(Kind.FAILED, msg)
    }
}
