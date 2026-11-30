package com.example.foodorder.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.*
import com.example.foodorder.R
import com.example.foodorder.model.money
import com.example.foodorder.store.AppStore

/**
 * Quantity picker for one item. Opened from a menu row (Add to cart) or from a cart row
 * (Update / Remove). − and + icons sit in the action strip. There is deliberately no "Buy now":
 * Main -> Item -> Fulfillment -> Wallet -> Summary -> Result would exceed the 5-template limit,
 * so checkout always starts from the Cart tab.
 */
class ItemScreen(carContext: CarContext, private val itemId: String) : Screen(carContext) {
    private val inCart = AppStore.state.value.cartQty(itemId)
    private var qty = if (inCart > 0) inCart else 1

    override fun onGetTemplate(): Template {
        val item = AppStore.state.value.menu.firstOrNull { it.id == itemId }
            ?: return MessageTemplate.Builder("Item not found").setHeaderAction(Action.BACK).build()

        val strip = ActionStrip.Builder()
            // Icon-only: an action strip allows at most ONE action with a custom title.
            .addAction(Action.Builder().setIcon(carContext.icon(R.drawable.ic_remove)).setOnClickListener {
                if (qty > 1) { qty--; invalidate() }
            }.build())
            .addAction(Action.Builder().setIcon(carContext.icon(R.drawable.ic_add)).setOnClickListener {
                if (qty < AppStore.MAX_QTY) { qty++; invalidate() }
            }.build())
            .build()

        val pane = Pane.Builder()
            .setImage(carContext.foodImage(item))
            .addRow(Row.Builder().setTitle(item.name).addText((listOf("${item.price.money()} each") + item.extras).joinToString(" · ")).build())
            .addRow(
                Row.Builder().setTitle("Quantity: $qty")
                    .addText(coloredText("Subtotal ${(item.price * qty).money()}", CarColor.PRIMARY))
                    .build()
            )

        if (inCart > 0) {
            pane.addAction(primary("Update cart") {
                AppStore.setCartQty(item, qty)
                done("Cart updated: $qty× ${item.name}")
            })
            pane.addAction(Action.Builder().setTitle("Remove").setOnClickListener {
                AppStore.setCartQty(item, 0)
                done("Removed ${item.name}")
            }.build())
        } else {
            pane.addAction(primary("Add to cart") {
                AppStore.addToCart(item, qty)
                done("Added $qty× ${item.name}")
            })
        }

        return PaneTemplate.Builder(pane.build())
            .setTitle(item.name)
            .setHeaderAction(Action.BACK)
            .setActionStrip(strip)
            .build()
    }

    private fun primary(title: String, onClick: () -> Unit) =
        Action.Builder().setTitle(title).setFlags(Action.FLAG_PRIMARY).setOnClickListener(onClick).build()

    private fun done(message: String) {
        CarToast.makeText(carContext, message, CarToast.LENGTH_SHORT).show()
        screenManager.pop()
    }
}
