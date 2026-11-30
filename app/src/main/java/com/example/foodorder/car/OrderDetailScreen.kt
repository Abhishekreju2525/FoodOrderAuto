package com.example.foodorder.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.*
import com.example.foodorder.model.dateTime
import com.example.foodorder.model.money
import com.example.foodorder.store.AppStore

/** Order detail (pane, max 4 rows). Status updates live. */
class OrderDetailScreen(carContext: CarContext, private val orderId: String) : Screen(carContext) {

    init { invalidateOnStoreChange() }

    override fun onGetTemplate(): Template {
        val o = AppStore.state.value.orders.firstOrNull { it.id == orderId }
            ?: return MessageTemplate.Builder("Order not found").setHeaderAction(Action.BACK).build()

        val pane = Pane.Builder()
            .addRow(Row.Builder().setTitle(o.summary).addText(o.dateMillis.dateTime()).build())
            .addRow(Row.Builder().setTitle("Status").addText(coloredText(o.status.label, o.status.carColor())).build())
            .addRow(Row.Builder().setTitle(o.placeText).addText("Paid with ${o.walletName}").build())
            .addRow(Row.Builder().setTitle("Total").addText(coloredText(o.total.money(), CarColor.PRIMARY)).build())
            .addAction(Action.Builder().setTitle("Done").setOnClickListener { screenManager.pop() }.build())
            .build()

        return PaneTemplate.Builder(pane).setTitle(o.title).setHeaderAction(Action.BACK).build()
    }
}
