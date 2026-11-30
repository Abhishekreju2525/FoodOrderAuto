package com.example.foodorder.car

import androidx.activity.OnBackPressedCallback
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.*
import com.example.foodorder.R
import com.example.foodorder.model.*
import com.example.foodorder.store.AppStore

// Checkout always starts from the Cart tab (max 5 templates per task):
//   Delivery: Main(Cart) -> Fulfillment -> Summary -> Result
//   Pickup:   Main(Cart) -> Fulfillment -> StoresMap (POI) -> Summary -> Result
// Payment is changed from the Summary (Wallet picker pops back), so it never adds depth.

private fun fulfillmentText(f: Fulfillment, storeId: String?): String =
    storeById(storeId)?.let { "${f.label} · ${it.name}" } ?: f.label

/** Choose how to get the order: delivery, or pickup at a store picked on the map. */
class FulfillmentScreen(carContext: CarContext, private val lines: List<OrderLine>) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val nearest = SAMPLE_STORES.first()
        val list = ItemList.Builder()
            .addItem(
                Row.Builder()
                    .setTitle("Delivery")
                    .addText("To your current location")
                    .addText(coloredText("Arrives in about 30–40 min", CarColor.PRIMARY))
                    .setImage(carContext.icon(R.drawable.ic_delivery, CarColor.PRIMARY), Row.IMAGE_TYPE_ICON)
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(SummaryScreen(carContext, lines, Fulfillment.DELIVERY, null))
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Store pickup")
                    .addText("Pick a store on the map · we bring it to your car")
                    .addText(coloredText("Nearest: ${nearest.name} · ${nearest.distanceKm.km()}", CarColor.SECONDARY))
                    .setImage(carContext.icon(R.drawable.ic_store, CarColor.SECONDARY), Row.IMAGE_TYPE_ICON)
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(StoresMapScreen(carContext, pickupLines = lines)) }
                    .build()
            )
        return ListTemplate.Builder()
            .setTitle("How would you like it? · ${lines.total().money()}")
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }
}

/** Pick a wallet (name + balance, warning if balance < total). Selecting one returns to the summary. */
class WalletScreen(carContext: CarContext, private val total: Double) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val s = AppStore.state.value
        val list = ItemList.Builder()
        s.wallets.forEach { w ->
            val low = w.balance < total
            val selected = w.id == s.selectedWalletId
            list.addItem(
                Row.Builder()
                    .setTitle(w.name)
                    .addText(
                        when {
                            low -> coloredText("${w.balance.money()} · ⚠ Low balance", CarColor.RED)
                            selected -> coloredText("${w.balance.money()} · Selected", CarColor.PRIMARY)
                            else -> w.balance.money()
                        }
                    )
                    .setImage(
                        carContext.icon(
                            if (low) R.drawable.ic_warning else R.drawable.ic_wallet,
                            when { low -> CarColor.RED; selected -> CarColor.PRIMARY; else -> CarColor.DEFAULT },
                        ),
                        Row.IMAGE_TYPE_ICON,
                    )
                    .setOnClickListener {
                        AppStore.selectWallet(w.id)
                        screenManager.pop()
                    }
                    .build()
            )
        }
        return ListTemplate.Builder()
            .setTitle("Pay with · ${total.money()}")
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }
}

/** Summary with total, Confirm and Change payment (pane: max 4 rows, 2 actions). */
class SummaryScreen(
    carContext: CarContext,
    private val lines: List<OrderLine>,
    private val fulfillment: Fulfillment,
    private val storeId: String?,
) : Screen(carContext) {

    init { invalidateOnStoreChange() } // payment method changes come back from WalletScreen

    override fun onGetTemplate(): Template {
        val s = AppStore.state.value
        val wallet = s.wallets.firstOrNull { it.id == s.selectedWalletId } ?: s.wallets.firstOrNull()
            ?: return MessageTemplate.Builder("No payment method set up").setHeaderAction(Action.BACK).build()
        val total = lines.total()
        val low = wallet.balance < total

        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(lines.joinToString(", ") { "${it.qty}× ${it.item.name}" })
                    .addText("${lines.sumOf { it.qty }} items")
                    .build()
            )
            .addRow(Row.Builder().setTitle(fulfillmentText(fulfillment, storeId)).addText(
                if (fulfillment == Fulfillment.DELIVERY) "To your current location" else "We bring it to your car",
            ).build())
            .addRow(
                Row.Builder().setTitle("Pay with ${wallet.name}")
                    .addText(
                        if (low) coloredText("${wallet.balance.money()} · ⚠ Low balance", CarColor.RED)
                        else "${wallet.balance.money()} available"
                    )
                    .build()
            )
            .addRow(Row.Builder().setTitle("Total").addText(coloredText(total.money(), CarColor.PRIMARY)).build())

        val confirm = Action.Builder().setTitle("Confirm · ${total.money()}").setOnClickListener { confirm(wallet.id) }
        val change = Action.Builder().setTitle("Change payment")
            .setOnClickListener { screenManager.push(WalletScreen(carContext, total)) }
        // Whichever action makes sense next is the highlighted one.
        if (low) change.setFlags(Action.FLAG_PRIMARY) else confirm.setFlags(Action.FLAG_PRIMARY)
        pane.addAction(confirm.build()).addAction(change.build())

        return PaneTemplate.Builder(pane.build()).setTitle("Review order").setHeaderAction(Action.BACK).build()
    }

    private fun confirm(walletId: String) {
        val result = AppStore.placeOrder(lines, fulfillment, walletId, clearCart = true, storeId = storeId)
        screenManager.push(ResultScreen(carContext, result.getOrNull(), result.exceptionOrNull()?.message))
    }
}

/** Success or failure. */
class ResultScreen(
    carContext: CarContext,
    private val order: Order?,
    private val error: String?,
) : Screen(carContext) {

    init {
        if (order != null) {
            // After success, Back returns to the root instead of the (now stale) summary.
            carContext.onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() { screenManager.popToRoot() }
            })
        }
    }

    override fun onGetTemplate(): Template {
        val ok = order != null
        val message: CharSequence = order?.let { "${it.title} placed · ${it.total.money()}\n${it.summary}\n${it.fulfillmentText}" }
            ?: (error ?: "Something went wrong.")

        val b = MessageTemplate.Builder(message)
            .setTitle(if (ok) "Success" else "Order failed")
            .setIcon(
                carContext.icon(
                    if (ok) R.drawable.ic_check else R.drawable.ic_error,
                    if (ok) CarColor.GREEN else CarColor.RED,
                )
            )
            .setHeaderAction(Action.BACK)

        if (ok) {
            b.addAction(Action.Builder().setTitle("Done").setOnClickListener { screenManager.popToRoot() }.build())
        } else {
            b.addAction(Action.Builder().setTitle("Back").setOnClickListener { screenManager.pop() }.build())
            b.addAction(Action.Builder().setTitle("Cancel").setOnClickListener { screenManager.popToRoot() }.build())
        }
        return b.build()
    }
}
