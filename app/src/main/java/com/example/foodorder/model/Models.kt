package com.example.foodorder.model

import kotlinx.serialization.Serializable
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import kotlin.math.round

enum class Fulfillment(val label: String) {
    DELIVERY("Delivery"),
    STORESIDE_PICKUP("Storeside Pickup"),
}

enum class OrderStatus(val label: String) {
    PLACED("Placed"),
    PREPARING("Preparing"),
    READY("Ready"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled"),
}

@Serializable
data class MenuItem(val id: String, val name: String, val price: Double, val isFavorite: Boolean)

// (MenuItem, qty) pair
@Serializable
data class OrderLine(val item: MenuItem, val qty: Int) {
    val subtotal: Double get() = item.price * qty
}

@Serializable
data class Order(
    val id: String,
    val items: List<OrderLine>,
    val total: Double,
    val fulfillment: Fulfillment,
    val walletName: String,
    val status: OrderStatus,
    val dateMillis: Long,
    val storeName: String? = null, // set for storeside pickup
) {
    /** "Delivery" or "Storeside Pickup · DriveBite Koramangala". */
    val fulfillmentText: String get() = if (storeName != null) "${fulfillment.label} · $storeName" else fulfillment.label

    val summary: String get() = items.joinToString(", ") { "${it.qty}× ${it.item.name}" }
}

@Serializable
data class Wallet(val id: String, val name: String, val balance: Double)

@Serializable
data class StoreState(
    val menu: List<MenuItem> = emptyList(),
    val orders: List<Order> = emptyList(),
    val wallets: List<Wallet> = emptyList(),
    val selectedWalletId: String = "",
    val cart: List<OrderLine> = emptyList(),
    val themeId: String = "saffron",
    val darkMode: String = "system", // system | light | dark
    val demoAutoProgress: Boolean = true, // demo: auto-advance new orders to show notifications
) {
    val cartCount: Int get() = cart.sumOf { it.qty }
    fun cartQty(itemId: String): Int = cart.firstOrNull { it.item.id == itemId }?.qty ?: 0
}

fun List<OrderLine>.total(): Double = round(sumOf { it.subtotal } * 100) / 100

private val INR = Locale.forLanguageTag("en-IN")

/** Indian rupees: "₹1,249" for whole amounts, "₹49.50" otherwise. */
fun Double.money(): String = NumberFormat.getCurrencyInstance(INR).apply {
    maximumFractionDigits = if (this@money % 1.0 == 0.0) 0 else 2
    minimumFractionDigits = maximumFractionDigits
}.format(this)

/** Emoji shown next to menu items on the phone. */
val MenuItem.emoji: String get() = when (id) {
    "burger" -> "🍔"; "fries" -> "🍟"; "chicken" -> "🥪"; "pizza" -> "🍕"
    "salad" -> "🥗"; "coffee" -> "🧋"; "shake" -> "🥤"; "tacos" -> "🌮"
    else -> "🍽️"
}

fun Long.dateTime(): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(this))
