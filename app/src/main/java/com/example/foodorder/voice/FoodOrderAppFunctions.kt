package com.example.foodorder.voice

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionAppUnknownException
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.AppFunctionStringValueConstraint
import com.example.foodorder.model.Order
import com.example.foodorder.model.SAMPLE_STORES
import com.example.foodorder.model.km
import com.example.foodorder.model.dateTime
import com.example.foodorder.model.money
import com.example.foodorder.store.AppStore

/**
 * Food ordering exposed to Gemini (and other authorized system agents) as AppFunctions,
 * the Android counterpart of iOS App Intents. KSP generates the concrete
 * `FoodOrderAppFunctionService` declared in the manifest.
 *
 * Orders placed here go through [AppStore.placeOrder], the same path as the car and phone
 * UIs, so they show up immediately on the Android Auto "Orders" tab.
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "FoodOrderAppFunctionService",
    appFunctionXmlFileName = "food_order_app_function_service",
)
abstract class BaseFoodOrderAppFunctionService : AppFunctionService() {

    override fun onCreate() {
        super.onCreate()
        AppStore.init(this)
    }

    /**
     * Lists the restaurant menu with prices. Use it to answer "what can I order?" or to suggest the
     * user's favorites when they ask for "the usual" or something they like.
     *
     * @param favoritesOnly True to return only the items the user marked as favorites.
     * @return The menu items, each with its name, price and whether it is a favorite.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getMenu(favoritesOnly: Boolean): List<MenuEntry> =
        AppStore.state.value.menu
            .filter { !favoritesOnly || it.isFavorite }
            .map { MenuEntry(it.id, it.name, it.price.money(), it.isFavorite) }

    /**
     * Lists the user's payment methods (wallets) with their current balances.
     *
     * @return The payment methods. The one marked isDefault is used when the user does not name one.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getPaymentMethods(): List<PaymentMethod> {
        val s = AppStore.state.value
        return s.wallets.map { PaymentMethod(it.id, it.name, it.balance.money(), it.id == s.selectedWalletId) }
    }

    /**
     * Lists nearby DriveBite stores for storeside pickup, nearest first.
     *
     * @return Stores with name, address, distance and opening hours.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getNearbyStores(): List<StoreInfo> =
        SAMPLE_STORES.map { StoreInfo(it.id, it.name, it.address, it.distanceKm.km(), it.hours) }

    /**
     * Returns the user's most recent orders, newest first, with their live status
     * (Placed, Preparing, Ready, Delivered or Cancelled). Use it for "where is my order?",
     * "is my food ready?" or "order what I had last time".
     *
     * @param limit Maximum number of orders to return; 0 returns the 3 most recent.
     * @return Recent orders, newest first.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getRecentOrders(limit: Int): List<OrderInfo> =
        AppStore.state.value.orders
            .take(if (limit <= 0) 3 else limit.coerceAtMost(10))
            .map { it.toInfo() }

    /**
     * Step 1 of 2 for ordering food. Prices an order WITHOUT placing it or charging the user, and
     * returns a quote. After calling this, read the quote's confirmationPrompt to the user and wait
     * for an explicit yes before calling placeOrder. If the user changes anything, call previewOrder
     * again.
     *
     * @param items The food to order. Item names can be spoken forms such as "burger" or "fries";
     *   use getMenu if unsure what is available.
     * @param fulfillment How the user gets the food: DELIVERY to their address, or STORESIDE_PICKUP
     *   where staff bring it out to the user's car. Ask the user if they did not say.
     * @param paymentMethod Optional name of the payment method, for example "Google Pay" or
     *   "gift card". Leave empty to use the default payment method.
     * @param pickupStore For STORESIDE_PICKUP only: the store name or area, for example
     *   "Indiranagar". Leave empty to use the nearest store. Ignored for DELIVERY.
     * @return A quote with its ID, total and a confirmation sentence to read to the user.
     * @throws AppFunctionInvalidArgumentException If an item is ambiguous, a quantity is invalid,
     *   fulfillment is missing, or the payment method lacks funds. The message says what to ask the
     *   user.
     * @throws AppFunctionElementNotFoundException If an item or payment method does not exist. The
     *   message lists the valid options.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun previewOrder(
        items: List<OrderItemInput>,
        @AppFunctionStringValueConstraint(enumValues = ["DELIVERY", "STORESIDE_PICKUP"])
        fulfillment: String,
        paymentMethod: String?,
        pickupStore: String?,
    ): OrderQuote = mapErrors {
        val q = VoiceOrdering.quote(
            state = AppStore.state.value,
            requests = items.map { it.itemName to it.quantity },
            fulfillmentValue = fulfillment,
            walletQuery = paymentMethod,
            storeQuery = pickupStore,
        )
        val how = q.storeName?.let { "for pickup at $it" } ?: "for ${q.fulfillment.label.lowercase()}"
        OrderQuote(
            quoteId = q.id,
            summary = q.summary,
            fulfillment = q.storeName?.let { "${q.fulfillment.label} · $it" } ?: q.fulfillment.label,
            paymentMethod = q.walletName,
            total = q.total.money(),
            expiresInSeconds = VoiceOrdering.quotes.ttlSeconds,
            confirmationPrompt = "${q.summary} $how, " +
                "${q.total.money()} charged to ${q.walletName}. Should I place the order?",
        )
    }

    /**
     * Step 2 of 2 for ordering food. Places the order from a quote returned by previewOrder and
     * charges the user's payment method. Only call this after the user has heard the quote's total
     * and clearly confirmed it. Each quote can be used once.
     *
     * @param quoteId The quoteId returned by previewOrder.
     * @return A receipt with the order ID, status and the remaining balance.
     * @throws AppFunctionElementNotFoundException If the quote is unknown or already used. Call
     *   previewOrder again and re-confirm with the user.
     * @throws AppFunctionInvalidArgumentException If the quote expired or the balance changed. Call
     *   previewOrder again and re-confirm with the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun placeOrder(quoteId: String): OrderReceipt = mapErrors {
        val q = VoiceOrdering.quotes.redeem(quoteId)
        val order = AppStore.placeOrder(q.lines, q.fulfillment, q.walletId, storeId = q.storeId)
            .getOrElse { throw VoiceOrderException.invalid("${it.message} Ask the user how they want to pay.") }
        val remaining = AppStore.state.value.wallets.firstOrNull { it.id == q.walletId }?.balance
        OrderReceipt(
            orderId = order.id,
            summary = order.summary,
            total = order.total.money(),
            fulfillment = order.fulfillmentText,
            paymentMethod = order.walletName,
            status = order.status.label,
            remainingBalance = remaining?.money() ?: "",
        )
    }

    private inline fun <T> mapErrors(block: () -> T): T = try {
        block()
    } catch (e: VoiceOrderException) {
        val msg = e.message.orEmpty()
        throw when (e.kind) {
            VoiceOrderException.Kind.INVALID_ARGUMENT -> AppFunctionInvalidArgumentException(msg)
            VoiceOrderException.Kind.NOT_FOUND -> AppFunctionElementNotFoundException(msg)
            VoiceOrderException.Kind.FAILED -> AppFunctionAppUnknownException(msg)
        }
    }

    private fun Order.toInfo() = OrderInfo(
        orderId = id,
        summary = summary,
        items = items.map { OrderItemInput(it.item.name, it.qty) },
        total = total.money(),
        fulfillment = fulfillmentText,
        paymentMethod = walletName,
        status = status.label,
        placedAt = dateMillis.dateTime(),
    )
}

/** A dish on the menu. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class MenuEntry(
    /** Stable item ID. */
    val id: String,
    /** Display name, for example "Cheeseburger". */
    val name: String,
    /** Price formatted for speaking, for example "$8.99". */
    val price: String,
    /** True if the user marked this item as a favorite. */
    val isFavorite: Boolean,
)

/** A payment method (wallet). */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PaymentMethod(
    /** Stable payment method ID. */
    val id: String,
    /** Display name, for example "Google Pay". */
    val name: String,
    /** Current balance, for example "$45.00". */
    val balance: String,
    /** True if this is used when the user does not name a payment method. */
    val isDefault: Boolean,
)

/** One line of an order. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class OrderItemInput(
    /** Name of the menu item as the user said it, for example "cheeseburger" or "fries". */
    val itemName: String,
    /** How many of this item, from 1 to 20. */
    val quantity: Int,
)

/** A priced, not yet placed order. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class OrderQuote(
    /** Pass this to placeOrder once the user confirms. */
    val quoteId: String,
    /** Items and quantities, for example "2× Cheeseburger, 1× Fries". */
    val summary: String,
    /** "Delivery", or "Storeside Pickup · <store name>". */
    val fulfillment: String,
    /** Payment method that will be charged. */
    val paymentMethod: String,
    /** Total that will be charged, for example "$21.47". */
    val total: String,
    /** Seconds until the quote expires and previewOrder must be called again. */
    val expiresInSeconds: Int,
    /** Sentence to read to the user to get their confirmation. */
    val confirmationPrompt: String,
)

/** Result of a placed order. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class OrderReceipt(
    /** ID of the new order. */
    val orderId: String,
    /** Items and quantities. */
    val summary: String,
    /** Amount charged. */
    val total: String,
    /** "Delivery" or "Storeside Pickup". */
    val fulfillment: String,
    /** Payment method charged. */
    val paymentMethod: String,
    /** Order status, initially "Placed". */
    val status: String,
    /** Balance left on the payment method after the charge. */
    val remainingBalance: String,
)

/** A past or in-progress order. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class OrderInfo(
    /** Order ID. */
    val orderId: String,
    /** Items and quantities as one sentence. */
    val summary: String,
    /** Individual items, reusable as previewOrder items to reorder. */
    val items: List<OrderItemInput>,
    /** Amount charged. */
    val total: String,
    /** "Delivery" or "Storeside Pickup". */
    val fulfillment: String,
    /** Payment method charged. */
    val paymentMethod: String,
    /** Placed, Preparing, Ready, Delivered or Cancelled. */
    val status: String,
    /** When the order was placed. */
    val placedAt: String,
)

/** A store where the user can pick up food. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class StoreInfo(
    /** Stable store ID. */
    val id: String,
    /** Store name, for example "DriveBite Indiranagar". */
    val name: String,
    /** Street address. */
    val address: String,
    /** Distance from the user, for example "1.2 km". */
    val distance: String,
    /** Opening hours. */
    val hours: String,
)
