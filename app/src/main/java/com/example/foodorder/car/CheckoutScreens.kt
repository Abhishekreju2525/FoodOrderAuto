package com.example.foodorder.car

import androidx.activity.OnBackPressedCallback
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.*
import com.example.foodorder.R
import com.example.foodorder.model.*
import com.example.foodorder.store.AppStore

// Checkout always starts from the Cart tab (max 5 templates per task):
//   Delivery: Main(Cart) -> Wallet -> Summary -> Result
//   Pickup:   Main(Cart) -> StoresMap (POI) -> Wallet -> Summary -> Result

private fun fulfillmentText(f: Fulfillment, storeId: String?): String =
    storeById(storeId)?.let { "${f.label} · ${it.name}" } ?: f.label

/** Pick a wallet (name + balance, warning if balance < total). */
class WalletScreen(
    carContext: CarContext,
    private val lines: List<OrderLine>,
    private val fulfillment: Fulfillment,
    private val storeId: String? = null,
) : Screen(carContext) {

    init { invalidateOnStoreChange() }

    override fun onGetTemplate(): Template {
        val total = lines.total()
        val list = ItemList.Builder()
        AppStore.state.value.wallets.forEach { w ->
            val low = w.balance < total
            list.addItem(
                Row.Builder()
                    .setTitle(w.name)
                    .addText(if (low) coloredText("${w.balance.money()} · ⚠ Low balance", CarColor.RED) else w.balance.money())
                    .setImage(
                        carContext.icon(
                            if (low) R.drawable.ic_warning else R.drawable.ic_wallet,
                            if (low) CarColor.RED else CarColor.DEFAULT,
                        ),
                        Row.IMAGE_TYPE_ICON,
                    )
                    .setBrowsable(true)
                    .setOnClickListener {
                        AppStore.selectWallet(w.id)
                        screenManager.push(SummaryScreen(carContext, lines, fulfillment, w.id, storeId))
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

/** Summary with total and Confirm (pane: max 4 rows). */
class SummaryScreen(
    carContext: CarContext,
    private val lines: List<OrderLine>,
    private val fulfillment: Fulfillment,
    private val walletId: String,
    private val storeId: String?,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val wallet = AppStore.state.value.wallets.firstOrNull { it.id == walletId }
            ?: return MessageTemplate.Builder("Payment method not found").setHeaderAction(Action.BACK).build()
        val total = lines.total()
        val low = wallet.balance < total

        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(lines.joinToString(", ") { "${it.qty}× ${it.item.name}" })
                    .addText("${lines.sumOf { it.qty }} items")
                    .build()
            )
            .addRow(Row.Builder().setTitle("Fulfillment").addText(fulfillmentText(fulfillment, storeId)).build())
            .addRow(
                Row.Builder().setTitle("Pay with")
                    .addText(if (low) coloredText("${wallet.name} · ⚠ Low balance", CarColor.RED) else wallet.name)
                    .build()
            )
            .addRow(Row.Builder().setTitle("Total").addText(total.money()).build())
            .addAction(
                Action.Builder().setTitle("Confirm").setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener { confirm() }.build()
            )
            .addAction(Action.Builder().setTitle("Cancel").setOnClickListener { screenManager.popToRoot() }.build())
            .build()

        return PaneTemplate.Builder(pane).setTitle("Confirm Order").setHeaderAction(Action.BACK).build()
    }

    private fun confirm() {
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
        val message: CharSequence = order?.let { "Order placed · ${it.total.money()}\n${it.summary}\n${it.fulfillmentText}" }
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
