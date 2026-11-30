package com.example.foodorder.store

import android.content.Context
import android.content.SharedPreferences
import com.example.foodorder.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.round

/** Single source of truth for the phone UI and Android Auto screens. State persists in SharedPreferences. */
object AppStore {
    private const val PREFS = "food_store"
    private const val KEY = "state_v2" // v2: INR prices + cart

    private val json = Json { ignoreUnknownKeys = true }
    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(StoreState())
    val state: StateFlow<StoreState> = _state.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _state.value = p.getString(KEY, null)
            ?.let { runCatching { json.decodeFromString(StoreState.serializer(), it) }.getOrNull() }
            ?: seed()
    }

    // ---- Mutations ----

    fun selectWallet(id: String) = mutate { it.copy(selectedWalletId = id) }

    fun setWalletBalance(id: String, balance: Double) = mutate { s ->
        s.copy(wallets = s.wallets.map { if (it.id == id) it.copy(balance = balance) else it })
    }

    fun setOrderStatus(orderId: String, status: OrderStatus) = mutate { s ->
        s.copy(orders = s.orders.map { if (it.id == orderId) it.copy(status = status) else it })
    }

    fun reset() = mutate { seed().copy(themeId = it.themeId, darkMode = it.darkMode, demoAutoProgress = it.demoAutoProgress) }

    fun setTheme(id: String) = mutate { it.copy(themeId = id) }
    fun setDarkMode(mode: String) = mutate { it.copy(darkMode = mode) }
    fun setDemoAutoProgress(on: Boolean) = mutate { it.copy(demoAutoProgress = on) }

    // ---- Cart ----

    const val MAX_QTY = 20

    /** Sets an item's quantity in the cart; 0 removes it. */
    fun setCartQty(item: MenuItem, qty: Int) = mutate { s ->
        val q = qty.coerceIn(0, MAX_QTY)
        val rest = s.cart.filterNot { it.item.id == item.id }
        val cart = when {
            q == 0 -> rest
            s.cart.any { it.item.id == item.id } -> s.cart.map { if (it.item.id == item.id) OrderLine(item, q) else it }
            else -> rest + OrderLine(item, q)
        }
        s.copy(cart = cart)
    }

    fun addToCart(item: MenuItem, qty: Int = 1) = setCartQty(item, _state.value.cartQty(item.id) + qty)

    fun clearCart() = mutate { it.copy(cart = emptyList()) }

    /** Shared by every ordering path. Deducts the wallet and creates a PLACED order. */
    @Synchronized
    fun placeOrder(
        lines: List<OrderLine>,
        fulfillment: Fulfillment,
        walletId: String? = null,
        clearCart: Boolean = false, // true when checking out the cart
        storeId: String? = null, // required for storeside pickup
    ): Result<Order> {
        if (lines.isEmpty()) return Result.failure(IllegalStateException("The order is empty."))
        val store = storeById(storeId)
        if (fulfillment == Fulfillment.STORESIDE_PICKUP && store == null) {
            return Result.failure(IllegalStateException("Choose a store for pickup."))
        }
        val s = _state.value
        val wallet = s.wallets.firstOrNull { it.id == (walletId ?: s.selectedWalletId) }
            ?: return Result.failure(IllegalStateException("No payment method selected."))
        val total = lines.total()
        if (wallet.balance < total) {
            return Result.failure(
                IllegalStateException("${wallet.name} has ${wallet.balance.money()}, but the total is ${total.money()}.")
            )
        }
        val order = Order(
            id = UUID.randomUUID().toString(),
            items = lines,
            total = total,
            fulfillment = fulfillment,
            walletName = wallet.name,
            status = OrderStatus.PLACED,
            dateMillis = System.currentTimeMillis(),
            storeName = if (fulfillment == Fulfillment.STORESIDE_PICKUP) store?.name else null,
        )
        mutate { cur ->
            cur.copy(
                wallets = cur.wallets.map {
                    if (it.id == wallet.id) it.copy(balance = round((it.balance - total) * 100) / 100) else it
                },
                orders = listOf(order) + cur.orders,
                cart = if (clearCart) emptyList() else cur.cart,
            )
        }
        return Result.success(order)
    }

    // ---- Internals ----

    @Synchronized
    private fun mutate(block: (StoreState) -> StoreState) {
        val next = block(_state.value)
        _state.value = next
        prefs?.edit()?.putString(KEY, json.encodeToString(StoreState.serializer(), next))?.apply()
    }

    private fun seed(): StoreState {
        val menu = listOf(
            MenuItem("burger", "Cheeseburger", 249.0, true),
            MenuItem("fries", "Fries", 119.0, true),
            MenuItem("chicken", "Chicken Sandwich", 279.0, false),
            MenuItem("pizza", "Margherita Pizza", 399.0, true),
            MenuItem("salad", "Caesar Salad", 229.0, false),
            MenuItem("coffee", "Iced Coffee", 149.0, true),
            MenuItem("shake", "Chocolate Shake", 179.0, false),
            MenuItem("tacos", "Fish Tacos", 329.0, true),
        )
        val wallets = listOf(
            Wallet("gpay", "Google Pay", 1500.0),
            Wallet("corporate", "Corporate Card", 10000.0),
            Wallet("gift", "Gift Card", 300.0), // low on purpose: exercises the warning
        )
        fun order(lines: List<OrderLine>, f: Fulfillment, wallet: String, s: OrderStatus, hoursAgo: Double) = Order(
            storeName = if (f == Fulfillment.STORESIDE_PICKUP) SAMPLE_STORES.first().name else null,
            id = UUID.randomUUID().toString(),
            items = lines,
            total = lines.total(),
            fulfillment = f,
            walletName = wallet,
            status = s,
            dateMillis = System.currentTimeMillis() - (hoursAgo * 3_600_000).toLong(),
        )
        val orders = listOf(
            order(listOf(OrderLine(menu[3], 1)), Fulfillment.DELIVERY, "Corporate Card", OrderStatus.PREPARING, 0.25),
            order(listOf(OrderLine(menu[5], 2)), Fulfillment.STORESIDE_PICKUP, "Google Pay", OrderStatus.READY, 3.0),
            order(
                listOf(OrderLine(menu[0], 2), OrderLine(menu[1], 1)),
                Fulfillment.STORESIDE_PICKUP, "Gift Card", OrderStatus.DELIVERED, 28.0,
            ),
        )
        return StoreState(menu, orders, wallets, wallets[0].id)
    }
}
