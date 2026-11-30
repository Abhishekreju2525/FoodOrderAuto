package com.example.foodorder.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.car.app.notification.CarAppExtender
import androidx.car.app.notification.CarPendingIntent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.foodorder.MainActivity
import com.example.foodorder.R
import com.example.foodorder.car.FoodCarAppService
import com.example.foodorder.model.Fulfillment
import com.example.foodorder.model.Order
import com.example.foodorder.model.OrderStatus
import com.example.foodorder.model.SAMPLE_STORES
import com.example.foodorder.model.km
import com.example.foodorder.model.money

/**
 * Local notifications (no push service). Each one carries a [CarAppExtender], which is what makes
 * Android Auto show it on the car screen (heads-up for high importance); tapping it there opens
 * the car app at the order via a drivebite://order/<id> deep link handled by FoodSession.
 */
object OrderNotifier {
    private const val CHANNEL = "order_updates"
    const val SCHEME = "drivebite"

    fun createChannel(ctx: Context) {
        val ch = NotificationChannel(CHANNEL, "Order updates", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "Order placed, being prepared, ready and delivered" }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun canNotify(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /** Short, glanceable copy: car heads-up shows ~1 line of title and text. */
    fun orderUpdate(ctx: Context, o: Order) {
        val pickup = o.fulfillment == Fulfillment.STORESIDE_PICKUP
        val store = o.storeName ?: "the store"
        val away = SAMPLE_STORES.firstOrNull { it.name == o.storeName }?.let { " · ${it.distanceKm.km()} away" }.orEmpty()
        // "2× Cheeseburger", or "2× Cheeseburger + 1 more" for multi-item orders
        val first = o.items.first()
        val what = "${if (first.qty > 1) "${first.qty}× " else ""}${first.item.name}" +
            o.items.drop(1).sumOf { it.qty }.let { if (it > 0) " + $it more" else "" }
        val (title, text) = when (o.status) {
            OrderStatus.PLACED ->
                "Order confirmed · ${o.total.money()}" to
                    if (pickup) "$what · pickup at $store" else "$what · delivering to your address"
            OrderStatus.PREPARING ->
                "The kitchen is on it 👨‍🍳" to
                    if (pickup) "$what ready at $store in ~10 min" else "$what will be on its way in ~10 min"
            OrderStatus.READY ->
                if (pickup) "Ready for pickup at $store" to "Pull into a pickup bay, we'll bring it to your car$away"
                else "Out for delivery 🛵" to "$what arriving in ~15 min"
            OrderStatus.DELIVERED ->
                (if (pickup) "Enjoy your meal!" else "Delivered · enjoy!") to
                    "$what from DriveBite. Rate it in the app later"
            OrderStatus.CANCELLED ->
                "Order cancelled" to "${o.total.money()} refunded to ${o.walletName}"
        }
        show(ctx, o.id.hashCode(), title, text, o.id)
    }

    fun test(ctx: Context) =
        show(ctx, 1, "DriveBite updates are on", "You'll see order status here and in your car while driving", null)

    private fun show(ctx: Context, id: Int, title: String, text: String, orderId: String?) {
        if (!canNotify(ctx)) return
        val carIntent = Intent(Intent.ACTION_VIEW)
            .setComponent(ComponentName(ctx, FoodCarAppService::class.java))
            .setData(Uri.parse(if (orderId != null) "$SCHEME://order/$orderId" else "$SCHEME://home"))
        val carTap = CarPendingIntent.getCarApp(ctx, id, carIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val phoneTap = PendingIntent.getActivity(
            ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_restaurant)
            .setColor(ContextCompat.getColor(ctx, R.color.brand_saffron))
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(phoneTap)
            .extend(
                CarAppExtender.Builder()
                    .setContentTitle(title)
                    .setContentText(text)
                    .setSmallIcon(R.drawable.ic_restaurant)
                    .setContentIntent(carTap)
                    .setImportance(NotificationManager.IMPORTANCE_HIGH) // heads-up on the car screen
                    .build()
            )
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) { /* permission revoked meanwhile */ }
    }
}
